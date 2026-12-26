package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Storage;

/**
 * Unwanted software (APP-01, application map 9.3, 9.4, 9.6): the organization's list of name patterns and the
 * programs on its devices that match one. A program matches when its name contains the pattern, case ignored.
 * Detection only: nothing is blocked or removed on the device.
 * <ul>
 * <li>Reading the list and the findings needs {@code device.read}; findings cover only devices the reader reaches
 * (D-186). Changing the list needs {@code policy.manage} with the whole organization; each change writes one audit
 * record in the same transaction.</li>
 * </ul>
 */
public class UnwantedSoftware {

    /** Most patterns one organization may keep. */
    public static final int MAX_PATTERNS = 200;
    /** Most findings one answer lists. */
    public static final int MAX_FINDINGS = 2000;

    public record Pattern(UUID id, String pattern, String note, Instant createdAt, String createdByName, int devices) {
    }

    public record Finding(UUID deviceId, String deviceName, String program, String version, UUID patternId,
            String pattern) {
    }

    public sealed interface Result {
        record Done(Pattern pattern) implements Result {
        }

        /** 409 {@code already_exists}. */
        record Used() implements Result {
        }

        /** 409 {@code limit_reached}. */
        record Full() implements Result {
        }

        /** 404. */
        record NotFound() implements Result {
        }

        /** 422 {@code invalid_value} with the field. */
        record Invalid(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public UnwantedSoftware(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    /** The patterns with the number of reached devices that have a matching program, by pattern. */
    public List<Pattern> list(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            String reach = DeviceScope.limited(reader) ? DeviceScope.IN_REACH : "";
            List<Object> parameters = new ArrayList<>();
            if (!reach.isEmpty()) {
                parameters.add(reader.actor());
            }
            return s.query("SELECT u.id, u.pattern, u.note, u.created_at, u.created_by_name,"
                    + " (SELECT count(DISTINCT d.id) FROM app.device_software w JOIN app.device d"
                    + " ON d.organization_id = w.organization_id AND d.id = w.device_id"
                    + " WHERE strpos(lower(w.name), lower(u.pattern)) > 0 AND d.state <> 'retired'" + reach
                    + ") AS devices FROM app.unwanted_software u ORDER BY lower(u.pattern)", parameters.toArray())
                    .stream().map(r -> new Pattern(r.getUuid("id"), r.getString("pattern"), r.getString("note"),
                            r.getInstant("created_at"), r.getString("created_by_name"),
                            r.getLong("devices").intValue()))
                    .toList();
        });
    }

    /** Programs on reached devices that match a pattern, by device name and program; at most {@link #MAX_FINDINGS}. */
    public List<Finding> findings(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "device.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            String reach = DeviceScope.limited(reader) ? DeviceScope.IN_REACH : "";
            Object[] parameters = reach.isEmpty() ? new Object[0] : new Object[] {reader.actor()};
            return s.query("SELECT d.id AS device_id, d.name AS device_name, w.name AS program, w.version,"
                    + " u.id AS pattern_id, u.pattern FROM app.device_software w"
                    + " JOIN app.device d ON d.organization_id = w.organization_id AND d.id = w.device_id"
                    + " JOIN app.unwanted_software u ON strpos(lower(w.name), lower(u.pattern)) > 0"
                    + " WHERE d.state <> 'retired'" + reach
                    + " ORDER BY lower(d.name), d.id, lower(w.name), w.version, lower(u.pattern) LIMIT "
                    + MAX_FINDINGS, parameters).stream()
                    .map(r -> new Finding(r.getUuid("device_id"), r.getString("device_name"), r.getString("program"),
                            r.getString("version").isEmpty() ? null : r.getString("version"),
                            r.getUuid("pattern_id"), r.getString("pattern")))
                    .toList();
        });
    }

    public Result add(ConsolePrincipal admin, String pattern, String note, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        String p = pattern == null ? "" : pattern.strip();
        if (p.length() < 2 || p.length() > 100 || control(p)) {
            return new Result.Invalid("pattern");
        }
        String n = note == null || note.isBlank() ? null : note.strip();
        if (n != null && (n.length() > 200 || control(n))) {
            return new Result.Invalid("note");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        UUID id = UUID.randomUUID();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            // One change at a time per organization: the organization row is the lock.
            s.queryOne("SELECT id FROM app.organization WHERE id = ? FOR UPDATE", organization);
            if (s.queryOne("SELECT id FROM app.unwanted_software WHERE lower(pattern) = lower(?)", p).isPresent()) {
                return new Result.Used();
            }
            long count = s.queryOne("SELECT count(*) AS n FROM app.unwanted_software").map(r -> r.getLong("n"))
                    .orElse(0L);
            if (count >= MAX_PATTERNS) {
                return new Result.Full();
            }
            String by = admin.actorName() == null || admin.actorName().isBlank() ? "unknown"
                    : admin.actorName().length() > 200 ? admin.actorName().substring(0, 200) : admin.actorName();
            s.update("INSERT INTO app.unwanted_software (organization_id, id, pattern, note, created_at,"
                    + " created_by_name) VALUES (?, ?, ?, ?, ?, ?)", organization, id, p, n, now, by);
            TreeMap<String, String> details = new TreeMap<>();
            if (n != null) {
                details.put("note", n);
            }
            record(s, admin, requestId, address, "software.unwanted_added", id, p, details);
            return new Result.Done(new Pattern(id, p, n, now, by, 0));
        });
    }

    public Result remove(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<String> pattern = s.queryOne("SELECT pattern FROM app.unwanted_software WHERE id = ? FOR UPDATE",
                    id).map(r -> r.getString("pattern"));
            if (pattern.isEmpty()) {
                return new Result.NotFound();
            }
            s.update("DELETE FROM app.unwanted_software WHERE id = ?", id);
            record(s, admin, requestId, address, "software.unwanted_removed", id, pattern.get(), new TreeMap<>());
            return new Result.Done(null);
        });
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID id, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "unwanted_software", id, name, details));
    }

    private static boolean control(String text) {
        return text.chars().anyMatch(Character::isISOControl);
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("unwanted software: not a user with " + permission);
        }
        return p.organization();
    }
}
