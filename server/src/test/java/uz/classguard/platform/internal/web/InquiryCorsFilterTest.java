package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** The landing page's contact form from its own address: only /api/v1/inquiries, only the named addresses. */
class InquiryCorsFilterTest {

    private static final String LANDING = "https://classguard.uz";
    private final InquiryCorsFilter cors = new InquiryCorsFilter(Set.of(LANDING));
    private final ConsoleRequestFilter console = new ConsoleRequestFilter(Set.of(LANDING));

    private static MockHttpServletRequest request(String method, String path, String origin) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setLocalPort(8443);
        if (origin != null) {
            request.addHeader("Origin", origin);
        }
        return request;
    }

    @Test
    void thePreflightOfTheLandingPageIsAnswered() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        cors.doFilter(request("OPTIONS", "/api/v1/inquiries", LANDING), response, chain);
        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(response.getHeader("Access-Control-Allow-Origin")).isEqualTo(LANDING);
        assertThat(response.getHeader("Access-Control-Allow-Methods")).isEqualTo("POST");
        assertThat(response.getHeader("Access-Control-Allow-Credentials")).isNull();
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void anotherAddressIsRefused() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        cors.doFilter(request("OPTIONS", "/api/v1/inquiries", "https://evil.example"), response,
                new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(403);

        MockHttpServletResponse post = new MockHttpServletResponse();
        MockHttpServletRequest forged = request("POST", "/api/v1/inquiries", "https://evil.example");
        forged.setContentType("application/json");
        forged.setContent("{}".getBytes());
        console.doFilter(forged, post, new MockFilterChain());
        assertThat(post.getStatus()).isEqualTo(403);
    }

    @Test
    void theLandingAddressReachesOnlyTheInquiryRoute() throws Exception {
        MockHttpServletRequest inquiry = request("POST", "/api/v1/inquiries", LANDING);
        inquiry.setContentType("application/json");
        inquiry.setContent("{}".getBytes());
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        cors.doFilter(inquiry, response, (req, res) -> console.doFilter(req, res, chain));
        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getHeader("Access-Control-Allow-Origin")).isEqualTo(LANDING);

        MockHttpServletRequest other = request("POST", "/api/v1/session", LANDING);
        other.setContentType("application/json");
        other.setContent("{}".getBytes());
        MockHttpServletResponse refused = new MockHttpServletResponse();
        console.doFilter(other, refused, new MockFilterChain());
        assertThat(refused.getStatus()).isEqualTo(403);
        assertThat(refused.getHeader("Access-Control-Allow-Origin")).isNull();
    }

    @Test
    void theSettingIsChecked() {
        assertThat(InquiryOrigins.parse(null)).isEmpty();
        assertThat(InquiryOrigins.parse(" https://classguard.uz , http://localhost:8080"))
                .containsExactly("https://classguard.uz", "http://localhost:8080");
        assertThatThrownBy(() -> InquiryOrigins.parse("https://classguard.uz/"))
                .hasMessage(InquiryOrigins.KEY + ": entry 1 is not an address like https://example.uz");
        assertThatThrownBy(() -> InquiryOrigins.parse("https://a.uz,*")).hasMessageContaining("entry 2");
        assertThatThrownBy(() -> InquiryOrigins.parse("http://classguard.uz")).isInstanceOf(IllegalStateException.class);
    }
}
