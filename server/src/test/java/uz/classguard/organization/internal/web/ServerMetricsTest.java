package uz.classguard.organization.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import uz.classguard.organization.internal.Operations;
import uz.classguard.platform.api.MonitoringToken;
import uz.classguard.platform.api.RequestLimits;

/** Map 19.8 (D-230): the Prometheus route answers only with the token and shows platform totals, never names. */
class ServerMetricsTest {

    private static final MonitoringToken TOKEN = new MonitoringToken() {
        @Override
        public boolean configured() {
            return true;
        }

        @Override
        public boolean matches(String presented) {
            return "right-token".equals(presented);
        }
    };

    private static Operations.View view() {
        Instant t = Instant.parse("2026-12-27T08:00:00Z");
        return new Operations.View(t, "ok", "ok", 52,
                List.of(new Operations.Job("integration_dispatch", "ok", t, t, t, "done", null, null),
                        new Operations.Job("retention", "failed", t, t, null, "failed", null, null)),
                Map.of("configured", true, "warnings", List.of("wal_stale")), "behind", Optional.empty(),
                List.of(new Operations.OrganizationTotal(UUID.randomUUID(), "Secret School No 7", "active", 40, 5),
                        new Operations.OrganizationTotal(UUID.randomUUID(), "Other \"School\"", "active", 2, 1),
                        new Operations.OrganizationTotal(UUID.randomUUID(), "Gone", "suspended", 3, 0)),
                true, List.of("job_failed:retention", "log_archive_behind"));
    }

    @Test
    void textHasPlatformTotalsOnly() {
        String text = PrometheusText.render(view(), List.of(
                new RequestLimits.Status(RequestLimits.Limit.CONSOLE, 1, 7)));
        assertThat(text).contains(
                "# TYPE classguard_up gauge\nclassguard_up 1\n",
                "classguard_database_up 1\n",
                "classguard_structure_version 52\n",
                "classguard_maintenance 0\n",
                "classguard_job_state{job=\"retention\",state=\"failed\"} 1\n",
                "classguard_job_state{job=\"retention\",state=\"ok\"} 0\n",
                "classguard_job_last_finished_timestamp_seconds{job=\"integration_dispatch\"} 1798358400\n",
                "classguard_backup_configured 1\n",
                "classguard_backup_warnings 1\n",
                "classguard_log_archive_state{state=\"behind\"} 1\n",
                "classguard_organizations{state=\"active\"} 2\n",
                "classguard_organizations{state=\"suspended\"} 1\n",
                "classguard_devices{state=\"active\"} 42\n",
                "classguard_users{state=\"active\"} 6\n",
                "classguard_request_limit_refused_last_day{limit=\"console\"} 7\n",
                "classguard_warnings 2\n");
        assertThat(text).doesNotContain("School", "Gone", "retention\"} ");
        for (String line : text.split("\n")) {
            assertThat(line).matches("# (HELP|TYPE) classguard_[a-z_]+ .+|classguard_[a-z_]+(\\{[^}]*\\})? \\d+");
        }
    }

    @Test
    void routeNeedsTheToken() {
        ServerMetricsController none = new ServerMetricsController(null, RequestLimits.NONE, MonitoringToken.NONE);
        assertThat(none.metrics(new MockHttpServletRequest()).getStatusCode().value()).isEqualTo(404);

        ServerMetricsController controller = new ServerMetricsController(null, RequestLimits.NONE, TOKEN);
        assertThat(controller.metrics(new MockHttpServletRequest()).getStatusCode().value()).isEqualTo(401);
        MockHttpServletRequest wrong = new MockHttpServletRequest();
        wrong.addHeader("Authorization", "Bearer wrong-token");
        var answer = controller.metrics(wrong);
        assertThat(answer.getStatusCode().value()).isEqualTo(401);
        assertThat(answer.getHeaders().getFirst("WWW-Authenticate")).startsWith("Bearer");
        MockHttpServletRequest basic = new MockHttpServletRequest();
        basic.addHeader("Authorization", "Basic right-token");
        assertThat(controller.metrics(basic).getStatusCode().value()).isEqualTo(401);
    }
}
