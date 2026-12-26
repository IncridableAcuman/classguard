package uz.classguard.organization.internal;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvitationToken;
import uz.classguard.organization.api.Invitations;
import uz.classguard.organization.api.Role;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/** {@link Invitations} on the table {@code app.invitation} (change files 0004 and 0012). */
@Component
class InvitationService implements Invitations {

    /** FR-ORG-002: 72 hours. */
    static final Duration VALIDITY = OrganizationCreationService.INVITATION_VALIDITY;

    /** Form of a token made by {@link InvitationSecrets}: 32 bytes as Base64url without padding. */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");

    @Override
    public Issued issue(StorageSession session, EmailAddress email, Grant grant, Instant now) {
        requireOrganization(session);
        Instant created = now.truncatedTo(ChronoUnit.MICROS);
        UUID id = UUID.randomUUID();
        InvitationToken token = InvitationSecrets.newToken();
        Instant expires = created.plus(VALIDITY);
        session.update("INSERT INTO app.invitation (organization_id, id, email, role, custom_role_id, scope,"
                + " first_owner, token_hash, created_at, expires_at, state, revision)"
                + " VALUES (?, ?, ?, ?, ?, ?, false, ?, ?, ?, 'open', 1)",
                session.organization().orElseThrow(), id, email.value(), grant.role().code(), grant.customRoleId(),
                grant.organizationWide() ? "organization" : "limited", InvitationSecrets.hash(token), created,
                expires);
        for (UUID branch : grant.branches()) {
            session.update("INSERT INTO app.invitation_scope (organization_id, id, invitation_id, branch_id)"
                    + " VALUES (?, ?, ?, ?)", session.organization().orElseThrow(), UUID.randomUUID(), id, branch);
        }
        for (UUID room : grant.rooms()) {
            session.update("INSERT INTO app.invitation_scope (organization_id, id, invitation_id, room_id)"
                    + " VALUES (?, ?, ?, ?)", session.organization().orElseThrow(), UUID.randomUUID(), id, room);
        }
        return new Issued(id, token, expires);
    }

    @Override
    public Optional<Grant> grant(StorageSession session, UUID id) {
        requireOrganization(session);
        return session.queryOne("SELECT role, custom_role_id, scope FROM app.invitation WHERE id = ?", id)
                .map(r -> grant(session, id, r));
    }

    private static Grant grant(StorageSession session, UUID id, Row r) {
        Set<UUID> branches = new HashSet<>();
        Set<UUID> rooms = new HashSet<>();
        boolean whole = !"limited".equals(r.getString("scope"));
        if (!whole) {
            for (Row x : session.query("SELECT branch_id, room_id FROM app.invitation_scope WHERE invitation_id = ?",
                    id)) {
                if (x.getUuid("branch_id") != null) {
                    branches.add(x.getUuid("branch_id"));
                } else {
                    rooms.add(x.getUuid("room_id"));
                }
            }
        }
        return new Grant(Role.valueOf(r.getString("role").toUpperCase(Locale.ROOT)), r.getUuid("custom_role_id"),
                whole, branches, rooms);
    }

    @Override
    public Cancellation cancel(StorageSession session, UUID id) {
        requireOrganization(session);
        Optional<Row> row = session.queryOne("SELECT state FROM app.invitation WHERE id = ? FOR UPDATE", id);
        if (row.isEmpty()) {
            return Cancellation.NOT_FOUND;
        }
        if (!"open".equals(row.get().getString("state"))) {
            return Cancellation.NOT_OPEN;
        }
        session.update("UPDATE app.invitation SET state = 'cancelled', revision = revision + 1 WHERE id = ?", id);
        return Cancellation.CANCELLED;
    }

    @Override
    public Optional<Found> find(StorageSession platformSession, String token, Instant now) {
        if (platformSession.organization().isPresent()) {
            throw new IllegalStateException("invitation lookup: only in the platform context");
        }
        if (token == null || !TOKEN.matcher(token).matches()) {
            return Optional.empty();
        }
        return platformSession.queryOne("SELECT * FROM lookup.invitation(?)",
                InvitationSecrets.hash(new InvitationToken(token)))
                .filter(r -> usable(r.getString("state"), r.getInstant("expires_at"), now))
                .map(r -> new Found(new OrganizationId(r.getUuid("organization_id")), r.getUuid("invitation_id")));
    }

    @Override
    public Optional<Claimed> claim(StorageSession session, UUID id, Instant now) {
        requireOrganization(session);
        Optional<Row> row = session.queryOne("SELECT email, role, custom_role_id, scope, state, expires_at"
                + " FROM app.invitation WHERE id = ? FOR UPDATE", id);
        if (row.isEmpty() || !usable(row.get().getString("state"), row.get().getInstant("expires_at"), now)) {
            return Optional.empty();
        }
        int changed = session.update("UPDATE app.invitation SET state = 'accepted', revision = revision + 1"
                + " WHERE id = ? AND state = 'open'", id);
        if (changed != 1) {
            return Optional.empty();
        }
        return Optional.of(new Claimed(id, new EmailAddress(row.get().getString("email")),
                grant(session, id, row.get())));
    }

    /** FR-ORG-002/2: refused after use, after cancellation and after 72 hours. */
    static boolean usable(String state, Instant expiresAt, Instant now) {
        return "open".equals(state) && expiresAt != null && now.isBefore(expiresAt);
    }

    /** For the test of FR-ORG-002/2. */
    static boolean validityIs72Hours() {
        return VALIDITY.toHours() == 72;
    }

    private static void requireOrganization(StorageSession session) {
        if (session.organization().isEmpty()) {
            throw new IllegalStateException("invitations: only in the context of an organization");
        }
    }
}
