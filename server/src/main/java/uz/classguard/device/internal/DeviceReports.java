package uz.classguard.device.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Reports of the device module (map 15.1, 15.2, 15.6): devices, the organization in numbers, and installed
 * applications. All need {@code device.read}; a limited reader (D-186) counts and sees only devices in reached
 * rooms. State now, no period.
 */
public final class DeviceReports {

    /** Most rows of one table. */
    static final int MAX_ROWS = 5000;

    private DeviceReports() {
    }

    public static List<ReportSource> all(Storage storage) {
        return List.of(new Devices(storage), new Organization(storage), new Applications(storage));
    }

    private abstract static class Base implements ReportSource {
        final Storage storage;

        Base(Storage storage) {
            this.storage = storage;
        }

        @Override
        public String permission() {
            return "device.read";
        }

        @Override
        public boolean periodic() {
            return false;
        }

        @Override
        public List<Section> build(ConsolePrincipal reader, Instant from, Instant to, String language) {
            if (reader == null || reader.organization() == null || !reader.permissions().contains(permission())) {
                throw new IllegalStateException("device reports: not a user with " + permission());
            }
            return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> {
                String reach = DeviceScope.limited(reader) ? DeviceScope.IN_REACH : "";
                Object[] parameters = reach.isEmpty() ? new Object[0] : new Object[] {reader.actor()};
                return sections(s, reach, parameters, language);
            });
        }

        abstract List<Section> sections(StorageSession s, String reach, Object[] parameters, String language);
    }

    /** 15.1: every reached device with its state, place, inventory and open alerts. */
    static final class Devices extends Base {
        Devices(Storage storage) {
            super(storage);
        }

        @Override
        public String id() {
            return "devices";
        }

        @Override
        public String title() {
            return ServerText.key("Devices");
        }

        @Override
        public String description() {
            return ServerText.key("Every computer with its state, connection, room, hardware, free disk space and open"
                    + " alerts.");
        }

        @Override
        List<Section> sections(StorageSession s, String reach, Object[] parameters, String language) {
            List<List<String>> rows = new ArrayList<>();
            for (Row r : s.query("SELECT d.name, d.os, d.state, d.last_seen_at, d.agent_version, d.suspected_copy,"
                    + " (d.last_seen_at IS NOT NULL AND d.last_seen_at > now() - interval '90 seconds') AS online,"
                    + " b.name AS branch, rm.name AS room, i.manufacturer, i.model, i.serial_number, i.system_name,"
                    + " i.system_version, i.disk_bytes, i.disk_free_bytes, i.software_count,"
                    + " array_to_string(d.tags, ', ') AS tag_list,"
                    + " (SELECT count(*) FROM app.device_alert a WHERE a.device_id = d.id AND a.closed_at IS NULL)"
                    + " AS alerts FROM app.device d"
                    + " LEFT JOIN app.room_device m ON m.organization_id = d.organization_id AND m.device_id = d.id"
                    + " LEFT JOIN app.room rm ON rm.organization_id = m.organization_id AND rm.id = m.room_id"
                    + " LEFT JOIN app.branch b ON b.organization_id = rm.organization_id AND b.id = rm.branch_id"
                    + " LEFT JOIN app.device_inventory i ON i.organization_id = d.organization_id"
                    + " AND i.device_id = d.id WHERE true" + reach + " ORDER BY lower(d.name), d.id LIMIT " + MAX_ROWS,
                    parameters)) {
                Long disk = r.getLong("disk_bytes");
                Long free = r.getLong("disk_free_bytes");
                String system = r.getString("system_name") == null ? null
                        : r.getString("system_name") + (r.getString("system_version") == null ? ""
                                : " " + r.getString("system_version"));
                rows.add(Arrays.asList(r.getString("name"), r.getString("os"), state(r.getString("state"), language),
                        r.getInstant("last_seen_at") == null ? ServerText.of(language, "never connected")
                                : Boolean.TRUE.equals(r.getBoolean("online")) ? ServerText.of(language, "online")
                                        : ServerText.of(language, "offline"),
                        text(r.getInstant("last_seen_at")), r.getString("branch"), r.getString("room"),
                        r.getString("agent_version"), r.getString("manufacturer"), r.getString("model"),
                        r.getString("serial_number"), system,
                        disk == null || free == null || disk == 0 ? null : Long.toString(Math.round(free * 100.0 / disk)),
                        r.getLong("software_count") == null ? null : r.getLong("software_count").toString(),
                        r.getLong("alerts").toString(), Boolean.TRUE.equals(r.getBoolean("suspected_copy"))
                                ? ServerText.of(language, "yes") : ServerText.of(language, "no"),
                        r.getString("tag_list") == null || r.getString("tag_list").isEmpty() ? null
                                : r.getString("tag_list")));
            }
            return List.of(new Section(ServerText.of(language, "Devices"), List.of(ServerText.of(language, "Name"),
                    ServerText.of(language, "Operating system"), ServerText.of(language, "State"),
                    ServerText.of(language, "Connection"), ServerText.of(language, "Last seen"),
                    ServerText.of(language, "Branch"), ServerText.of(language, "Room"),
                    ServerText.of(language, "Agent version"), ServerText.of(language, "Manufacturer"),
                    ServerText.of(language, "Model"), ServerText.of(language, "Serial number"),
                    ServerText.of(language, "System"), ServerText.of(language, "Free disk %"),
                    ServerText.of(language, "Programs"), ServerText.of(language, "Open alerts"),
                    ServerText.of(language, "Suspected copy"), ServerText.of(language, "Tags")), rows));
        }
    }

    /** 15.2: the organization in numbers. */
    static final class Organization extends Base {
        Organization(Storage storage) {
            super(storage);
        }

        @Override
        public String id() {
            return "organization";
        }

        @Override
        public String title() {
            return ServerText.key("Organization overview");
        }

        @Override
        public String description() {
            return ServerText.key("Computers by state, connection and system, the structure, and open alerts by kind.");
        }

        @Override
        List<Section> sections(StorageSession s, String reach, Object[] parameters, String language) {
            List<List<String>> computers = new ArrayList<>();
            Row c = s.queryOne("SELECT count(*) AS total,"
                    + " count(*) FILTER (WHERE d.state = 'active') AS active,"
                    + " count(*) FILTER (WHERE d.state = 'pending') AS pending,"
                    + " count(*) FILTER (WHERE d.state = 'revoked') AS revoked,"
                    + " count(*) FILTER (WHERE d.state = 'retired') AS retired,"
                    + " count(*) FILTER (WHERE d.state = 'active' AND d.last_seen_at > now() - interval '90 seconds')"
                    + " AS online,"
                    + " count(*) FILTER (WHERE d.state = 'active' AND d.last_seen_at <= now() - interval '90 seconds')"
                    + " AS offline,"
                    + " count(*) FILTER (WHERE d.suspected_copy) AS copies FROM app.device d WHERE true" + reach,
                    parameters).orElseThrow();
            for (String[] m : new String[][] {{ServerText.of(language, "All computers"), "total"},
                {ServerText.of(language, "Active"), "active"},
                {ServerText.of(language, "Waiting for approval"), "pending"},
                {ServerText.of(language, "Revoked"), "revoked"}, {ServerText.of(language, "Retired"), "retired"},
                {ServerText.of(language, "Active and online"), "online"},
                {ServerText.of(language, "Active and offline"), "offline"},
                {ServerText.of(language, "Suspected copies"), "copies"}}) {
                computers.add(List.of(m[0], c.getLong(m[1]).toString()));
            }
            List<List<String>> systems = new ArrayList<>();
            for (Row r : s.query("SELECT d.os, count(*) AS n FROM app.device d WHERE d.state <> 'retired'" + reach
                    + " GROUP BY d.os ORDER BY d.os", parameters)) {
                systems.add(List.of(r.getString("os"), r.getLong("n").toString()));
            }
            List<List<String>> structure = new ArrayList<>();
            for (String[] t : new String[][] {{ServerText.of(language, "Branches"), "app.branch"},
                {ServerText.of(language, "Rooms"), "app.room"},
                {ServerText.of(language, "Static groups"), "app.device_group"}}) {
                structure.add(List.of(t[0], s.queryOne("SELECT count(*) AS n FROM " + t[1]).orElseThrow()
                        .getLong("n").toString()));
            }
            List<List<String>> alerts = new ArrayList<>();
            for (Row r : s.query("SELECT a.kind, count(*) AS n FROM app.device_alert a JOIN app.device d"
                    + " ON d.organization_id = a.organization_id AND d.id = a.device_id WHERE a.closed_at IS NULL"
                    + reach + " GROUP BY a.kind ORDER BY a.kind", parameters)) {
                alerts.add(List.of(DeviceAlerts.label(r.getString("kind"), language), r.getLong("n").toString()));
            }
            String computersColumn = ServerText.of(language, "Computers");
            return List.of(new Section(ServerText.of(language, "Computers"),
                    List.of(ServerText.of(language, "Measure"), computersColumn), computers),
                    new Section(ServerText.of(language, "Operating systems"),
                            List.of(ServerText.of(language, "System"), computersColumn), systems),
                    new Section(ServerText.of(language, "Structure"),
                            List.of(ServerText.of(language, "Part"), ServerText.of(language, "Number")), structure),
                    new Section(ServerText.of(language, "Open alerts"),
                            List.of(ServerText.of(language, "Alert"), computersColumn), alerts));
        }
    }

    /** 15.6: installed programs across reached computers and unwanted software found. */
    static final class Applications extends Base {
        Applications(Storage storage) {
            super(storage);
        }

        @Override
        public String id() {
            return "applications";
        }

        @Override
        public String title() {
            return ServerText.key("Applications");
        }

        @Override
        public String description() {
            return ServerText.key("Installed programs by number of computers, their versions, and unwanted software"
                    + " found.");
        }

        @Override
        List<Section> sections(StorageSession s, String reach, Object[] parameters, String language) {
            List<List<String>> programs = new ArrayList<>();
            for (Row r : s.query("SELECT w.name, count(DISTINCT w.device_id) AS computers,"
                    + " string_agg(DISTINCT nullif(w.version, ''), ', ') AS versions FROM app.device_software w"
                    + " JOIN app.device d ON d.organization_id = w.organization_id AND d.id = w.device_id"
                    + " WHERE d.state <> 'retired'" + reach + " GROUP BY w.name ORDER BY computers DESC, lower(w.name)"
                    + " LIMIT " + MAX_ROWS, parameters)) {
                String versions = r.getString("versions");
                programs.add(Arrays.asList(r.getString("name"), r.getLong("computers").toString(),
                        versions != null && versions.length() > 300 ? versions.substring(0, 300) + "…" : versions));
            }
            List<List<String>> unwanted = new ArrayList<>();
            for (Row r : s.query("SELECT u.pattern, d.name AS device, w.name AS program, w.version"
                    + " FROM app.device_software w"
                    + " JOIN app.device d ON d.organization_id = w.organization_id AND d.id = w.device_id"
                    + " JOIN app.unwanted_software u ON strpos(lower(w.name), lower(u.pattern)) > 0"
                    + " WHERE d.state <> 'retired'" + reach
                    + " ORDER BY lower(u.pattern), lower(d.name), lower(w.name) LIMIT " + MAX_ROWS, parameters)) {
                unwanted.add(Arrays.asList(r.getString("pattern"), r.getString("device"), r.getString("program"),
                        r.getString("version").isEmpty() ? null : r.getString("version")));
            }
            Row c = s.queryOne("SELECT count(*) FILTER (WHERE i.software_count IS NOT NULL) AS listed,"
                    + " count(*) AS total FROM app.device d LEFT JOIN app.device_inventory i"
                    + " ON i.organization_id = d.organization_id AND i.device_id = d.id WHERE d.state = 'active'"
                    + reach, parameters).orElseThrow();
            String computersColumn = ServerText.of(language, "Computers");
            return List.of(new Section(ServerText.of(language, "Coverage"),
                    List.of(ServerText.of(language, "Measure"), computersColumn), List.of(
                    List.of(ServerText.of(language, "Active computers"), c.getLong("total").toString()),
                    List.of(ServerText.of(language, "With a program list"), c.getLong("listed").toString()))),
                    new Section(ServerText.of(language, "Programs"), List.of(ServerText.of(language, "Program"),
                            computersColumn, ServerText.of(language, "Versions")), programs),
                    new Section(ServerText.of(language, "Unwanted software found"),
                            List.of(ServerText.of(language, "Listed name"), ServerText.of(language, "Computer"),
                                    ServerText.of(language, "Program"), ServerText.of(language, "Version")),
                            unwanted));
        }
    }

    /** A device state in the language; an unknown state stays as it is. */
    static String state(String state, String language) {
        return state == null ? null : switch (state) {
            case "active" -> ServerText.of(language, "active");
            case "pending" -> ServerText.of(language, "pending");
            case "revoked" -> ServerText.of(language, "revoked");
            case "retired" -> ServerText.of(language, "retired");
            default -> state;
        };
    }

    static String text(Instant value) {
        return value == null ? null : value.toString();
    }
}
