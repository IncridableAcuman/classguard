package uz.classguard.identity.internal.users;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;

/**
 * Custom roles of an organization (map sections 2.10 and 2.11, D-185, D-188). A custom role is a name and a set of
 * the organization's permission codes; a managing permission brings its reading permission (stored with it). Rules:
 * <ul>
 * <li>Every change needs {@code user.manage} and the whole organization (route rules) and gives no permission the
 * actor does not hold; a role holding more than the actor cannot be changed or deleted by it (D-187).</li>
 * <li>Names are unique in the organization regardless of capital letters (409 {@code already_exists}).</li>
 * <li>A change applies to every user of the role at the next request (permissions are read per request).</li>
 * <li>A role still given to a user or to an open invitation cannot be deleted (409 {@code state_conflict}).</li>
 * <li>Records {@code role.created}, {@code role.changed}, {@code role.deleted}.</li>
 * </ul>
 */
public final class CustomRoles {

    /** At most this many custom roles in one organization. */
    static final int MAX_ROLES = 50;

    /** A built-in role (SRS §5) as the list shows it. */
    public record BuiltIn(String code, Set<String> permissions, boolean grantable) {
    }

    /** A custom role; {@code grantable}: the reader holds every permission of the role. */
    public record View(UUID id, String name, Set<String> permissions, int users, long revision, boolean grantable) {
    }

    public record Listing(List<BuiltIn> builtIn, List<View> custom, Set<String> codes) {
    }

    public sealed interface Result {
        record Done(View role) implements Result {
        }

        record Deleted() implements Result {
        }

        record NotFound() implements Result {
        }

        record OldRevision() implements Result {
        }

        record AlreadyExists() implements Result {
        }

        /** Still given to a user or an open invitation, or the organization has the most roles already. */
        record InUse() implements Result {
        }

        /** Beyond the actor's own permissions (D-187). */
        record NotPermitted() implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;
    private final AuditStorageState storageState;

    public CustomRoles(Storage storage, AuditLog audit, Clock clock, AuditStorageState storageState) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
        this.storageState = storageState;
    }

    public Listing list(ConsolePrincipal actor) {
        OrganizationId organization = organization(actor);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            List<BuiltIn> builtIn = new ArrayList<>();
            for (String code : List.of("owner", "it_administrator", "read_only")) {
                Set<String> permissions = new TreeSet<>(Permissions.of(code));
                builtIn.add(new BuiltIn(Permissions.apiRole(code), permissions,
                        actor.permissions().containsAll(permissions)
                                && (!"owner".equals(code) || "owner".equals(UserReach.actorRole(s, actor)))));
            }
            List<View> custom = new ArrayList<>();
            for (Row r : s.query("SELECT c.id, c.name, array_to_string(c.permissions, ',') AS p, c.revision,"
                    + " (SELECT count(*) FROM app.user_account u WHERE u.custom_role_id = c.id) AS users"
                    + " FROM app.custom_role c ORDER BY lower(c.name), c.id")) {
                custom.add(view(actor, r));
            }
            return new Listing(List.copyOf(builtIn), List.copyOf(custom), new TreeSet<>(Permissions.ORGANIZATION));
        });
    }

    /** @throws InvalidInput for a wrong name or permission list */
    public Result create(ConsolePrincipal actor, String name, List<String> permissions, String requestId,
            String networkAddress) {
        String checkedName = name(name);
        Set<String> codes = codes(permissions);
        OrganizationId organization = organization(actor);
        if (!actor.permissions().containsAll(codes)) {
            return new Result.NotPermitted();
        }
        storageState.refuseOrdinaryChange();
        try {
            return storage.inOrganization(organization, Access.READ_WRITE, s -> {
                long count = s.queryOne("SELECT count(*) AS n FROM app.custom_role").orElseThrow().getLong("n");
                if (count >= MAX_ROLES) {
                    return new Result.InUse();
                }
                if (s.queryOne("SELECT id FROM app.custom_role WHERE lower(name) = lower(?)", checkedName)
                        .isPresent()) {
                    return new Result.AlreadyExists();
                }
                UUID id = UUID.randomUUID();
                s.update("INSERT INTO app.custom_role (organization_id, id, name, permissions, created_at, revision)"
                        + " VALUES (?, ?, ?, string_to_array(?, ','), ?, 1)", organization, id, checkedName,
                        String.join(",", codes), now());
                TreeMap<String, String> details = new TreeMap<>();
                details.put("permissions", String.join(",", codes));
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(),
                        actor.actorName(), networkAddress, "role.created", AuditResult.SUCCESS, "role", id,
                        checkedName, details));
                return new Result.Done(new View(id, checkedName, codes, 0, 1, true));
            });
        } catch (StorageException e) {
            if (e.kind() == StorageException.Kind.CONFLICT) {
                return new Result.AlreadyExists();
            }
            throw e;
        }
    }

    /**
     * Changes the name or the permissions (or both) of a custom role.
     *
     * @throws InvalidInput for a wrong name, permission list or revision
     */
    public Result change(ConsolePrincipal actor, UUID id, String name, List<String> permissions, Long revision,
            String requestId, String networkAddress) {
        if (name == null && permissions == null) {
            throw new InvalidInput("name");
        }
        String newName = name == null ? null : name(name);
        Set<String> newCodes = permissions == null ? null : codes(permissions);
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        OrganizationId organization = organization(actor);
        storageState.refuseOrdinaryChange();
        try {
            return storage.inOrganization(organization, Access.READ_WRITE, s -> {
                Optional<Row> found = s.queryOne("SELECT id, name, array_to_string(permissions, ',') AS p, revision"
                        + " FROM app.custom_role WHERE id = ? FOR UPDATE", id);
                if (found.isEmpty()) {
                    return new Result.NotFound();
                }
                Row r = found.get();
                Set<String> before = new TreeSet<>(Permissions.of("custom", r.getString("p")));
                if (!actor.permissions().containsAll(before)
                        || (newCodes != null && !actor.permissions().containsAll(newCodes))) {
                    return new Result.NotPermitted();
                }
                if (r.getLong("revision") != revision.longValue()) {
                    return new Result.OldRevision();
                }
                String nameAfter = newName == null ? r.getString("name") : newName;
                Set<String> after = newCodes == null ? before : newCodes;
                if (newName != null && !newName.equalsIgnoreCase(r.getString("name")) && s.queryOne(
                        "SELECT id FROM app.custom_role WHERE lower(name) = lower(?) AND id <> ?", newName, id)
                        .isPresent()) {
                    return new Result.AlreadyExists();
                }
                s.update("UPDATE app.custom_role SET name = ?, permissions = string_to_array(?, ','),"
                        + " revision = revision + 1 WHERE id = ? AND revision = ?", nameAfter, String.join(",", after),
                        id, revision);
                TreeMap<String, String> details = new TreeMap<>();
                details.put("name_before", r.getString("name"));
                details.put("name_after", nameAfter);
                details.put("permissions_before", String.join(",", before));
                details.put("permissions_after", String.join(",", after));
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(),
                        actor.actorName(), networkAddress, "role.changed", AuditResult.SUCCESS, "role", id,
                        nameAfter, details));
                int users = (int) s.queryOne("SELECT count(*) AS n FROM app.user_account WHERE custom_role_id = ?",
                        id).orElseThrow().getLong("n");
                return new Result.Done(new View(id, nameAfter, after, users, revision + 1, true));
            });
        } catch (StorageException e) {
            if (e.kind() == StorageException.Kind.CONFLICT) {
                return new Result.AlreadyExists();
            }
            throw e;
        }
    }

    public Result delete(ConsolePrincipal actor, UUID id, String requestId, String networkAddress) {
        OrganizationId organization = organization(actor);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name, array_to_string(permissions, ',') AS p"
                    + " FROM app.custom_role WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (!actor.permissions().containsAll(Permissions.of("custom", found.get().getString("p")))) {
                return new Result.NotPermitted();
            }
            if (s.queryOne("SELECT id FROM app.user_account WHERE custom_role_id = ? LIMIT 1", id).isPresent()
                    || s.queryOne("SELECT id FROM app.invitation WHERE custom_role_id = ? AND state = 'open'"
                            + " AND expires_at > ? LIMIT 1", id, now()).isPresent()) {
                return new Result.InUse();
            }
            s.update("DELETE FROM app.custom_role WHERE id = ?", id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("permissions", found.get().getString("p"));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(),
                    actor.actorName(), networkAddress, "role.deleted", AuditResult.SUCCESS, "role", id,
                    found.get().getString("name"), details));
            return new Result.Deleted();
        });
    }

    // ---------------------------------------------------------------- helpers

    private static View view(ConsolePrincipal actor, Row r) {
        Set<String> permissions = new TreeSet<>(Permissions.of("custom", r.getString("p")));
        return new View(r.getUuid("id"), r.getString("name"), permissions, (int) r.getLong("users"),
                r.getLong("revision"), actor.permissions().containsAll(permissions));
    }

    /** 1 to 60 characters, no control character, no leading or trailing space. */
    static String name(String value) {
        if (value == null || value.isEmpty() || value.length() > 60 || !value.equals(value.strip())) {
            throw new InvalidInput("name");
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                throw new InvalidInput("name");
            }
        }
        return value;
    }

    /** Known organization codes, at least one, each once; with the reading permissions they bring (D-188). */
    static Set<String> codes(List<String> values) {
        if (values == null || values.isEmpty() || values.size() > Permissions.ORGANIZATION.size()) {
            throw new InvalidInput("permissions");
        }
        Set<String> codes = new TreeSet<>();
        for (String value : values) {
            if (value == null || !Permissions.ORGANIZATION.contains(value) || !codes.add(value)) {
                throw new InvalidInput("permissions");
            }
        }
        return new TreeSet<>(Permissions.normalize(codes));
    }

    private static OrganizationId organization(ConsolePrincipal actor) {
        if (actor == null || actor.organization() == null || !actor.permissions().contains("user.manage")) {
            throw new IllegalStateException("custom roles: not a user with user.manage");
        }
        return actor.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
