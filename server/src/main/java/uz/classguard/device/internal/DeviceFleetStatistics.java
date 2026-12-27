package uz.classguard.device.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import uz.classguard.device.api.FleetStatistics;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * Device numbers for the dashboard (map 14.2 to 14.5, 14.7; D-209 to D-212). Retired devices are not counted. A device
 * is online when its last contact is at most 90 seconds old (as in the device list). Programs are counted by name,
 * case ignored; an unwanted program is one whose name contains a pattern of the organization (APP-01).
 */
public final class DeviceFleetStatistics implements FleetStatistics {

    static final int TOP = 10;

    @Override
    public Fleet fleet(StorageSession s, ConsolePrincipal reader, Place place) {
        boolean limited = DeviceScope.limited(reader);
        String reach = limited ? DeviceScope.IN_REACH : "";
        List<Object> values = new ArrayList<>();
        if (limited) {
            values.add(reader.actor());
        }
        String where = "";
        if (place.room() != null) {
            where = " AND EXISTS (SELECT 1 FROM app.room_device m WHERE m.organization_id = d.organization_id"
                    + " AND m.device_id = d.id AND m.room_id = ?)";
            values.add(place.room());
        } else if (place.branch() != null) {
            where = " AND EXISTS (SELECT 1 FROM app.room_device m JOIN app.room r ON r.organization_id ="
                    + " m.organization_id AND r.id = m.room_id WHERE m.organization_id = d.organization_id"
                    + " AND m.device_id = d.id AND r.branch_id = ?)";
            values.add(place.branch());
        }
        Object[] user = values.toArray();
        String base = "WITH d AS (SELECT d.* FROM app.device d WHERE d.state <> 'retired'" + reach + where + ") ";

        Map<String, Long> byState = group(s, base + "SELECT state AS k, count(*) AS n FROM d GROUP BY state", user,
                List.of("pending", "active", "revoked"));
        Map<String, Long> byOs = group(s, base + "SELECT os AS k, count(*) AS n FROM d GROUP BY os", user,
                List.of("windows", "linux", "macos"));
        Map<String, Long> byOwnership = group(s, base + "SELECT ownership AS k, count(*) AS n FROM d GROUP BY ownership",
                user, List.of("corporate", "byod", "shared", "kiosk"));
        List<Count> versions = counts(s, base + "SELECT coalesce(agent_version, 'not reported') AS k, count(*) AS n"
                + " FROM d GROUP BY 1 ORDER BY n DESC, k LIMIT " + TOP, user);
        long total = byState.values().stream().mapToLong(Long::longValue).sum();
        Devices devices = new Devices(total, byState, byOs, byOwnership, versions);

        Row c = one(s, base + "SELECT"
                + " count(*) FILTER (WHERE last_seen_at >= now() - interval '90 seconds') AS online,"
                + " count(*) FILTER (WHERE last_seen_at < now() - interval '90 seconds') AS offline,"
                + " count(*) FILTER (WHERE last_seen_at IS NULL) AS never,"
                + " count(*) FILTER (WHERE last_seen_at >= now() - interval '24 hours') AS day,"
                + " count(*) FILTER (WHERE last_seen_at >= now() - interval '7 days') AS week FROM d", user);
        Connections connections = new Connections(n(c, "online"), n(c, "offline"), n(c, "never"), n(c, "day"),
                n(c, "week"));

        Structure structure = structure(s, reader, place, base, user);

        Row sec = one(s, base + "SELECT"
                + " count(*) FILTER (WHERE suspected_copy) AS copies,"
                + " count(*) FILTER (WHERE state = 'revoked' AND revoked_at >= now() - interval '30 days') AS revoked,"
                + " (SELECT count(*) FROM app.device_alert a JOIN d ON d.id = a.device_id"
                + "   WHERE a.closed_at IS NULL AND a.level = 'critical') AS critical,"
                + " (SELECT count(*) FROM app.device_alert a JOIN d ON d.id = a.device_id"
                + "   WHERE a.closed_at IS NULL AND a.level = 'warning') AS warning FROM d", user);
        Map<String, Long> protection = group(s, base + "SELECT coalesce(c.key_protection, 'not_reported') AS k,"
                + " count(*) AS n FROM d JOIN app.device_credential c ON c.device_id = d.id AND c.ended_at IS NULL"
                + " WHERE d.state = 'active' GROUP BY 1", user, List.of());
        Map<String, Long> alertKinds = group(s, base + "SELECT a.kind AS k, count(*) AS n FROM app.device_alert a"
                + " JOIN d ON d.id = a.device_id WHERE a.closed_at IS NULL GROUP BY a.kind", user, List.of());
        long withUnwanted = n(one(s, base + "SELECT count(DISTINCT d.id) AS n FROM d JOIN app.device_software w"
                + " ON w.device_id = d.id JOIN app.unwanted_software u ON strpos(lower(w.name), lower(u.pattern)) > 0",
                user), "n");
        Security security = new Security(n(sec, "copies"), protection, n(sec, "critical"), n(sec, "warning"),
                alertKinds, n(sec, "revoked"), withUnwanted);

        Row apps = one(s, base + "SELECT"
                + " (SELECT count(*) FROM app.device_inventory i JOIN d ON d.id = i.device_id) AS inventoried,"
                + " (SELECT count(DISTINCT lower(w.name)) FROM app.device_software w JOIN d ON d.id = w.device_id)"
                + " AS programs, (SELECT count(*) FROM app.unwanted_software) AS patterns", user);
        List<Count> top = counts(s, base + "SELECT min(w.name) AS k, count(DISTINCT d.id) AS n FROM app.device_software w"
                + " JOIN d ON d.id = w.device_id GROUP BY lower(w.name) ORDER BY n DESC, k LIMIT " + TOP, user);
        List<Count> topUnwanted = counts(s, base + "SELECT u.pattern AS k, count(DISTINCT d.id) AS n"
                + " FROM app.unwanted_software u JOIN app.device_software w ON strpos(lower(w.name), lower(u.pattern)) > 0"
                + " JOIN d ON d.id = w.device_id GROUP BY u.pattern ORDER BY n DESC, k LIMIT " + TOP, user);
        Applications applications = new Applications(n(apps, "inventoried"), n(apps, "programs"), top,
                n(apps, "patterns"), withUnwanted, topUnwanted);

        return new Fleet(devices, structure, connections, security, applications);
    }

    private static Structure structure(StorageSession s, ConsolePrincipal reader, Place place, String base,
            Object[] user) {
        long withoutRoom = n(one(s, base + "SELECT count(*) AS n FROM d WHERE NOT EXISTS (SELECT 1 FROM"
                + " app.room_device m WHERE m.device_id = d.id)", user), "n");
        if (!place.all()) {
            // One branch or room: its rooms the reader reaches; departments and groups cross branches, so none.
            long rooms = 0;
            java.util.Set<UUID> branches = new java.util.HashSet<>();
            for (Row r : s.query("SELECT id, branch_id FROM app.room")) {
                UUID id = r.getUuid("id");
                UUID branch = r.getUuid("branch_id");
                if (place.holds(branch, id) && (!DeviceScope.limited(reader) || reader.scope().reachesRoom(id))) {
                    rooms++;
                    branches.add(branch);
                }
            }
            return new Structure(branches.size(), rooms, 0, 0, 0);
        }
        if (!DeviceScope.limited(reader)) {
            Row r = s.queryOne("SELECT (SELECT count(*) FROM app.branch) AS branches, (SELECT count(*) FROM app.room)"
                    + " AS rooms, (SELECT count(*) FROM app.department) AS departments,"
                    + " (SELECT count(*) FROM app.device_group) AS groups").orElseThrow();
            return new Structure(n(r, "branches"), n(r, "rooms"), n(r, "departments"), n(r, "groups"), withoutRoom);
        }
        long rooms = 0;
        java.util.Set<UUID> branches = new java.util.HashSet<>();
        for (Row r : s.query("SELECT id, branch_id FROM app.room")) {
            if (reader.scope().reachesRoom(r.getUuid("id"))) {
                rooms++;
                branches.add(r.getUuid("branch_id"));
            }
        }
        // A limited reader sees no departments or groups of the whole organization, and no device without a room.
        return new Structure(branches.size(), rooms, 0, 0, 0);
    }

    @Override
    public Daily daily(StorageSession s) {
        Row r = s.queryOne("SELECT count(*) FILTER (WHERE state <> 'retired') AS devices,"
                + " count(*) FILTER (WHERE state = 'active') AS active,"
                + " count(*) FILTER (WHERE state <> 'retired' AND last_seen_at >= now() - interval '90 seconds') AS online,"
                + " count(*) FILTER (WHERE state <> 'retired' AND last_seen_at >= now() - interval '24 hours') AS day,"
                + " (SELECT count(*) FROM app.device_alert WHERE closed_at IS NULL AND level = 'critical') AS critical,"
                + " (SELECT count(*) FROM app.device_alert WHERE closed_at IS NULL AND level = 'warning') AS warning,"
                + " (SELECT count(DISTINCT x.id) FROM app.device x JOIN app.device_software w ON w.device_id = x.id"
                + "   JOIN app.unwanted_software u ON strpos(lower(w.name), lower(u.pattern)) > 0"
                + "   WHERE x.state <> 'retired') AS unwanted FROM app.device").orElseThrow();
        return new Daily(n(r, "devices"), n(r, "active"), n(r, "online"), n(r, "day"), n(r, "critical"),
                n(r, "warning"), n(r, "unwanted"));
    }

    private static Map<String, Long> group(StorageSession s, String sql, Object[] parameters, List<String> always) {
        Map<String, Long> out = new LinkedHashMap<>();
        always.forEach(k -> out.put(k, 0L));
        for (Row r : s.query(sql, parameters)) {
            out.put(r.getString("k"), n(r, "n"));
        }
        return out;
    }

    private static List<Count> counts(StorageSession s, String sql, Object[] parameters) {
        List<Count> out = new ArrayList<>();
        for (Row r : s.query(sql, parameters)) {
            out.add(new Count(r.getString("k"), n(r, "n")));
        }
        return List.copyOf(out);
    }

    private static Row one(StorageSession s, String sql, Object[] parameters) {
        return s.queryOne(sql, parameters).orElseThrow();
    }

    private static long n(Row r, String column) {
        Long v = r.getLong(column);
        return v == null ? 0 : v;
    }
}
