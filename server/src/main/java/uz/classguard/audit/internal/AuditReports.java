package uz.classguard.audit.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.Storage;

/**
 * Reports from the audit log (map 15.3, 15.4), both with {@code audit.read} and for a period. User activity is the
 * activity of console users as the audit log holds it; nothing about students or browsing is recorded (D-166). Each
 * build counts as a reading of the log (once per user and hour, like the list).
 */
final class AuditReports {

    static final int MAX_ROWS = 5000;

    private AuditReports() {
    }

    private abstract static class Base implements ReportSource {
        final Storage storage;
        final AuditReading reading;

        Base(Storage storage, AuditReading reading) {
            this.storage = storage;
            this.reading = reading;
        }

        @Override
        public String permission() {
            return "audit.read";
        }

        @Override
        public boolean periodic() {
            return true;
        }

        void check(ConsolePrincipal reader, Instant from, Instant to) {
            if (reader == null || reader.organization() == null || !reader.permissions().contains("audit.read")) {
                throw new IllegalStateException("audit reports: not a user with audit.read");
            }
            if (from == null || to == null || !from.isBefore(to)) {
                throw new IllegalArgumentException("audit reports: a period is needed");
            }
        }
    }

    /** 15.3: activity of console users. */
    static final class UserActivity extends Base {
        UserActivity(Storage storage, AuditReading reading) {
            super(storage, reading);
        }

        @Override
        public String id() {
            return "user-activity";
        }

        @Override
        public String title() {
            return ServerText.key("User activity");
        }

        @Override
        public String description() {
            return ServerText.key("Sign-ins, changes and refused actions of each console user in the period, from the"
                    + " audit log.");
        }

        @Override
        public List<Section> build(ConsolePrincipal reader, Instant from, Instant to, String language) {
            check(reader, from, to);
            return storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
                reading.recordRead(s, reader);
                List<List<String>> users = new ArrayList<>();
                for (Row r : s.query("SELECT actor_id, (array_agg(actor_name ORDER BY stored_at DESC))[1] AS name,"
                        + " count(*) FILTER (WHERE action = 'signin.succeeded') AS signins,"
                        + " count(*) FILTER (WHERE result = 'success' AND action NOT LIKE 'signin.%'"
                        + " AND action NOT LIKE 'access.%' AND action NOT IN ('audit.read', 'audit.exported',"
                        + " 'report.exported')) AS changes,"
                        + " count(*) FILTER (WHERE result <> 'success') AS refused,"
                        + " max(stored_at) AS last FROM audit.organization_record"
                        + " WHERE stored_at >= ? AND stored_at < ? AND actor_kind = 'user' AND actor_id IS NOT NULL"
                        + " GROUP BY actor_id ORDER BY lower((array_agg(actor_name ORDER BY stored_at DESC))[1]),"
                        + " actor_id LIMIT " + MAX_ROWS, from, to)) {
                    users.add(Arrays.asList(r.getString("name"), r.getLong("signins").toString(),
                            r.getLong("changes").toString(), r.getLong("refused").toString(),
                            r.getInstant("last").toString()));
                }
                List<List<String>> actions = new ArrayList<>();
                for (Row r : s.query("SELECT action, count(*) AS n FROM audit.organization_record WHERE stored_at >= ?"
                        + " AND stored_at < ? AND actor_kind = 'user' GROUP BY action ORDER BY n DESC, action"
                        + " LIMIT 100", from, to)) {
                    actions.add(List.of(r.getString("action"), r.getLong("n").toString()));
                }
                return List.of(new Section(ServerText.of(language, "Console users"), List.of(
                        ServerText.of(language, "User"), ServerText.of(language, "Sign-ins"),
                        ServerText.of(language, "Changes"), ServerText.of(language, "Refused or failed"),
                        ServerText.of(language, "Last activity")), users),
                        new Section(ServerText.of(language, "Actions"), List.of(ServerText.of(language, "Action"),
                                ServerText.of(language, "Records")), actions));
            });
        }
    }

    /** 15.4: security events of the period. */
    static final class Security extends Base {
        Security(Storage storage, AuditReading reading) {
            super(storage, reading);
        }

        @Override
        public String id() {
            return "security";
        }

        @Override
        public String title() {
            return ServerText.key("Security");
        }

        @Override
        public String description() {
            return ServerText.key("Failed and unusual sign-ins, refused access, suspected copies, revoked devices and"
                    + " account resets.");
        }

        @Override
        public List<Section> build(ConsolePrincipal reader, Instant from, Instant to, String language) {
            check(reader, from, to);
            List<String> actions = AuditReading.SECURITY_ACTIONS;
            String in = String.join(", ", Collections.nCopies(actions.size(), "?"));
            return storage.inOrganization(reader.organization(), Access.READ_WRITE, s -> {
                reading.recordRead(s, reader);
                List<Object> parameters = new ArrayList<>(List.of(from, to));
                parameters.addAll(actions);
                java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
                actions.forEach(a -> counts.put(a, 0L));
                for (Row r : s.query("SELECT action, count(*) AS n FROM audit.organization_record WHERE stored_at >= ?"
                        + " AND stored_at < ? AND action IN (" + in + ") GROUP BY action", parameters.toArray())) {
                    counts.put(r.getString("action"), r.getLong("n"));
                }
                List<List<String>> summary = new ArrayList<>();
                counts.forEach((a, n) -> summary.add(List.of(a, n.toString())));
                List<List<String>> events = new ArrayList<>();
                for (Row r : s.query("SELECT stored_at, action, result, actor_kind, actor_name, target_kind,"
                        + " target_name, network_address FROM audit.organization_record WHERE stored_at >= ?"
                        + " AND stored_at < ? AND action IN (" + in + ") ORDER BY stored_at DESC, position DESC LIMIT "
                        + MAX_ROWS, parameters.toArray())) {
                    events.add(Arrays.asList(r.getInstant("stored_at").toString(), r.getString("action"),
                            r.getString("result"), r.getString("actor_name") == null ? r.getString("actor_kind")
                                    : r.getString("actor_name"),
                            r.getString("target_name") == null ? r.getString("target_kind")
                                    : r.getString("target_name"),
                            r.getString("network_address")));
                }
                return List.of(new Section(ServerText.of(language, "Summary"), List.of(
                        ServerText.of(language, "Event"), ServerText.of(language, "Records")), summary),
                        new Section(ServerText.of(language, "Events"), List.of(ServerText.of(language, "Time"),
                                ServerText.of(language, "Event"), ServerText.of(language, "Result"),
                                ServerText.of(language, "Who"), ServerText.of(language, "Target"),
                                ServerText.of(language, "Address")), events));
            });
        }
    }
}
