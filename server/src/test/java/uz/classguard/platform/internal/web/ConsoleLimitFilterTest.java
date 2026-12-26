package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ConsoleRequestLimit;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.SlidingWindowLimit;

/** D-159, plan §6 (Q5): 300 requests per actor and sliding minute on every signed-in /api route; 429 with waiting time. */
class ConsoleLimitFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
    private final SlidingWindowLimit window = new SlidingWindowLimit(ConsoleRequestLimit.PER_MINUTE,
            Duration.ofMinutes(1), 100, Clock.fixed(NOW, ZoneOffset.UTC));
    private final ConsoleLimitFilter filter = new ConsoleLimitFilter(user -> window.tryAcquire(user.toString()));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static ConsolePrincipal principal() {
        return new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Admin",
                UUID.randomUUID(), Set.of("device.read"), NOW.plusSeconds(600), NOW);
    }

    private static void signIn(ConsolePrincipal p) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(p, null, List.of()));
    }

    private MockHttpServletResponse request(String uri) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest("GET", uri), response, chain);
        if (chain.getRequest() != null) {
            response.setStatus(200);
        }
        return response;
    }

    @Test
    void the301stRequestOfOneActorInAMinuteGets429WithTheWaitingTime() throws Exception {
        signIn(principal());
        for (int i = 0; i < ConsoleRequestLimit.PER_MINUTE; i++) {
            assertThat(request(i % 2 == 0 ? "/api/v1/devices" : "/api/v1/enrollment-tokens").getStatus())
                    .isEqualTo(200);
        }
        MockHttpServletResponse refused = request("/api/v1/me");
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("60");
        assertThat(refused.getContentAsString()).contains("\"limit_reached\"");
    }

    @Test
    void eachActorHasItsOwnCount() throws Exception {
        signIn(principal());
        for (int i = 0; i <= ConsoleRequestLimit.PER_MINUTE; i++) {
            request("/api/v1/devices");
        }
        signIn(principal());
        assertThat(request("/api/v1/devices").getStatus()).isEqualTo(200);
    }

    @Test
    void requestsWithoutASessionAndOutsideTheApiAreNotCounted() throws Exception {
        for (int i = 0; i <= ConsoleRequestLimit.PER_MINUTE; i++) {
            assertThat(request("/api/v1/session/user").getStatus()).isEqualTo(200);
        }
        signIn(principal());
        for (int i = 0; i <= ConsoleRequestLimit.PER_MINUTE; i++) {
            assertThat(request("/devices").getStatus()).isEqualTo(200);
        }
        assertThat(window.tryAcquire("unknown")).isEmpty();
    }
}
