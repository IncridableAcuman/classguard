package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.internal.DeviceDirectory.Filter;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * Export of the device list (FR-ADM-003, AC-14.3; SRS §6.3 {@code GET /api/v1/device-export}): every device of the
 * own organization that the list filters of {@link DeviceDirectory} find, within the reader's reach (D-186), in the
 * list's order, with the room and branch. Read and recorded as {@code device.exported} (filters and row count, never
 * the rows) in one transaction. Needs {@code data.export} and {@code device.read}.
 */
public final class DeviceExport {

    /** Columns of the file, in order. */
    public static final List<String> COLUMNS = List.of("id", "name", "system", "system_version", "state",
            "connection", "last_seen", "agent_version", "ownership", "branch", "room", "tags");

    /** At most this many devices are written; more is refused, so a file is never silently cut short. */
    public static final int MAX_DEVICES = 50_000;

    public record Table(List<List<String>> rows) {
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;

    public DeviceExport(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    /** Empty when the reader lacks a permission; {@link TooMany} above {@link #MAX_DEVICES}. */
    public Optional<Table> export(ConsolePrincipal reader, Filter filter, String requestId, String address) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("data.export")
                || !reader.permissions().contains("device.read")) {
            return Optional.empty();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
            List<List<String>> rows = new ArrayList<>();
            String cursor = null;
            do {
                DeviceDirectory.Query q = DeviceDirectory.query(new Filter(filter.search(), filter.state(),
                        filter.connection(), filter.os(), filter.groupId(), filter.roomId(), filter.tag(), filter.sort(), cursor,
                        DeviceDirectory.MAX_PAGE, filter.branchId()), now, reader);
                List<Row> found = s.query(q.sql(), q.values().toArray());
                List<Row> page = found.subList(0, Math.min(q.size(), found.size()));
                for (Row r : page) {
                    if (rows.size() == MAX_DEVICES) {
                        throw new TooMany();
                    }
                    rows.add(row(s, r, now));
                }
                cursor = found.size() > q.size() ? DeviceDirectory.cursorOf(q.sort(), page.get(page.size() - 1)) : null;
            } while (cursor != null);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("rows", Integer.toString(rows.size()));
            put(details, "search", filter.search());
            put(details, "state", filter.state());
            put(details, "connection", filter.connection());
            put(details, "os", filter.os());
            put(details, "group_id", filter.groupId() == null ? null : filter.groupId().toString());
            put(details, "room_id", filter.roomId() == null ? null : filter.roomId().toString());
            put(details, "branch_id", filter.branchId() == null ? null : filter.branchId().toString());
            put(details, "tag", filter.tag());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, reader.actor(),
                    reader.actorName(), address, "device.exported", AuditResult.SUCCESS, "device", null, null,
                    details));
            return Optional.of(new Table(List.copyOf(rows)));
        });
    }

    private static List<String> row(uz.classguard.platform.api.StorageSession s, Row r, Instant now) {
        DeviceDirectory.Listed d = DeviceDirectory.listed(r, now);
        Optional<Row> place = s.queryOne("SELECT r.name AS room, b.name AS branch FROM app.room_device rd"
                + " JOIN app.room r ON r.organization_id = rd.organization_id AND r.id = rd.room_id"
                + " JOIN app.branch b ON b.organization_id = r.organization_id AND b.id = r.branch_id"
                + " WHERE rd.device_id = ?", d.id());
        List<String> row = new ArrayList<>();
        row.add(d.id().toString());
        row.add(d.name());
        row.add(d.os());
        row.add(r.getString("os_version"));
        row.add(d.state());
        row.add(d.connection());
        row.add(d.lastSeen() == null ? null : d.lastSeen().toString());
        row.add(d.agentVersion());
        row.add(r.getString("ownership"));
        row.add(place.map(p -> p.getString("branch")).orElse(null));
        row.add(place.map(p -> p.getString("room")).orElse(null));
        row.add(d.tags().isEmpty() ? null : String.join(", ", d.tags()));
        return row;
    }

    private static void put(TreeMap<String, String> details, String key, String value) {
        if (value != null) {
            details.put(key, value.length() > 100 ? value.substring(0, 100) : value);
        }
    }

    /** More devices than {@link #MAX_DEVICES} match. */
    public static final class TooMany extends RuntimeException {
        private static final long serialVersionUID = 1L;

        TooMany() {
            super("too many devices for one export", null, false, false);
        }
    }
}
