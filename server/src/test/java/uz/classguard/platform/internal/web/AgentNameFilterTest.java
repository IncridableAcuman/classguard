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

    @Test
    void largeAgentBodiesAreRefusedBeforeReading() throws Exception {
        assertThat(status(AGENT, AGENT, "POST", "/agent/v1/enroll", AgentNameFilter.MAX_AGENT_BODY)).isEqualTo(200);
        assertThat(status(AGENT, AGENT, "POST", "/agent/v1/enroll", AgentNameFilter.MAX_AGENT_BODY + 1))
                .isEqualTo(413);
    }
}
