package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.TokenAuthentication;

/** API tokens in the session filter (map 19.1, D-227): read only, never with a cookie, never on own-account routes. */
class TokenFilterTest {

    private static final String GOOD = "cg_" + "a".repeat(43);
    private static final ConsolePrincipal TOKEN = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()),
            UUID.randomUUID(), "API token BI", UUID.randomUUID(), Set.of("device.read"), Instant.now().plusSeconds(60),
            null, AccessScope.ORGANIZATION, false);

    private static final ConsoleAuthentication NO_SESSIONS = new ConsoleAuthentication() {
        @Override
        public Optional<ConsolePrincipal> authenticateUser(String value) {
            return Optional.empty();
        }

        @Override
        public void endUser(String value, String reason) {
        }

        @Override
        public Optional<ConsolePrincipal> authenticateOperator(String value) {
            return Optional.empty();
        }

        @Override
        public void endOperator(String value, String reason) {
        }
    };

    private record Outcome(int status, String body, Object principal) {
    }

    private static Outcome run(String method, String path, String authorization, Cookie cookie) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRequestURI(path);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        if (cookie != null) {
            request.setCookies(cookie);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<Object> seen = new AtomicReference<>();
        TokenAuthentication tokens = value -> GOOD.equals(value) ? Optional.of(TOKEN) : Optional.empty();
        new SessionCookieFilter(NO_SESSIONS, tokens).doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                seen.set(auth == null ? null : auth.getPrincipal());
            }
        });
        return new Outcome(response.getStatus(), response.getContentAsString(), seen.get());
    }

    @Test
    void aGoodTokenSignsInAGetRequest() throws Exception {
        Outcome o = run("GET", "/api/v1/devices", "Bearer " + GOOD, null);
        assertThat(o.principal()).isEqualTo(TOKEN);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void anUnknownTokenIs401() throws Exception {
        Outcome o = run("GET", "/api/v1/devices", "Bearer cg_" + "b".repeat(43), null);
        assertThat(o.status()).isEqualTo(401);
        assertThat(o.body()).contains("token_refused");
        assertThat(o.principal()).isNull();
    }

    @Test
    void aTokenOnlyReadsAndNeverReachesTheOwnAccountOrTheTokens() throws Exception {
        for (String[] r : new String[][] {{"POST", "/api/v1/devices"}, {"DELETE", "/api/v1/devices/x"},
            {"GET", "/api/v1/me"}, {"GET", "/api/v1/me/notices"}, {"GET", "/api/v1/api-tokens"}}) {
            Outcome o = run(r[0], r[1], "Bearer " + GOOD, null);
            assertThat(o.status()).as(r[0] + " " + r[1]).isEqualTo(403);
            assertThat(o.body()).contains("token_not_allowed");
        }
    }

    @Test
    void aTokenWithASessionCookieIs401() throws Exception {
        Outcome o = run("GET", "/api/v1/devices", "Bearer " + GOOD,
                new Cookie(ConsoleAuthentication.USER_COOKIE, "x"));
        assertThat(o.status()).isEqualTo(401);
        assertThat(o.principal()).isNull();
    }
}
