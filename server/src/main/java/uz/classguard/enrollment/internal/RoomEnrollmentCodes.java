package uz.classguard.enrollment.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Room enrollment codes (classroom track C-7, D-176; SRS FR-DEV-001 alternative flow, criterion 4). Every route needs
 * {@code device.enroll} and a scope that reaches the room (D-186); a room outside the scope looks unknown (404).
 * <ul>
 * <li>Creating makes one code for one room with {@code maxUses} 1 to 500 (default 50) and an optional label. The value
 * (160 random bits, {@link RoomCodeSecrets}) is returned once; the database keeps its SHA-256 hex. It ends exactly 7
 * days after creation. More than 200 open codes in the organization: {@link Result.TooManyOpen}; creations of one
 * organization are serialized on its row so that the limit holds. The room is locked against deletion meanwhile.</li>
 * <li>Listing (per room) shows metadata and the number of uses, never a value or a hash. Shown states: {@code open},
 * {@code expired} (open after its end), {@code used_up} (open with every use taken), {@code cancelled}.</li>
 * <li>Cancelling locks the code row; an open one (also expired or used up) becomes cancelled with one record, a
 * cancelled one stays as it is without a second record. Devices already enrolled stay.</li>
 * </ul>
 * Every change writes its audit record ({@code enrollment.room_code_created}, {@code enrollment.room_code_cancelled})
 * in the same transaction and is refused in the storage state. The use of a code by an agent is
 * {@link EnrollmentRedemption}.
 */
public class RoomEnrollmentCodes {

    public static final int DEFAULT_USES = 50;
    public static final int MAX_USES = 500;
    public static final int MAX_OPEN = 200;
    public static final int MAX_LISTED = 200;
    public static final Duration LIFETIME = Duration.ofDays(7);
    public static final Set<String> STATES = Set.of("open", "expired", "used_up", "cancelled");
    static final String PERMISSION = "device.enroll";

    /** A new code. {@link #toString()} never shows the value. */
    public record Created(UUID id, UUID roomId, String code, String label, int maxUses, Instant expiresAt) {
        @Override
        public String toString() {
            return "Created[id=" + id + ", code=(hidden), maxUses=" + maxUses + ", expiresAt=" + expiresAt + "]";
        }
    }

    public record Listed(UUID id, UUID roomId, String label, String state, int maxUses, int useCount,
            Instant createdAt, String createdByName, Instant expiresAt, Instant cancelledAt, String cancelledByName,
            Instant lastUsedAt) {
    }

    public sealed interface Result {
        record Made(Created code) implements Result {
        }

        record Listing(List<Listed> items) implements Result {
        }

        /** Cancelled now ({@code changed}) or already before. */
        record Cancelled(boolean changed) implements Result {
        }

        /** No such room or code in the user's reach. */
        record NotFound() implements Result {
        }

        /** 409: the organization has {@link #MAX_OPEN} open codes. */
        record TooManyOpen(long open) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final RoomReach rooms;
    private final Clock clock;

    public RoomEnrollmentCodes(Storage storage, AuditLog audit, AuditStorageState storageState, RoomReach rooms,
            Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.rooms = rooms;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- reading

    public Result list(ConsolePrincipal reader, UUID room) {
        OrganizationId organization = organization(reader);
        if (!reader.scope().reachesRoom(room)) {
            return new Result.NotFound();
        }
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            if (rooms.names(s, List.of(room)).isEmpty()) {
                return new Result.NotFound();
            }
            List<Listed> items = new ArrayList<>();
            for (Row r : s.query("SELECT id, room_id, label, CASE WHEN state = 'cancelled' THEN 'cancelled'"
                    + " WHEN expires_at <= ? THEN 'expired' WHEN use_count >= max_uses THEN 'used_up' ELSE 'open' END"
                    + " AS shown_state, max_uses, use_count, created_at, created_by_name, expires_at, cancelled_at,"
                    + " cancelled_by_name, last_used_at FROM app.room_enrollment_code WHERE room_id = ?"
                    + " ORDER BY created_at DESC, id DESC LIMIT ?", now, room, MAX_LISTED)) {
                items.add(new Listed(r.getUuid("id"), r.getUuid("room_id"), r.getString("label"),
                        r.getString("shown_state"), r.getInteger("max_uses"), r.getInteger("use_count"),
                        r.getInstant("created_at"), r.getString("created_by_name"), r.getInstant("expires_at"),
                        r.getInstant("cancelled_at"), r.getString("cancelled_by_name"), r.getInstant("last_used_at")));
            }
            return new Result.Listing(List.copyOf(items));
        });
    }

    // ---------------------------------------------------------------- changes

    /** Creates one code for the room; {@code maxUses} null means {@link #DEFAULT_USES}. */
    public Result create(ConsolePrincipal admin, UUID room, Integer maxUses, String label, String requestId,
            String address) {
        OrganizationId organization = organization(admin);
        int uses = maxUses == null ? DEFAULT_USES : maxUses;
        if (uses < 1 || uses > MAX_USES) {
            throw new EnrollmentInvalid("maxUses");
        }
        String checkedLabel = EnrollmentTokens.label(label);
        if (!admin.scope().reachesRoom(room)) {
            return new Result.NotFound();
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        Instant expires = now.plus(LIFETIME);
        String value = RoomCodeSecrets.newValue();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            // Lock order: the organization row (serializes the limit), then the room (against its deletion).
            s.queryOne("SELECT id FROM app.organization WHERE id = ? FOR NO KEY UPDATE", organization);
            Map<UUID, String> found = rooms.lockExisting(s, List.of(room));
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            long open = s.queryOne("SELECT count(*) AS open FROM app.room_enrollment_code WHERE state = 'open'"
                    + " AND expires_at > ? AND use_count < max_uses", now).map(r -> r.getLong("open")).orElse(0L);
            if (open >= MAX_OPEN) {
                return new Result.TooManyOpen(open);
            }
            UUID id = UUID.randomUUID();
            s.update("INSERT INTO app.room_enrollment_code (organization_id, id, room_id, code_hash, label, state,"
                    + " max_uses, created_at, created_by, created_by_name, expires_at)"
                    + " VALUES (?, ?, ?, ?, ?, 'open', ?, ?, ?, ?, ?)", organization, id, room,
                    RoomCodeSecrets.hash(RoomCodeSecrets.normalize(value)), checkedLabel, uses, now, admin.actor(),
                    actorName(admin), expires);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("room_id", room.toString());
            details.put("room_name", found.get(room));
            details.put("max_uses", Integer.toString(uses));
            details.put("expires_at", expires.toString());
            // The value is shown once, in the answer to this request; the record never contains it.
            details.put("shown_once", "true");
            if (checkedLabel != null) {
                details.put("label", checkedLabel);
            }
            record(s, admin, requestId, address, "enrollment.room_code_created", id, checkedLabel, details);
            return new Result.Made(new Created(id, room, value, checkedLabel, uses, expires));
        });
    }

    public Result cancel(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT room_id, state, label, use_count, max_uses, expires_at"
                    + " FROM app.room_enrollment_code WHERE id = ? FOR UPDATE", id);
            if (found.isEmpty() || !admin.scope().reachesRoom(found.get().getUuid("room_id"))) {
                return new Result.NotFound();
            }
            Row r = found.get();
            if ("cancelled".equals(r.getString("state"))) {
                return new Result.Cancelled(false);
            }
            s.update("UPDATE app.room_enrollment_code SET state = 'cancelled', cancelled_at = ?, cancelled_by_name = ?"
                    + " WHERE id = ? AND state = 'open'", now, actorName(admin), id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("room_id", r.getUuid("room_id").toString());
            details.put("uses", Integer.toString(r.getInteger("use_count")));
            details.put("expired_before", Boolean.toString(!r.getInstant("expires_at").isAfter(now)));
            record(s, admin, requestId, address, "enrollment.room_code_cancelled", id, r.getString("label"), details);
            return new Result.Cancelled(true);
        });
    }

    // ---------------------------------------------------------------- helpers

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID code, String label, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "room_enrollment_code", code,
                label == null ? "Room enrollment code" : label, details));
    }

    private static String actorName(ConsolePrincipal admin) {
        String name = admin.actorName() == null || admin.actorName().isBlank() ? "unknown" : admin.actorName();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains(PERMISSION)) {
            throw new IllegalStateException("room enrollment codes: not a user with " + PERMISSION);
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
