package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.ServiceState;

/** Map 18.10 (D-223, read-only console in maintenance) and 18.11 (D-224, features turned off per organization). */
class ServiceStateFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
    private static final OrganizationId SCHOOL = new OrganizationId(UUID.randomUUID());
    private static final OrganizationId OTHER = new OrganizationId(UUID.randomUUID());

    private boolean maintenance;

    private final ServiceState state = new ServiceState() {
        @Override
        public Optional<Maintenance> maintenance() {
            return maintenance ? Optional.of(new Maintenance("Update", NOW)) : Optional.empty();
        }

        @Override
        public Set<String> disabledFeatures(OrganizationId organization) {
            return organization.equals(SCHOOL) ? Set.of("reports", "remote_actions") : Set.of();
        }

        @Override
        public void refresh() {
        }
    };

    private final ServiceStateFilter filter;

    ServiceStateFilterTest() {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("state", state);
        filter = new ServiceStateFilter(beans.getBeanProvider(ServiceState.class));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void signIn(OrganizationId organization) {
        ConsolePrincipal p = new ConsolePrincipal(organization, UUID.randomUUID(), "User", UUID.randomUUID(),
                Set.of("device.read"), NOW.plusSeconds(600), NOW);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(p, null, List.of()));
    }

    private MockHttpServletResponse request(String method, String uri) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        filter.doFilter(request, response, chain);
        if (chain.getRequest() != null) {
            response.setStatus(299); // reached the route
        }
        return response;
    }

    @Test
    void aTurnedOffFeatureAnswers403ToItsOrganizationOnly() throws Exception {
        signIn(SCHOOL);
        MockHttpServletResponse refused = request("GET", "/api/v1/reports/devices");
        assertThat(refused.getStatus()).isEqualTo(403);
        assertThat(refused.getContentAsString()).contains("\"code\":\"feature_disabled\"");
        assertThat(request("POST", "/api/v1/devices/abc/tasks").getStatus()).isEqualTo(403);
        assertThat(request("POST", "/api/v1/device-tasks/abc/cancel").getStatus()).isEqualTo(403);
        assertThat(request("GET", "/api/v1/report-schedules").getStatus()).isEqualTo(403);
        assertThat(request("GET", "/api/v1/devices/abc").getStatus()).isEqualTo(299);
        assertThat(request("GET", "/api/v1/rooms/abc/live").getStatus()).isEqualTo(299);
        signIn(OTHER);
        assertThat(request("GET", "/api/v1/reports/devices").getStatus()).isEqualTo(299);
    }

    @Test
    void inMaintenanceOrganizationUsersMayReadAndSignOutButNotChange() throws Exception {
        maintenance = true;
        signIn(OTHER);
        assertThat(request("GET", "/api/v1/devices").getStatus()).isEqualTo(299);
        MockHttpServletResponse refused = request("PATCH", "/api/v1/devices/abc");
        assertThat(refused.getStatus()).isEqualTo(503);
        assertThat(refused.getContentAsString()).contains("\"code\":\"maintenance\"");
        assertThat(refused.getHeader("Retry-After")).isEqualTo("300");
        assertThat(request("POST", "/api/v1/groups").getStatus()).isEqualTo(503);
        assertThat(request("DELETE", "/api/v1/session").getStatus()).isEqualTo(299);
    }

    @Test
    void operatorsAgentsAndRequestsWithoutASessionAreNotAffected() throws Exception {
        maintenance = true;
        assertThat(request("POST", "/api/v1/session").getStatus()).isEqualTo(299);
        assertThat(request("POST", "/agent/v1/heartbeat").getStatus()).isEqualTo(299);
        signIn(null);
        assertThat(request("PUT", "/api/v1/operations/maintenance").getStatus()).isEqualTo(299);
        assertThat(request("POST", "/api/v1/organizations").getStatus()).isEqualTo(299);
    }

    @Test
    void everyFeatureHasRoutes() {
        assertThat(ServiceStateFilter.ROUTES.keySet()).containsExactlyInAnyOrderElementsOf(ServiceState.FEATURES);
        assertThat(ServiceStateFilter.feature("/api/v1/email-settings/test")).contains("email_alerts");
        assertThat(ServiceStateFilter.feature("/api/v1/unwanted-software")).contains("unwanted_software");
        assertThat(ServiceStateFilter.feature("/api/v1/rooms/r-1/tasks")).contains("remote_actions");
        assertThat(ServiceStateFilter.feature("/api/v1/rooms/r-1")).isEmpty();
    }
}
