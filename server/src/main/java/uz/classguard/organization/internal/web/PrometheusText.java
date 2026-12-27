package uz.classguard.organization.internal.web;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import uz.classguard.organization.internal.Operations;
import uz.classguard.platform.api.RequestLimits;

/**
 * The operations view as Prometheus text (exposition format 0.0.4) for {@code GET /metrics} (map 19.8, D-230). Only
 * platform totals: no organization, user or device name or id is ever a label, so the monitoring system learns nothing
 * about customers beyond counts.
 */
final class PrometheusText {

    static final String CONTENT_TYPE = "text/plain; version=0.0.4; charset=utf-8";
    private static final List<String> JOB_STATES = List.of("ok", "running", "late", "failed", "paused");
    private static final List<String> ARCHIVE_STATES = List.of("ok", "behind", "failed", "off");

    private PrometheusText() {
    }

    static String render(Operations.View v, List<RequestLimits.Status> limits) {
        StringBuilder out = new StringBuilder(4096);
        gauge(out, "classguard_up", "1 when the server answers.");
        out.append("classguard_up 1\n");
        gauge(out, "classguard_database_up", "1 when the database answers.");
        out.append("classguard_database_up ").append("ok".equals(v.database()) ? 1 : 0).append('\n');
        gauge(out, "classguard_structure_version", "Version of the database structure.");
        out.append("classguard_structure_version ").append(v.structureVersion()).append('\n');
        gauge(out, "classguard_maintenance", "1 while maintenance mode is on.");
        out.append("classguard_maintenance ").append(v.maintenance().isPresent() ? 1 : 0).append('\n');

        gauge(out, "classguard_job_state", "1 for the current state of each background job.");
        for (Operations.Job j : v.jobs()) {
            for (String state : JOB_STATES) {
                out.append("classguard_job_state{job=\"").append(label(j.name())).append("\",state=\"").append(state)
                        .append("\"} ").append(state.equals(j.state()) ? 1 : 0).append('\n');
            }
        }
        gauge(out, "classguard_job_last_finished_timestamp_seconds", "When each job last finished (Unix time).");
        for (Operations.Job j : v.jobs()) {
            if (j.lastFinishedAt() != null) {
                out.append("classguard_job_last_finished_timestamp_seconds{job=\"").append(label(j.name()))
                        .append("\"} ").append(j.lastFinishedAt().getEpochSecond()).append('\n');
            }
        }

        gauge(out, "classguard_backup_configured", "1 when backups are set up.");
        out.append("classguard_backup_configured ")
                .append(Boolean.TRUE.equals(v.backup().get("configured")) ? 1 : 0).append('\n');
        gauge(out, "classguard_backup_warnings", "Number of warnings of the backup state.");
        out.append("classguard_backup_warnings ")
                .append(v.backup().get("warnings") instanceof List<?> w ? w.size() : 0).append('\n');
        gauge(out, "classguard_log_archive_state", "1 for the current state of the write-ahead log archive.");
        for (String state : ARCHIVE_STATES) {
            out.append("classguard_log_archive_state{state=\"").append(state).append("\"} ")
                    .append(state.equals(v.logArchive()) ? 1 : 0).append('\n');
        }

        Map<String, long[]> byState = new TreeMap<>();
        for (Operations.OrganizationTotal o : v.organizations()) {
            long[] sums = byState.computeIfAbsent(label(o.state()), k -> new long[3]);
            sums[0]++;
            sums[1] += o.devices();
            sums[2] += o.users();
        }
        gauge(out, "classguard_organizations", "Organizations by state.");
        byState.forEach((state, s) -> out.append("classguard_organizations{state=\"").append(state).append("\"} ")
                .append(s[0]).append('\n'));
        gauge(out, "classguard_devices", "Devices (not retired) by organization state.");
        byState.forEach((state, s) -> out.append("classguard_devices{state=\"").append(state).append("\"} ")
                .append(s[1]).append('\n'));
        gauge(out, "classguard_users", "Active users by organization state.");
        byState.forEach((state, s) -> out.append("classguard_users{state=\"").append(state).append("\"} ")
                .append(s[2]).append('\n'));
        gauge(out, "classguard_organizations_complete", "0 when not every organization could be counted.");
        out.append("classguard_organizations_complete ").append(v.organizationsComplete() ? 1 : 0).append('\n');

        gauge(out, "classguard_request_limit_refused_last_day",
                "Requests each limit refused in the last 24 hours, counted since this server started.");
        for (RequestLimits.Status l : limits) {
            out.append("classguard_request_limit_refused_last_day{limit=\"").append(label(l.limit().key()))
                    .append("\"} ").append(l.refusedLastDay()).append('\n');
        }
        gauge(out, "classguard_warnings", "Warnings of the operations view.");
        out.append("classguard_warnings ").append(v.warnings().size()).append('\n');
        return out.toString();
    }

    private static void gauge(StringBuilder out, String name, String help) {
        out.append("# HELP ").append(name).append(' ').append(help).append('\n');
        out.append("# TYPE ").append(name).append(" gauge\n");
    }

    /** Label values come from fixed names; anything else is reduced to safe characters. */
    static String label(String value) {
        return value == null ? "" : value.replaceAll("[^A-Za-z0-9_.:-]", "_");
    }
}
