package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** D-158: agent routes only on the agent name, nothing else there; 404 like an unknown route. */
class AgentNameFilterTest {

    private static final String AGENT = "agent.classguard.test";

    private static int status(String agentName, String host, String method, String uri, Integer length)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setServerName(host);
        if (length != null) {
            request.setContent(new byte[length]);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        new AgentNameFilter(agentName).doFilter(request, response, chain);
        return chain.getRequest() == null ? response.getStatus() : 200;
    }

    @Test
    void agentRoutesAnswerOnlyOnTheAgentName() throws Exception {
        assertThat(status(AGENT, AGENT, "POST", "/agent/v1/enroll", 10)).isEqualTo(200);
        assertThat(status(AGENT, "AGENT.ClassGuard.test", "POST", "/agent/v1/enroll", 10)).isEqualTo(200);
        assertThat(status(AGENT, "localhost", "POST", "/agent/v1/enroll", 10)).isEqualTo(404);
        assertThat(status(null, "localhost", "POST", "/agent/v1/enroll", 10)).isEqualTo(404);
        assertThat(status(null, AGENT, "POST", "/agent/v1/enroll", 10)).isEqualTo(404);
    }

    @Test
    void nothingElseAnswersOnTheAgentName() throws Exception {
        for (String uri : new String[] {"/api/v1/me", "/api/v1/session", "/health", "/devices", "/", "/agentx"}) {
            assertThat(status(AGENT, AGENT, "GET", uri, null)).as(uri).isEqualTo(404);
            assertThat(status(AGENT, "localhost", "GET", uri, null)).as(uri).isEqualTo(200);
        }
    }

    /** One request as the container presents it: the raw URI and the decoded, normalized servlet path. */
    private static int statusDecoded(String host, String rawUri, String decodedPath) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", rawUri);
        request.setServletPath(decodedPath);
        request.setServerName(host);
        request.setContent(new byte[10]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        new AgentNameFilter(AGENT).doFilter(request, response, chain);
        return chain.getRequest() == null ? response.getStatus() : 200;
    }

    /** Audit 2026-12-26: encoded, parameterized or dotted paths never cross the boundary in either direction. */
    @Test
    void encodedAndNormalizedPathsCannotCrossTheBoundary() throws Exception {
        // Found live: on the console name these reached the agent controller although the raw URI is not /agent/.
        assertThat(statusDecoded("localhost", "/%61gent/v1/enroll", "/agent/v1/enroll")).isEqualTo(404);
        assertThat(statusDecoded("localhost", "/agent;x=1/v1/enroll", "/agent/v1/enroll")).isEqualTo(404);
        assertThat(statusDecoded("localhost", "//agent/v1/enroll", "/agent/v1/enroll")).isEqualTo(404);
        // On the agent name a raw /agent/ path that normalizes elsewhere never reaches a console route.
        assertThat(statusDecoded(AGENT, "/agent/../api/v1/me", "/api/v1/me")).isEqualTo(404);
        assertThat(statusDecoded(AGENT, "/%61pi/v1/me", "/api/v1/me")).isEqualTo(404);
        // The plain forms still work.
        assertThat(statusDecoded(AGENT, "/agent/v1/enroll", "/agent/v1/enroll")).isEqualTo(200);
        assertThat(statusDecoded("localhost", "/api/v1/me", "/api/v1/me")).isEqualTo(200);
    }

    private static int onPort(String host, String uri, int localPort) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setServerName(host);
        request.setLocalPort(localPort);
        request.setContent(new byte[10]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        new AgentNameFilter(AGENT, 8444).doFilter(request, response, chain);
        return chain.getRequest() == null ? response.getStatus() : 200;
    }

    /**
     * D-179: on the agent's own network port only agent routes on the agent name answer, also when a client sends the
     * console name as TLS name and Host (the connector falls back to the agent's TLS settings then).
     */
    @Test
    void onTheAgentNetworkPortOnlyAgentRoutesOnTheAgentNameAnswer() throws Exception {
        assertThat(onPort(AGENT, "/agent/v1/heartbeat", 8444)).isEqualTo(200);
        for (String host : new String[] {"localhost", "192.168.88.241", "console.example"}) {
            for (String uri : new String[] {"/api/v1/session", "/api/v1/me", "/health", "/", "/agent/v1/heartbeat"}) {
                assertThat(onPort(host, uri, 8444)).as(host + uri).isEqualTo(404);
            }
        }
        assertThat(onPort(AGENT, "/api/v1/me", 8444)).isEqualTo(404);
        // The loopback port keeps the rules of D-158.
        assertThat(onPort("localhost", "/api/v1/session", 8443)).isEqualTo(200);
        assertThat(onPort(AGENT, "/agent/v1/heartbeat", 8443)).isEqualTo(200);
    }

    @Test
    void largeAgentBodiesAreRefusedBeforeReading() throws Exception {
        assertThat(status(AGENT, AGENT, "POST", "/agent/v1/enroll", AgentNameFilter.MAX_AGENT_BODY)).isEqualTo(200);
        assertThat(status(AGENT, AGENT, "POST", "/agent/v1/enroll", AgentNameFilter.MAX_AGENT_BODY + 1))
                .isEqualTo(413);
    }

    /** NFR-SEC-006, D-270: 64 KiB for agent routes, 5 MB for the inventory, 2 MiB for a screen picture. */
    @Test
    void theInventoryAndScreenPicturesHaveTheirOwnLimits() throws Exception {
        assertThat(status(AGENT, AGENT, "PUT", "/agent/v1/inventory", 70_000)).isEqualTo(200);
        assertThat(status(AGENT, AGENT, "PUT", "/agent/v1/inventory", AgentNameFilter.MAX_INVENTORY_BODY + 1))
                .isEqualTo(413);
        assertThat(status(AGENT, AGENT, "PUT", "/agent/v1/screen-sessions/abc/frame", 1_000_000)).isEqualTo(200);
        assertThat(status(AGENT, AGENT, "PUT", "/agent/v1/screen-sessions/abc/frame",
                AgentNameFilter.MAX_FRAME_BODY + 1)).isEqualTo(413);
        assertThat(status(AGENT, AGENT, "POST", "/agent/v1/heartbeat", 70_000)).isEqualTo(413);
        assertThat(status(AGENT, AGENT, "POST", "/agent/v1/inventory", 70_000)).isEqualTo(413);
        assertThat(status(AGENT, AGENT, "PUT", "/agent/v1/screen-sessions/a/b/frame", 70_000)).isEqualTo(413);
    }
}
