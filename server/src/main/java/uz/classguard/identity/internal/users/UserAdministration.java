package uz.classguard.identity.internal.users;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.password.PasswordRule;
import uz.classguard.identity.internal.password.TemporaryPassword;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.identity.internal.session.UserGrants;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.Invitations;
import uz.classguard.organization.api.Role;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessScope;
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
 * <li><b>Delegation</b> (D-187, {@link UserReach}): a holder of {@code user.manage} sees only the users within its
 * scope, changes only users whose permissions and scope it covers, and gives no role or scope beyond its own; a user
 * it sees but does not cover is shown with {@code manageable = false} and a change answers 403.</li>
 * <li><b>Scope</b> (D-186): the whole organization or up to 12 branches and 12 rooms; an owner always has the whole
 * organization. A change of scope ends the user's sessions like a change of role.</li>
 * </ul>
 */
public final class UserAdministration {

    /** SRS §6.1. */
    static final int DEFAULT_PAGE = 50;
    static final int MAX_PAGE = 200;

    /** At most this many branches and this many rooms in one scope (each list fits one audit detail). */
    static final int MAX_SCOPE_ENTRIES = 12;

    /** A branch or room of a scope, with its name. */
    public record ScopeEntry(UUID id, String name, UUID branchId) {
    }

    /** The scope of a user or invitation (D-186). */
    public record ScopeView(boolean organizationWide, List<ScopeEntry> branches, List<ScopeEntry> rooms) {

        static final ScopeView ORGANIZATION = new ScopeView(true, List.of(), List.of());
    }

    /**
     * One user of the list or the answer of a change (SRS §6.2). {@code manageable}: whether the reader may change
     * this user (D-187).
     */
    /** {@code emailVerified}: the user confirmed the address with an e-mailed code (D-243, map 1.16). */
    public record UserView(UUID id, String name, String email, String role, UUID customRoleId, String customRoleName,
            ScopeView scope, String state, long revision, boolean manageable, boolean emailVerified) {

        public UserView(UUID id, String name, String email, String role, String state, long revision) {
            this(id, name, email, role, null, null, ScopeView.ORGANIZATION, state, revision, true, false);
        }
    }

    public record Page(List<UserView> items, UUID nextCursor) {
    }

    /** A requested scope: the whole organization, or branches and rooms. */
    public record ScopeRequest(boolean organizationWide, Set<UUID> branches, Set<UUID> rooms) {

        public ScopeRequest {
            branches = branches == null ? Set.of() : Set.copyOf(branches);
            rooms = rooms == null ? Set.of() : Set.copyOf(rooms);
        }

        static final ScopeRequest ORGANIZATION = new ScopeRequest(true, Set.of(), Set.of());
    }

    /**
     * A change of one user: exactly one of role (with the custom role for {@code custom}), state and scope.
     *
     * @param role API role or {@code null}
     */
    public record ChangeRequest(String role, UUID customRoleId, String state, ScopeRequest scope, Long revision) {

        public ChangeRequest(String role, String state, Long revision) {
            this(role, null, state, null, revision);
        }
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

        /** The user or the new grant lies beyond the actor's own permissions or scope (D-187): 403. */
        record NotPermitted() implements Change {
        }
    }

    /** Result of creating an account with a one-time password (PO decision 2026-12-26). */
    public sealed interface Creation {
        /** The one-time password is for the answer only (shown once), never logged or recorded. */
        record Created(UserView user, String temporaryPassword) implements Creation {

            @Override
            public String toString() {
                return "Created[" + user.id() + "]";
            }
        }

        /** An account with this address exists already in the organization (409 {@code already_exists}). */
        record AlreadyExists() implements Creation {
        }

        /** The grant lies beyond the actor's own permissions or scope (D-187): 403. */
        record NotPermitted() implements Creation {
        }

        /** The password gate is full (503). */
        record Busy() implements Creation {
        }
    }

    public sealed interface Invitation {
        record Invited(Invitations.Issued issued) implements Invitation {
        }

        record AlreadyActive() implements Invitation {
        }

        /** The grant lies beyond the actor's own permissions or scope (D-187): 403. */
        record NotPermitted() implements Invitation {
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

    private static final String USER_COLUMNS = "u.id, u.name, u.email, u.state, u.revision, u.email_verified_at, "
            + UserGrants.COLUMNS;

    /**
     * One page of the users the reader reaches: every user for an organization-wide reader; for a limited reader only
     * limited users whose every scope entry lies within the reader's scope (D-187).
     */
    public Page list(ConsolePrincipal owner, UUID after, Integer limit) {
        int size = pageSize(limit);
        AccessScope reach = owner.scope();
        StringBuilder sql = new StringBuilder("SELECT " + USER_COLUMNS + UserGrants.JOIN + " WHERE true");
        List<Object> values = new ArrayList<>();
        if (!reach.organizationWide()) {
            sql.append(" AND u.scope = 'limited' AND EXISTS (SELECT 1 FROM app.user_scope x WHERE x.user_id = u.id)"
                    + " AND NOT EXISTS (SELECT 1 FROM app.user_scope x WHERE x.user_id = u.id"
                    // A scope row names a branch or a room, so the other is NULL; coalesce keeps "NULL = ANY"
                    // from making the whole test NULL, which hid the row from NOT EXISTS and showed users of other
                    // branches to a reader limited to some.
                    + " AND NOT (coalesce(x.branch_id = ANY (string_to_array(?, ',')::uuid[]), false)"
                    + " OR coalesce(x.room_id = ANY (string_to_array(?, ',')::uuid[]), false)))");
            values.add(joined(reach.branches()));
            values.add(joined(reach.rooms()));
        }
        if (after != null) {
            sql.append(" AND u.id > ?");
            values.add(after);
        }
        sql.append(" ORDER BY u.id LIMIT ?");
        values.add(size + 1);
        return storage.inOrganization(organization(owner), Access.READ_ONLY, s -> {
            List<Row> rows = s.query(sql.toString(), values.toArray());
            String actorRole = UserReach.actorRole(s, owner);
            List<UserView> items = new ArrayList<>();
            for (Row r : rows.subList(0, Math.min(size, rows.size()))) {
                items.add(view(s, owner, actorRole, r));
            }
            UUID next = rows.size() > size ? items.get(items.size() - 1).id() : null;
            return new Page(List.copyOf(items), next);
        });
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

    // ---------------------------------------------------------------- change of role, state or scope

    /**
     * @param role new role in the API form, or {@code null}
     * @param state {@code active} or {@code disabled}, or {@code null}; exactly one of role and state is given
     * @throws InvalidInput for a wrong role, state or revision
     */
    public Change change(ConsolePrincipal owner, UUID userId, String role, String state, Long revision,
            String requestId, String networkAddress) {
        return change(owner, userId, new ChangeRequest(role, state, revision), requestId, networkAddress);
    }

    /**
     * Changes role, state or scope of a user (FR-ORG-003, D-185 to D-187).
     *
     * @throws InvalidInput for a wrong role, custom role, state, scope or revision
     */
    public Change change(ConsolePrincipal owner, UUID userId, ChangeRequest request, String requestId,
            String networkAddress) {
        int given = (request.role() == null ? 0 : 1) + (request.state() == null ? 0 : 1)
                + (request.scope() == null ? 0 : 1);
        if (given != 1) {
            throw new InvalidInput(request.role() == null ? (request.state() == null ? "role" : "state") : "role");
        }
        String newRole = request.role() == null ? null : storedRole(request.role());
        if (newRole != null && "custom".equals(newRole) != (request.customRoleId() != null)) {
            throw new InvalidInput("customRoleId");
        }
        if (newRole == null && request.customRoleId() != null) {
            throw new InvalidInput("customRoleId");
        }
        String state = request.state();
        if (state != null && !"active".equals(state) && !"disabled".equals(state)) {
            throw new InvalidInput("state");
        }
        if (request.scope() != null) {
            checkScopeShape(request.scope());
        }
        Long revision = request.revision();
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        // FR-AUD-004/12, FR-ORG-003/4: disabling still works in the storage state (change and record together or
        // not at all); every other change of a user is refused with 503.
        if (!"disabled".equals(state)) {
            storageState.refuseOrdinaryChange();
        }
        return storage.inOrganization(organization(owner), Access.READ_WRITE, s -> {
            List<Row> locked = s.query("SELECT id, name, email, role, custom_role_id, scope, state, revision,"
                    + " email_verified_at"
                    + " FROM app.user_account WHERE id = ? OR (role = 'owner' AND state = 'active')"
                    + " ORDER BY id FOR UPDATE", userId);
            Optional<Row> target = locked.stream().filter(r -> userId.equals(r.getUuid("id"))).findFirst();
            if (target.isEmpty()) {
                return new Change.NotFound();
            }
            UserGrants.Grant before = UserGrants.read(s, userId).orElseThrow();
            String actorRole = UserReach.actorRole(s, owner);
            if (!UserReach.within(owner.scope(), before.organizationWide(), before.branches(), before.rooms())) {
                return new Change.NotFound();
            }
            if (!UserReach.covers(owner, actorRole, before)) {
                return new Change.NotPermitted();
            }
            Row current = target.get();
            if (current.getLong("revision") != revision.longValue()) {
                return new Change.OldRevision();
            }
            String roleBefore = current.getString("role");
            String stateBefore = current.getString("state");
            String roleAfter = newRole == null ? roleBefore : newRole;
            UUID customAfter = newRole == null ? before.customRoleId() : request.customRoleId();
            String stateAfter = state == null ? stateBefore : state;
            ScopeRequest scopeAfter = request.scope() != null ? request.scope()
                    : "owner".equals(roleAfter) ? ScopeRequest.ORGANIZATION
                    : new ScopeRequest(before.organizationWide(), before.branches(), before.rooms());
            if ("owner".equals(roleAfter) && !scopeAfter.organizationWide()) {
                throw new InvalidInput("scope");
            }
            Set<String> permissionsAfter;
            String customNameAfter = before.customRoleName();
            if ("custom".equals(roleAfter)) {
                Optional<Row> custom = s.queryOne("SELECT name, array_to_string(permissions, ',') AS p"
                        + " FROM app.custom_role WHERE id = ?", customAfter);
                if (custom.isEmpty()) {
                    throw new InvalidInput("customRoleId");
                }
                customNameAfter = custom.get().getString("name");
                permissionsAfter = Permissions.of("custom", custom.get().getString("p"));
            } else {
                permissionsAfter = Permissions.of(roleAfter);
            }
            if (request.scope() != null) {
                checkScopeExists(s, request.scope());
            }
            if (!UserReach.grantable(owner, actorRole, roleAfter, permissionsAfter, scopeAfter.organizationWide(),
                    scopeAfter.branches(), scopeAfter.rooms())) {
                return new Change.NotPermitted();
            }
            boolean scopeChanged = scopeAfter.organizationWide() != before.organizationWide()
                    || !scopeAfter.branches().equals(before.branches()) || !scopeAfter.rooms().equals(before.rooms());
            if (roleAfter.equals(roleBefore) && Objects.equals(customAfter, before.customRoleId())
                    && stateAfter.equals(stateBefore) && !scopeChanged) {
                return new Change.Changed(view(s, owner, actorRole, userId));
            }
            long activeOwners = locked.stream()
                    .filter(r -> "owner".equals(r.getString("role")) && "active".equals(r.getString("state"))).count();
            if (removesLastOwner(roleBefore, stateBefore, roleAfter, stateAfter, activeOwners)) {
                return new Change.LastOwner();
            }
            Instant now = now();
            // The SET list must not start with role: SqlTextCheck refuses the words "set role" anywhere.
            int changed = s.update("UPDATE app.user_account SET custom_role_id = ?, role = ?, scope = ?, state = ?,"
                    + " disabled_at = ?, revision = revision + 1 WHERE id = ? AND revision = ?", customAfter,
                    roleAfter, scopeAfter.organizationWide() ? "organization" : "limited", stateAfter,
                    "disabled".equals(stateAfter) ? now : null, userId, revision);
            if (changed != 1) {
                throw new IllegalStateException("user change: " + changed + " rows changed");
            }
            if (scopeChanged) {
                writeScope(s, owner.organization(), userId, scopeAfter);
            }
            int ended = s.update("UPDATE app.user_session SET ended_at = greatest(?, started_at), end_reason = ?"
                    + " WHERE user_id = ? AND ended_at IS NULL", now, "account_changed", userId);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("role_before", roleBefore);
            details.put("role_after", roleAfter);
            if (before.customRoleId() != null) {
                details.put("custom_role_before", before.customRoleId().toString());
            }
            if (customAfter != null) {
                details.put("custom_role_after", customAfter.toString());
                details.put("custom_role_name_after", customNameAfter);
            }
            details.put("state_before", stateBefore);
            details.put("state_after", stateAfter);
            if (scopeChanged) {
                putScope(details, "before", before.organizationWide(), before.branches(), before.rooms());
                putScope(details, "after", scopeAfter.organizationWide(), scopeAfter.branches(), scopeAfter.rooms());
            }
            details.put("sessions_ended", Integer.toString(ended));
            String action = "disabled".equals(stateAfter) && !"disabled".equals(stateBefore) ? "user.disabled"
                    : "user.changed";
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                    owner.actorName(), networkAddress, action, AuditResult.SUCCESS, "user", userId,
                    current.getString("email"), details));
            UserGrants.Grant after = new UserGrants.Grant(roleAfter, customAfter, customNameAfter, permissionsAfter,
                    scopeAfter.organizationWide(), scopeAfter.branches(), scopeAfter.rooms());
            return new Change.Changed(new UserView(userId, current.getString("name"), current.getString("email"),
                    Permissions.apiRole(roleAfter), customAfter, customNameAfter, scopeView(s, after), stateAfter,
                    revision + 1, UserReach.covers(owner, actorRole, after),
                    current.getInstant("email_verified_at") != null));
        });
    }

    /** FR-ORG-003/3: the change would leave the organization without an active owner. */
    static boolean removesLastOwner(String roleBefore, String stateBefore, String roleAfter, String stateAfter,
            long activeOwners) {
        boolean wasActiveOwner = "owner".equals(roleBefore) && "active".equals(stateBefore);
        boolean staysActiveOwner = "owner".equals(roleAfter) && "active".equals(stateAfter);
        return wasActiveOwner && !staysActiveOwner && activeOwners <= 1;
    }

    // ---------------------------------------------------------------- accounts with a one-time password

    /**
     * Creates an account with a one-time password (PO decision 2026-12-26: subscription product, no sign-up and no
     * invitation link). Same checks as an invitation: address, name, role or custom role, scope, and the actor's reach
     * (D-185 to D-187). The server generates the password, stores only its hash and marks the account
     * {@code password_change_required}: at the first sign-in (password, then the second factor) the user must set an
     * own password before anything else. Recorded as {@code user.created}, never with the password.
     *
     * @param scope the scope, or {@code null}: the whole organization for an organization-wide actor, else refused
     * @throws InvalidInput for a wrong address, name, role, custom role or scope
     */
    public Creation create(ConsolePrincipal owner, String email, String name, String role, UUID customRoleId,
            ScopeRequest scope, String requestId, String networkAddress) {
        EmailAddress address = EmailAddress.parse(email, "email");
        String checkedName = name(name);
        String stored = storedRole(role);
        if ("custom".equals(stored) != (customRoleId != null)) {
            throw new InvalidInput("customRoleId");
        }
        ScopeRequest wanted = scope == null ? ScopeRequest.ORGANIZATION : scope;
        checkScopeShape(wanted);
        if ("owner".equals(stored) && !wanted.organizationWide()) {
            throw new InvalidInput("scope");
        }
        Role granted = Role.valueOf(stored.toUpperCase(java.util.Locale.ROOT));
        storageState.refuseOrdinaryChange();
        String temporary = TemporaryPassword.generate();
        String hash;
        try {
            hash = gate.run(() -> hashing.hash(temporary));
        } catch (PasswordGate.Overloaded e) {
            return new Creation.Busy();
        }
        Instant now = now();
        OrganizationId organization = organization(owner);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Set<String> permissions;
            if (customRoleId != null) {
                Optional<Row> custom = s.queryOne("SELECT array_to_string(permissions, ',') AS p"
                        + " FROM app.custom_role WHERE id = ?", customRoleId);
                if (custom.isEmpty()) {
                    throw new InvalidInput("customRoleId");
                }
                permissions = Permissions.of("custom", custom.get().getString("p"));
            } else {
                permissions = Permissions.of(stored);
            }
            checkScopeExists(s, wanted);
            if (!UserReach.grantable(owner, UserReach.actorRole(s, owner), stored, permissions,
                    wanted.organizationWide(), wanted.branches(), wanted.rooms())) {
                return new Creation.NotPermitted();
            }
            if (s.queryOne("SELECT id FROM app.user_account WHERE email = ?", address.value()).isPresent()) {
                return new Creation.AlreadyExists();
            }
            UUID user = UUID.randomUUID();
            s.update("INSERT INTO app.user_account (organization_id, id, email, name, role, custom_role_id, scope,"
                    + " state, password_hash, password_change_required, created_at, revision)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, 'active', ?, true, ?, 1)",
                    organization, user, address.value(), checkedName, granted.code(), customRoleId,
                    wanted.organizationWide() ? "organization" : "limited", hash, now);
            if (!wanted.organizationWide()) {
                writeScope(s, organization, user, wanted);
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("role", granted.code());
            details.put("one_time_password", "issued");
            if (customRoleId != null) {
                details.put("custom_role", customRoleId.toString());
            }
            if (!wanted.organizationWide()) {
                putScope(details, "user", false, wanted.branches(), wanted.rooms());
            }
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                    owner.actorName(), networkAddress, "user.created", AuditResult.SUCCESS, "user", user,
                    address.value(), details));
            return new Creation.Created(view(s, owner, UserReach.actorRole(s, owner), user), temporary);
        });
    }

    // ---------------------------------------------------------------- invitations

    /** @throws InvalidInput for a wrong address (field {@code email}) or role (field {@code role}) */
    public Invitation invite(ConsolePrincipal owner, String email, String role, String requestId,
            String networkAddress) {
        return invite(owner, email, role, null, null, requestId, networkAddress);
    }

    /**
     * Invites a user with a role and scope (FR-ORG-002, D-185 to D-187). A limited actor must give a limited scope.
     *
     * @param scope the scope, or {@code null}: the whole organization for an organization-wide actor, else refused
     * @throws InvalidInput for a wrong address, role, custom role or scope
     */
    public Invitation invite(ConsolePrincipal owner, String email, String role, UUID customRoleId,
            ScopeRequest scope, String requestId, String networkAddress) {
        EmailAddress address = EmailAddress.parse(email, "email");
        String stored = storedRole(role);
        if ("custom".equals(stored) != (customRoleId != null)) {
            throw new InvalidInput("customRoleId");
        }
        ScopeRequest wanted = scope == null ? ScopeRequest.ORGANIZATION : scope;
        checkScopeShape(wanted);
        if ("owner".equals(stored) && !wanted.organizationWide()) {
            throw new InvalidInput("scope");
        }
        Role invited = Role.valueOf(stored.toUpperCase(java.util.Locale.ROOT));
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization(owner), Access.READ_WRITE, s -> {
            Set<String> permissions;
            if (customRoleId != null) {
                Optional<Row> custom = s.queryOne("SELECT array_to_string(permissions, ',') AS p"
                        + " FROM app.custom_role WHERE id = ?", customRoleId);
                if (custom.isEmpty()) {
                    throw new InvalidInput("customRoleId");
                }
                permissions = Permissions.of("custom", custom.get().getString("p"));
            } else {
                permissions = Permissions.of(stored);
            }
            checkScopeExists(s, wanted);
            if (!UserReach.grantable(owner, UserReach.actorRole(s, owner), stored, permissions,
                    wanted.organizationWide(), wanted.branches(), wanted.rooms())) {
                return new Invitation.NotPermitted();
            }
            if (s.queryOne("SELECT id FROM app.user_account WHERE email = ? AND state = 'active'", address.value())
                    .isPresent()) {
                return new Invitation.AlreadyActive();
            }
            Invitations.Issued issued = invitations.issue(s, address, new Invitations.Grant(invited, customRoleId,
                    wanted.organizationWide(), wanted.branches(), wanted.rooms()), now());
            TreeMap<String, String> details = new TreeMap<>();
            details.put("invitation_id", issued.id().toString());
            details.put("invitation_email", address.value());
            details.put("invitation_role", invited.code());
            if (customRoleId != null) {
                details.put("invitation_custom_role", customRoleId.toString());
            }
            if (!wanted.organizationWide()) {
                putScope(details, "invitation", false, wanted.branches(), wanted.rooms());
            }
            details.put("invitation_expires_at", issued.expiresAt().toString());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(),
                    owner.actorName(), networkAddress, "user.invited", AuditResult.SUCCESS, "invitation",
                    issued.id(), address.value(), details));
            return new Invitation.Invited(issued);
        });
    }

    /** Cancels an invitation; one beyond the actor's permissions or scope is not found (D-187). */
    public Invitations.Cancellation cancelInvitation(ConsolePrincipal owner, UUID id, String requestId,
            String networkAddress) {
        organization(owner);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization(owner), Access.READ_WRITE, s -> {
            Optional<Invitations.Grant> grant = invitations.grant(s, id);
            if (grant.isEmpty() || !invitationReachable(s, owner, grant.get())) {
                return Invitations.Cancellation.NOT_FOUND;
            }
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

    private static boolean invitationReachable(StorageSession s, ConsolePrincipal owner, Invitations.Grant grant) {
        Set<String> permissions;
        if (grant.customRoleId() != null) {
            permissions = s.queryOne("SELECT array_to_string(permissions, ',') AS p FROM app.custom_role WHERE id = ?",
                    grant.customRoleId()).map(r -> Permissions.of("custom", r.getString("p"))).orElse(Set.of());
        } else {
            permissions = Permissions.of(grant.role().code());
        }
        return UserReach.grantable(owner, UserReach.actorRole(s, owner), grant.role().code(), permissions,
                grant.organizationWide(), grant.branches(), grant.rooms());
    }

    // ---------------------------------------------------------------- scope helpers

    private static void checkScopeShape(ScopeRequest scope) {
        if (scope.organizationWide() && (!scope.branches().isEmpty() || !scope.rooms().isEmpty())) {
            throw new InvalidInput("scope");
        }
        if (!scope.organizationWide() && scope.branches().isEmpty() && scope.rooms().isEmpty()) {
            throw new InvalidInput("scope");
        }
        if (scope.branches().size() > MAX_SCOPE_ENTRIES || scope.rooms().size() > MAX_SCOPE_ENTRIES) {
            throw new InvalidInput("scope");
        }
    }

    /** Every named branch and room exists in the organization (a foreign identifier is simply not found). */
    private static void checkScopeExists(StorageSession s, ScopeRequest scope) {
        for (UUID branch : scope.branches()) {
            if (s.queryOne("SELECT id FROM app.branch WHERE id = ?", branch).isEmpty()) {
                throw new InvalidInput("scope");
            }
        }
        for (UUID room : scope.rooms()) {
            if (s.queryOne("SELECT id FROM app.room WHERE id = ?", room).isEmpty()) {
                throw new InvalidInput("scope");
            }
        }
    }

    static void writeScope(StorageSession s, OrganizationId organization, UUID user, ScopeRequest scope) {
        s.update("DELETE FROM app.user_scope WHERE user_id = ?", user);
        for (UUID branch : scope.branches()) {
            s.update("INSERT INTO app.user_scope (organization_id, id, user_id, branch_id) VALUES (?, ?, ?, ?)",
                    organization, UUID.randomUUID(), user, branch);
        }
        for (UUID room : scope.rooms()) {
            s.update("INSERT INTO app.user_scope (organization_id, id, user_id, room_id) VALUES (?, ?, ?, ?)",
                    organization, UUID.randomUUID(), user, room);
        }
    }

    private static void putScope(TreeMap<String, String> details, String suffix, boolean whole, Set<UUID> branches,
            Set<UUID> rooms) {
        String prefix = suffix.equals("invitation") ? "invitation_scope" : "scope_" + suffix;
        details.put(prefix, whole ? "organization" : "limited");
        if (!whole) {
            details.put(prefix + "_branches", joined(branches));
            details.put(prefix + "_rooms", joined(rooms));
        }
    }

    static String joined(Set<UUID> ids) {
        return ids.stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
    }

    private static ScopeView scopeView(StorageSession s, UserGrants.Grant g) {
        if (g.organizationWide()) {
            return ScopeView.ORGANIZATION;
        }
        List<ScopeEntry> branches = new ArrayList<>();
        for (UUID b : g.branches()) {
            s.queryOne("SELECT name FROM app.branch WHERE id = ?", b)
                    .ifPresent(r -> branches.add(new ScopeEntry(b, r.getString("name"), b)));
        }
        List<ScopeEntry> rooms = new ArrayList<>();
        for (UUID room : g.rooms()) {
            s.queryOne("SELECT name, branch_id FROM app.room WHERE id = ?", room)
                    .ifPresent(r -> rooms.add(new ScopeEntry(room, r.getString("name"), r.getUuid("branch_id"))));
        }
        branches.sort(Comparator.comparing(ScopeEntry::name, String.CASE_INSENSITIVE_ORDER));
        rooms.sort(Comparator.comparing(ScopeEntry::name, String.CASE_INSENSITIVE_ORDER));
        return new ScopeView(false, List.copyOf(branches), List.copyOf(rooms));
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
        return accept(token, checkedName, password, false, requestId, networkAddress);
    }

    /**
     * The first owner of a new organization (D-232): the Platform Operator's creation leaves an open first-owner
     * invitation inside the server; it is accepted here at once with a generated one-time password that the owner must
     * replace at the first sign-in. The link itself never leaves the server.
     */
    public FirstOwner acceptFirstOwner(String token, String name, String requestId, String networkAddress) {
        String checkedName = name(name);
        String password = TemporaryPassword.generate();
        return switch (accept(token, checkedName, password, true, requestId, networkAddress)) {
            case Acceptance.Accepted accepted -> new FirstOwner.Issued(accepted.user(), password);
            case Acceptance.Busy busy -> new FirstOwner.Busy();
            default -> new FirstOwner.Refused();
        };
    }

    /** Outcome of {@link #acceptFirstOwner}; {@code toString()} of Issued hides the password. */
    public sealed interface FirstOwner {
        record Issued(UUID user, String temporaryPassword) implements FirstOwner {
            @Override
            public String toString() {
                return "Issued[user=" + user + ", temporaryPassword=hidden]";
            }
        }

        record Refused() implements FirstOwner {
        }

        record Busy() implements FirstOwner {
        }
    }

    private Acceptance accept(String token, String checkedName, String password, boolean oneTimePassword,
            String requestId, String networkAddress) {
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
                Invitations.Grant grant = claimed.get().grant();
                if (grant.customRoleId() != null && s.queryOne("SELECT id FROM app.custom_role WHERE id = ?",
                        grant.customRoleId()).isEmpty()) {
                    // The custom role was deleted after the invitation: the link can no longer give it.
                    throw new RoleGone();
                }
                UUID user = UUID.randomUUID();
                s.update("INSERT INTO app.user_account (organization_id, id, email, name, role, custom_role_id, scope,"
                        + " state, password_hash, created_at, revision, password_change_required)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, 'active', ?, ?, 1, ?)",
                        invitation.organization(), user, address, checkedName, grant.role().code(),
                        grant.customRoleId(), grant.organizationWide() ? "organization" : "limited", hash, now,
                        oneTimePassword);
                if (!grant.organizationWide()) {
                    writeScope(s, invitation.organization(), user, new ScopeRequest(false, grant.branches(),
                            grant.rooms()));
                }
                TreeMap<String, String> details = new TreeMap<>();
                details.put("invitation_id", invitation.id().toString());
                details.put("role", grant.role().code());
                if (oneTimePassword) {
                    details.put("one_time_password", "issued");
                }
                if (grant.customRoleId() != null) {
                    details.put("custom_role", grant.customRoleId().toString());
                }
                if (!grant.organizationWide()) {
                    putScope(details, "invitation", false, grant.branches(), grant.rooms());
                }
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, user, checkedName,
                        networkAddress, "user.accepted", AuditResult.SUCCESS, "user", user, address, details));
                return new Acceptance.Accepted(user);
            });
        } catch (AccountExists e) {
            return new Acceptance.AlreadyExists();
        } catch (RoleGone e) {
            return new Acceptance.LinkRefused();
        }
    }

    /** The invitation's custom role no longer exists; ends the transaction, the invitation stays open. */
    static final class RoleGone extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        RoleGone() {
            super("custom role gone");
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
            case "custom" -> "custom";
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

    private static UserView view(StorageSession s, ConsolePrincipal reader, String readerRole, Row r) {
        UUID id = r.getUuid("id");
        UserGrants.Grant grant = UserGrants.fromRow(s, id, r);
        return new UserView(id, r.getString("name"), r.getString("email"), Permissions.apiRole(grant.role()),
                grant.customRoleId(), grant.customRoleName(), scopeView(s, grant), r.getString("state"),
                r.getLong("revision"), UserReach.covers(reader, readerRole, grant),
                r.getInstant("email_verified_at") != null);
    }

    private static UserView view(StorageSession s, ConsolePrincipal reader, String readerRole, UUID id) {
        Row r = s.queryOne("SELECT " + USER_COLUMNS + UserGrants.JOIN + " WHERE u.id = ?", id).orElseThrow();
        return view(s, reader, readerRole, r);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
