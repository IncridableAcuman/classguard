package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.support.DeviceKeyMaterial;

/** D-289: a signed agent request stands for the device key of the TLS handshake, once, in time, for its audience. */
class SignedAgentRequestFilterTest {

    private static final String AUDIENCE = "guardix.onrender.com";
    private static final long NOW = 1_800_000_000L;

    @TempDir
    static Path directory;

    private static DeviceKeyMaterial.Key device;
    private static DeviceKeyMaterial.Key other;
    private static DeviceKeyMaterial.Key p384;

    @BeforeAll
    static void keys() {
        DeviceKeyMaterial material = new DeviceKeyMaterial(directory);
        device = material.p256();
        other = material.p256();
        p384 = material.p384();
    }

    private final SignedAgentRequestFilter filter = new SignedAgentRequestFilter(Set.of(AUDIENCE),
            Clock.fixed(Instant.ofEpochSecond(NOW), ZoneOffset.UTC));

    private static MockHttpServletRequest request(String method, String uri, String query, byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setQueryString(query);
        request.setContent(body);
        return request;
    }

    private static String signature(DeviceKeyMaterial.Key key, String audience, String method, String uri,
            long time, String nonce, byte[] body) throws Exception {
        String text = String.join("\n", SignedAgentRequestFilter.CONTEXT, audience, method, uri, Long.toString(time),
                nonce, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body)));
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(key.privateKey());
        signer.update(text.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signer.sign());
    }

    private static void sign(MockHttpServletRequest request, DeviceKeyMaterial.Key certificateOf,
            DeviceKeyMaterial.Key signedBy, String audience, long time, String nonce, byte[] signedBody)
            throws Exception {
        String uri = request.getRequestURI() + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
        request.addHeader(SignedAgentRequestFilter.CERTIFICATE,
                Base64.getEncoder().encodeToString(certificateOf.certificate().getEncoded()));
        request.addHeader(SignedAgentRequestFilter.AUDIENCE, audience);
        request.addHeader(SignedAgentRequestFilter.TIME, Long.toString(time));
        request.addHeader(SignedAgentRequestFilter.NONCE, nonce);
        request.addHeader(SignedAgentRequestFilter.SIGNATURE,
                signature(signedBy, audience, request.getMethod(), uri, time, nonce, signedBody));
    }

    private record Outcome(int status, String body, MockHttpServletRequest passed) {
    }

    private Outcome run(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Outcome(response.getStatus(), response.getContentAsString(),
                chain.getRequest() == null ? null : request);
    }

    @Test
    void aGoodSignatureGivesTheDeviceKeyAndTheBody() throws Exception {
        byte[] body = "{\"agentVersion\":\"1.0.0\"}".getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, body);
        sign(request, device, device, AUDIENCE, NOW, "nonce-aaaaaaaaaaaaaaaa", body);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertThat(chain.getRequest()).isNotNull();
        Object attribute = request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE);
        assertThat(DeviceKeys.fromConnection(attribute)).contains(device.certificate().getPublicKey());
        assertThat(chain.getRequest().getInputStream().readAllBytes()).isEqualTo(body);
    }

    @Test
    void theQueryIsSignedToo() throws Exception {
        MockHttpServletRequest good = request("GET", "/agent/v1/updates", "os=linux", new byte[0]);
        sign(good, device, device, AUDIENCE, NOW, "nonce-qqqqqqqqqqqqqqqq", new byte[0]);
        assertThat(run(good).passed()).isNotNull();
        MockHttpServletRequest changed = request("GET", "/agent/v1/updates", "os=linux", new byte[0]);
        sign(changed, device, device, AUDIENCE, NOW, "nonce-rrrrrrrrrrrrrrrr", new byte[0]);
        changed.setQueryString("os=windows");
        assertThat(run(changed).status()).isEqualTo(401);
    }

    @Test
    void aChangedBodyIsRefused() throws Exception {
        MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, "{\"a\":2}".getBytes());
        sign(request, device, device, AUDIENCE, NOW, "nonce-bbbbbbbbbbbbbbbb", "{\"a\":1}".getBytes());
        Outcome outcome = run(request);
        assertThat(outcome.status()).isEqualTo(401);
        assertThat(outcome.body()).contains("signature_refused");
        assertThat(request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE)).isNull();
    }

    @Test
    void anotherKeysSignatureIsRefused() throws Exception {
        MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        sign(request, device, other, AUDIENCE, NOW, "nonce-cccccccccccccccc", new byte[0]);
        assertThat(run(request).status()).isEqualTo(401);
    }

    @Test
    void aKeyOtherThanP256IsRefused() throws Exception {
        MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        request.addHeader(SignedAgentRequestFilter.CERTIFICATE,
                Base64.getEncoder().encodeToString(p384.certificate().getEncoded()));
        request.addHeader(SignedAgentRequestFilter.AUDIENCE, AUDIENCE);
        request.addHeader(SignedAgentRequestFilter.TIME, Long.toString(NOW));
        request.addHeader(SignedAgentRequestFilter.NONCE, "nonce-dddddddddddddddd");
        request.addHeader(SignedAgentRequestFilter.SIGNATURE, "AAAA");
        assertThat(run(request).status()).isEqualTo(401);
    }

    @Test
    void anotherAudienceIsRefused() throws Exception {
        MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        sign(request, device, device, "evil.example.com", NOW, "nonce-eeeeeeeeeeeeeeee", new byte[0]);
        assertThat(run(request).status()).isEqualTo(401);
    }

    @Test
    void anOldOrFutureTimeIsRefusedWithItsOwnCode() throws Exception {
        for (long time : new long[] {NOW - 301, NOW + 301}) {
            MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
            sign(request, device, device, AUDIENCE, time, "nonce-ffffffffffff" + (time - NOW + 1000), new byte[0]);
            Outcome outcome = run(request);
            assertThat(outcome.status()).isEqualTo(401);
            assertThat(outcome.body()).contains("signature_time");
        }
        MockHttpServletRequest inWindow = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        sign(inWindow, device, device, AUDIENCE, NOW - 299, "nonce-gggggggggggggggg", new byte[0]);
        assertThat(run(inWindow).passed()).isNotNull();
    }

    @Test
    void aRepeatedRequestIsRefused() throws Exception {
        MockHttpServletRequest first = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        sign(first, device, device, AUDIENCE, NOW, "nonce-hhhhhhhhhhhhhhhh", new byte[0]);
        assertThat(run(first).passed()).isNotNull();
        MockHttpServletRequest again = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        sign(again, device, device, AUDIENCE, NOW, "nonce-hhhhhhhhhhhhhhhh", new byte[0]);
        Outcome outcome = run(again);
        assertThat(outcome.status()).isEqualTo(401);
        assertThat(outcome.body()).contains("signature_repeated");
    }

    @Test
    void oldNoncesAreForgotten() throws Exception {
        MockHttpServletRequest first = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        sign(first, device, device, AUDIENCE, NOW, "nonce-iiiiiiiiiiiiiiii", new byte[0]);
        run(first);
        assertThat(filter.remembered()).isEqualTo(1);
        filter.forget(NOW + 2 * SignedAgentRequestFilter.WINDOW + 1);
        assertThat(filter.remembered()).isZero();
    }

    @Test
    void missingPartsAreRefused() throws Exception {
        MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        request.addHeader(SignedAgentRequestFilter.CERTIFICATE,
                Base64.getEncoder().encodeToString(device.certificate().getEncoded()));
        assertThat(run(request).status()).isEqualTo(401);
    }

    @Test
    void aTooLargeBodyIsRefused() throws Exception {
        byte[] body = new byte[AgentNameFilter.MAX_AGENT_BODY + 1];
        MockHttpServletRequest request = request("POST", "/agent/v1/heartbeat", null, body);
        sign(request, device, device, AUDIENCE, NOW, "nonce-jjjjjjjjjjjjjjjj", body);
        assertThat(run(request).status()).isEqualTo(413);
    }

    @Test
    void notUsedOffAgentRoutesWithATlsKeyOrWithoutAudiences() throws Exception {
        MockHttpServletRequest console = request("GET", "/api/v1/me", null, new byte[0]);
        console.addHeader(SignedAgentRequestFilter.CERTIFICATE, "garbage");
        assertThat(run(console).passed()).isNotNull();

        MockHttpServletRequest tls = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        X509Certificate[] chain = {other.certificate()};
        tls.setAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE, chain);
        tls.addHeader(SignedAgentRequestFilter.CERTIFICATE, "garbage");
        assertThat(run(tls).passed()).isNotNull();
        assertThat(tls.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE)).isSameAs(chain);

        MockHttpServletRequest unsigned = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        assertThat(run(unsigned).passed()).isNotNull();
        assertThat(unsigned.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE)).isNull();

        SignedAgentRequestFilter off = new SignedAgentRequestFilter(Set.of());
        MockHttpServletRequest signed = request("POST", "/agent/v1/heartbeat", null, new byte[0]);
        sign(signed, device, device, AUDIENCE, Instant.now().getEpochSecond(), "nonce-kkkkkkkkkkkkkkkk", new byte[0]);
        MockFilterChain chain2 = new MockFilterChain();
        off.doFilter(signed, new MockHttpServletResponse(), chain2);
        assertThat(chain2.getRequest()).isNotNull();
        assertThat(signed.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE)).isNull();
    }
}
