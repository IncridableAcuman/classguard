package uz.classguard.identity.internal.users;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.password.PasswordRule;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.Invitations;
import uz.classguard.organization.api.Role;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Users of an organization (FR-ORG-002, FR-ORG-003). Every operation of an owner works only in the context of the
 * owner's own organization, taken from the session (FR-ORG-004): a user or invitation of another organization is
 * simply not found. Rules:
 * <ul>
 * <li><b>Change of role or state</b> (FR-ORG-003): the target row and every active owner row are locked in identity
 * order, so two parallel requests cannot remove the last active owner (criterion 3); the stored {@code revision} must
 * match (SRS §6.1); every open session of the user ends in the same transaction (criteria 1, 2); disabling is the only
 * way to "remove" a user (criterion 4). One audit record ({@code user.changed} or {@code user.disabled}).</li>
 * <li><b>Invitation</b> (FR-ORG-002): refused with "already active" when an active user has the address in this
 * organization; the same address in another organization is independent (criterion 4). Record {@code user.invited}
 * without the link.</li>
 * <li><b>Acceptance</b>: the link is found by its hash, the password is checked (12 characters, not common) and
 * hashed under the bounded password gate, then invitation and new account change in one transaction of that
 * organization with the record {@code user.accepted}. A used, cancelled, expired or unknown link gets the same
 * refusal. The account can sign in with exactly the invited role (criterion 1); the second factor is registered at
 * the first sign-in ({@code register_factor}).</li>
 * </ul>
 */
public final class UserAdministration {

    /** SRS §6.1. */
    static final int DEFAULT_PAGE = 50;
    static final int MAX_PAGE = 200;

    /** One user of the list or the answer of a change (SRS §6.2). */
    public record UserView(UUID id, String name, String email, String role, String state, long revision) {
    }

    public record Page(List<UserView> items, UUID nextCursor) {
    }

    public sealed interface Change {
        record Changed(UserView user) implements Change {
        }

        record NotFound() implements Change {
        }

        record OldRevision() implements Change {
        }

        record LastOwner() implements Change {
        }
    }

    public sealed interface Invitation {
        record Invited(Invitations.Issued issued) implements Invitation {
        }

        record AlreadyActive() implements Invitation {
        }
    }

    public sealed interface Acceptance {
        record Accepted(UUID user) implements Acceptance {
        }

        /** Unknown, used, cancelled or expired: one neutral refusal (401 {@code link_refused}). */
        record LinkRefused() implements Acceptance {
        }

        record AlreadyExists() implements Acceptance {
        }

        /** The password gate is full (503). */
        record Busy() implements Acceptance {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Invitations invitations;
    private final PasswordHashing hashing;
    private final PasswordGate gate;
    private final Clock clock;
    private final AuditStorageState storageState;

    public UserAdministration(Storage storage, AuditLog audit, Invitations invitations, PasswordHashing hashing,
            PasswordGate gate, Clock clock, AuditStorageState storageState) {
        this.storageState = storageState;
        this.storage = storage;
        this.audit = audit;
        this.invitations = invitations;
        this.hashing = hashing;
        this.gate = gate;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- list

    public Page list(ConsolePrincipal owner, UUID after, Integer limit) {
        int size = pageSize(limit);
        List<Row> rows = storage.inOrganization(organization(owner), Access.READ_ONLY, s -> after == null
                ? s.query("SELECT id, name, email, role, state, revision FROM app.user_account ORDER BY id LIMIT ?",
                        size + 1)
                : s.query("SELECT id, name, email, role, state, revision FROM app.user_account WHERE id > ?"
                        + " ORDER BY id LIMIT ?", after, size + 1));
        List<UserView> items = rows.subList(0, Math.min(size, rows.size())).stream().map(UserAdministration::view)
                .toList();
        UUID next = rows.size() > size ? items.get(items.size() - 1).id() : null;
        return new Page(items, next);
    }

    static int pageSize(Integer limit) {
        if (limit == null) {
            return DEFAULT_PAGE;
        }
        if (limit < 1 || limit > MAX_PAGE) {
            throw new InvalidInput("limit");
        }
        return limit;
    }

    // ---------------------------------------------------------------- change of role or state

    /**
     * @param role new role in the API form, or {@code null}
     * @param state {@code active} or {@code disabled}, or {@code null}; exactly one of role and state is given
     * @throws InvalidInput for a wrong role, state or revision
     */
    public Change change(ConsolePrincipal owner, UUID userId, String role, String state, Long revision,
            String requestId, String networkAddress) {
        if ((role == null) == (state == null)) {
            throw new InvalidInput(role == null ? "role" : "state");
        }
        String newRole = role == null ? null : storedRole(role);
        if (state != null && !"active".equals(state) && !"disabled".equals(state)) {
            throw new InvalidInput("state");
        }
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        // FR-AUD-004/12, FR-ORG-003/4: disabling still works in the storage state (change and record together or
        // not at all); every other change of a user is refused with 503.
        if (!"disabled".equals(state)) {
            storageState.refuseOrdinaryChange();
        }
        return storage.inOrganization(organization(owner), Access.READ_WRITE, s -> {
            List<Row> locked = s.query("SELECT id, name, email, role, state, revision FROM app.user_account"
                    + " WHERE id = ? OR (role = 'owner' AND state = 'active') ORDER BY id FOR UPDATE", userId);
            Optional<Row> target = locked.stream().filter(r -> userId.equals(r.getUuid("id"))).findFirst();
            if (target.isEmpty()) {
                return new Change.NotFound();
            }
            Row current = target.get();
            if (current.getLong("revision") != revision.longValue()) {
                return new Change.OldRevision();
            }
            String roleBefore = current.getString("role");
            String stateBefore = current.getString("state");
            String roleAfter = newRole == null ? roleBefore : newRole;
            String stateAfter = state == null ? stateBefore : state;
            if (roleAfter.equals(roleBefore) && stateAfter.equals(stateBefore)) {
                return new Change.Changed(view(current));
            }
            long activeOwners = locked.stream()
                    .filter(r -> "owner".equals(r.getString("role")) && "active".equals(r.getString("state"))).count();
            if (removesLastOwner(roleBefore, stateBefore, roleAfter, stateAfter, activeOwners)) {
                return new Change.LastOwner();
            }
            Instant now = now();
            int changed = s.update("UPDATE app.user_account SET role = ?, state = ?, disabled_at = ?,"
                    + " revision = revision + 1 WHERE id = ? AND revision = ?", roleAfter, stateAfter,
                    "disabled".equals(stateAfter) ? now : null, userId, revision);
            if (changed != 1) {
                throw new IllegalStateException("user change: " + changed + " rows changed");
            }
            int ended = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at), end_reason = ?"
                    + " WHERE user_id = ? AND ended_at IS NULL", now, "account_changed", userId);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("role_before", roleBefore);
            details.put("role_after", roleAfter);
            details.put("state_before", stateBefore);
            details.put("state_after", stateAfter);
            details.put("sessions_ended", Integer.toString(ended));
            String action = "disabled".equals(stateAfter) && !"disabled".equals(stateBefore) ? "user.disabled"
                    : "user.changed";
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                    owner.actorName(), networkAddress, action, AuditResult.SUCCESS, "user", userId,
                    current.getString("email"), details));
            return new Change.Changed(new UserView(userId, current.getString("name"), current.getString("email"),
                    Permissions.apiRole(roleAfter), stateAfter, revision + 1));
        });
    }

    /** FR-ORG-003/3: the change would leave the organization without an active owner. */
    static boolean removesLastOwner(String roleBefore, String stateBefore, String roleAfter, String stateAfter,
            long activeOwners) {
        boolean wasActiveOwner = "owner".equals(roleBefore) && "active".equals(stateBefore);
        boolean staysActiveOwner = "owner".equals(roleAfter) && "active".equals(stateAfter);
        return wasActiveOwner && !staysActiveOwner && activeOwners <= 1;
    }

    // ---------------------------------------------------------------- invitations

    /** @throws InvalidInput for a wrong address (field {@code email}) or role (field {@code role}) */
    public Invitation invite(ConsolePrincipal owner, String email, String role, String requestId,
            String networkAddress) {
        EmailAddress address = EmailAddress.parse(email, "email");
        Role invited = Role.valueOf(storedRole(role).toUpperCase(java.util.Locale.ROOT));
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization(owner), Access.READ_WRITE, s -> {
            if (s.queryOne("SELECT id FROM app.user_account WHERE email = ? AND state = 'active'", address.value())
                    .isPresent()) {
                return new Invitation.AlreadyActive();
            }
            Invitations.Issued issued = invitations.issue(s, address, invited, now());
            TreeMap<String, String> details = new TreeMap<>();
            details.put("invitation_id", issued.id().toString());
            details.put("invitation_email", address.value());
            details.put("invitation_role", invited.code());
            details.put("invitation_expires_at", issued.expiresAt().toString());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                    owner.actorName(), networkAddress, "user.invited", AuditResult.SUCCESS, "invitation",
                    issued.id(), address.value(), details));
            return new Invitation.Invited(issued);
        });
    }

    public Invitations.Cancellation cancelInvitation(ConsolePrincipal owner, UUID id, String requestId,
            String networkAddress) {
        organization(owner);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization(owner), Access.READ_WRITE, s -> {
            Invitations.Cancellation result = invitations.cancel(s, id);
            if (result == Invitations.Cancellation.CANCELLED) {
                TreeMap<String, String> details = new TreeMap<>();
                details.put("invitation_id", id.toString());
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                        owner.actorName(), networkAddress, "user.invitation_cancelled", AuditResult.SUCCESS,
                        "invitation", id, null, details));
            }
            return result;
        });
    }

    /**
     * @throws InvalidInput for a wrong name (field {@code name}) or a password that FR-ORG-002/3 refuses (field
     *         {@code password}); checked before the link, so no storage is touched for such input
     */
    public Acceptance accept(String token, String name, String password, String requestId, String networkAddress) {
        String checkedName = name(name);
        if (!PasswordRule.acceptable(password)) {
            throw new InvalidInput("password");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        Optional<Invitations.Found> found = storage.inPlatform(Access.READ_ONLY,
                s -> invitations.find(s, token, now));
        if (found.isEmpty()) {
            return new Acceptance.LinkRefused();
        }
        String hash;
        try {
            hash = gate.run(() -> hashing.hash(password));
        } catch (PasswordGate.Overloaded e) {
            return new Acceptance.Busy();
        }
        Invitations.Found invitation = found.get();
        try {
            return storage.inOrganization(invitation.organization(), Access.READ_WRITE, s -> {
                Optional<Invitations.Claimed> claimed = invitations.claim(s, invitation.id(), now);
                if (claimed.isEmpty()) {
                    return new Acceptance.LinkRefused();
                }
                String address = claimed.get().email().value();
                if (s.queryOne("SELECT id FROM app.user_account WHERE email = ?", address).isPresent()) {
                    // Rolls the claim back: the invitation stays open, nothing is stored.
                    throw new AccountExists();
                }
                UUID user = UUID.randomUUID();
                s.update("INSERT INTO app.user_account (organization_id, id, email, name, role, state,"
                        + " password_hash, created_at, revision) VALUES (?, ?, ?, ?, ?, 'active', ?, ?, 1)",
                        invitation.organization(), user, address, checkedName, claimed.get().role().code(), hash,
                        now);
                TreeMap<String, String> details = new TreeMap<>();
                details.put("invitation_id", invitation.id().toString());
                details.put("role", claimed.get().role().code());
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, user, checkedName,
                        networkAddress, "user.accepted", AuditResult.SUCCESS, "user", user, address, details));
                return new Acceptance.Accepted(user);
            });
        } catch (AccountExists e) {
            return new Acceptance.AlreadyExists();
        }
    }

    /** An account with the invited address exists already in this organization; ends the transaction. */
    static final class AccountExists extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        AccountExists() {
            super("account exists");
        }
    }

    // ---------------------------------------------------------------- helpers

    /** API role (SRS §6.2) to stored role. */
    static String storedRole(String apiRole) {
        if (apiRole == null) {
            throw new InvalidInput("role");
        }
        return switch (apiRole) {
            case "owner" -> "owner";
            case "it_administrator" -> "it_administrator";
            case "read_only_operator" -> "read_only";
            default -> throw new InvalidInput("role");
        };
    }

    /** Name of a person: free text of 1 to 200 characters, not blank, no control character. */
    static String name(String value) {
        if (value == null || value.isBlank() || value.length() > 200) {
            throw new InvalidInput("name");
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                throw new InvalidInput("name");
            }
        }
        return value;
    }

    /** The owner's organization; only users with {@code user.manage} reach here (route rules). */
    private static OrganizationId organization(ConsolePrincipal owner) {
        if (owner == null || owner.organization() == null || !owner.permissions().contains("user.manage")) {
            throw new IllegalStateException("user administration: not an owner of an organization");
        }
        return owner.organization();
    }

    private static UserView view(Row r) {
        return new UserView(r.getUuid("id"), r.getString("name"), r.getString("email"),
                Permissions.apiRole(r.getString("role")), r.getString("state"), r.getLong("revision"));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
