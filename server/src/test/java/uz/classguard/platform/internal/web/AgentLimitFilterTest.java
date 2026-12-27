package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestLimits.Limit;
import uz.classguard.support.DeviceKeyMaterial;

/** NFR-SEC-005, map 18.7, D-233: 100 agent requests per device key in a sliding 10 minutes, then 429. */
class AgentLimitFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-27T10:00:00Z");

    @TempDir
    Path keys;

    private final InMemoryRequestLimits counts = new InMemoryRequestLimits(Clock.fixed(NOW, ZoneOffset.UTC));
    private final AgentLimitFilter filter = new AgentLimitFilter(
            new InMemoryAgentRequestLimit(counts, Clock.fixed(NOW, ZoneOffset.UTC)));

    private MockHttpServletResponse request(String method, String uri, X509Certificate certificate) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        if (certificate != null) {
            request.setAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE, new X509Certificate[] {certificate});
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        if (chain.getRequest() != null) {
            response.setStatus(200);
        }
        return response;
    }

    @Test
    void the101stRequestOfOneDeviceKeyGets429WithTheWaitingTimeAndIsCounted() throws Exception {
        X509Certificate device = new DeviceKeyMaterial(keys).p256().certificate();
        for (int i = 0; i < Limit.AGENT.max(); i++) {
            assertThat(request("POST", i % 2 == 0 ? "/agent/v1/heartbeat" : "/agent/v1/tasks", device).getStatus())
                    .isEqualTo(200);
        }
        MockHttpServletResponse refused = request("GET", "/agent/v1/rules", device);
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("600");
        assertThat(refused.getContentAsString()).contains("\"limit_reached\"");
        assertThat(counts.status().stream().filter(s -> s.limit() == Limit.AGENT).findFirst().orElseThrow())
                .satisfies(s -> {
                    assertThat(s.refusedThisHour()).isEqualTo(1);
                    assertThat(s.refusedLastDay()).isEqualTo(1);
                });
    }

    @Test
    void anotherDeviceKeyIsNotAffected() throws Exception {
        DeviceKeyMaterial material = new DeviceKeyMaterial(keys);
        X509Certificate first = material.p256().certificate();
        X509Certificate second = material.p256().certificate();
        for (int i = 0; i <= Limit.AGENT.max(); i++) {
            request("POST", "/agent/v1/heartbeat", first);
        }
        assertThat(request("POST", "/agent/v1/heartbeat", first).getStatus()).isEqualTo(429);
        assertThat(request("POST", "/agent/v1/heartbeat", second).getStatus()).isEqualTo(200);
    }

    @Test
    void enrollmentRequestsWithoutAKeyAndConsoleRoutesAreNotCountedHere() throws Exception {
        X509Certificate device = new DeviceKeyMaterial(keys).p256().certificate();
        for (int i = 0; i < Limit.AGENT.max() + 5; i++) {
            assertThat(request("POST", "/agent/v1/enroll", device).getStatus()).isEqualTo(200);
            assertThat(request("POST", "/agent/v1/heartbeat", null).getStatus()).isEqualTo(200);
            assertThat(request("GET", "/api/v1/devices", device).getStatus()).isEqualTo(200);
        }
        assertThat(request("POST", "/agent/v1/heartbeat", device).getStatus()).isEqualTo(200);
    }
}
