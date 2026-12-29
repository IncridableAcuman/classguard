package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.classguard.platform.api.DeviceKeys;

/**
 * D-289: signed agent requests through a proxy that ends TLS (a hosting platform such as Render). There the device
 * certificate of the TLS handshake (D-156) never reaches the server, so the agent proves its device key per request
 * instead: it sends its self-signed device certificate and an ECDSA P-256 signature (SHA-256) over
 *
 * <pre>
 * classguard-agent-request-v1 LF audience LF METHOD LF raw-uri-with-query LF unix-seconds LF nonce LF hex(sha256(body))
 * </pre>
 *
 * The certificate passes the same check as in the handshake ({@link DeviceKeyTrustManager#check}); the time must be
 * within {@link #WINDOW} of the server's, and a nonce is accepted once within twice that window, so a recorded request
 * cannot be played again. Once accepted, the certificate is put into the servlet attribute of the TLS client
 * certificates ({@link DeviceKeys#CERTIFICATE_ATTRIBUTE}), so every agent route decides exactly as with mTLS: who the
 * device is stays the decision of the credential records. Only on agent routes, only when the connection brought no
 * client certificate, and only when the server names its audiences ({@code classguard.agent.signed-audiences}).
 * A request without the headers passes unchanged and is refused by the routes for lack of a device key.
 */
final class SignedAgentRequestFilter extends OncePerRequestFilter {

    static final String CERTIFICATE = "ClassGuard-Device-Certificate";
    static final String TIME = "ClassGuard-Signature-Time";
    static final String NONCE = "ClassGuard-Signature-Nonce";
    static final String SIGNATURE = "ClassGuard-Signature";
    /** The public host name the agent connected to; one of the configured audiences. */
    static final String AUDIENCE = "ClassGuard-Audience";
    static final String CONTEXT = "classguard-agent-request-v1";
    /** Largest difference between the agent's clock and the server's. */
    static final long WINDOW = 300;
    /** Remembered nonces; above this the server answers 503 rather than forget one too early. */
    static final int MAX_NONCES = 500_000;

    private static final Pattern NONCE_FORM = Pattern.compile("[A-Za-z0-9_-]{16,64}");

    private final Set<String> audiences;
    private final Clock clock;
    private final Map<String, Long> nonces = new ConcurrentHashMap<>();

    SignedAgentRequestFilter(Set<String> audiences) {
        this(audiences, Clock.systemUTC());
    }

    SignedAgentRequestFilter(Set<String> audiences, Clock clock) {
        this.audiences = audiences.stream().map(a -> a.toLowerCase(Locale.ROOT)).collect(
                java.util.stream.Collectors.toUnmodifiableSet());
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return audiences.isEmpty() || uri == null || !uri.startsWith(AgentNameFilter.AGENT_PREFIX)
                || request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE) != null
                || request.getHeader(CERTIFICATE) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = clock.instant().getEpochSecond();
        String time = request.getHeader(TIME);
        String nonce = request.getHeader(NONCE);
        String signature = request.getHeader(SIGNATURE);
        String audience = request.getHeader(AUDIENCE);
        if (time == null || nonce == null || signature == null || audience == null
                || !NONCE_FORM.matcher(nonce).matches()
                || !audiences.contains(audience.toLowerCase(Locale.ROOT))) {
            refuse(response, "signature_refused");
            return;
        }
        long seconds;
        try {
            seconds = Long.parseLong(time);
        } catch (NumberFormatException e) {
            refuse(response, "signature_refused");
            return;
        }
        if (Math.abs(now - seconds) > WINDOW) {
            refuse(response, "signature_time");
            return;
        }
        X509Certificate certificate;
        byte[] body;
        try {
            certificate = certificate(request.getHeader(CERTIFICATE));
            DeviceKeyTrustManager.check(new X509Certificate[] {certificate});
            int limit = AgentNameFilter.maxBody(request.getMethod(), request.getRequestURI());
            body = request.getInputStream().readNBytes(limit + 1);
            if (body.length > limit) {
                ApiErrorWriter.write(response, 413, "too_large", "Request too large.");
                return;
            }
            String uri = request.getRequestURI() + (request.getQueryString() == null ? ""
                    : "?" + request.getQueryString());
            String signed = String.join("\n", CONTEXT, audience.toLowerCase(Locale.ROOT), request.getMethod(), uri,
                    time, nonce, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body)));
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(certificate.getPublicKey());
            verifier.update(signed.getBytes(StandardCharsets.UTF_8));
            if (!verifier.verify(Base64.getDecoder().decode(signature))) {
                refuse(response, "signature_refused");
                return;
            }
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            refuse(response, "signature_refused");
            return;
        }
        switch (remember(DeviceKeys.fingerprint(certificate.getPublicKey()) + ":" + nonce, now)) {
            case FULL -> {
                response.setHeader("Retry-After", "30");
                ApiErrorWriter.write(response, 503, "overloaded", "The server is busy. Try again later.");
                return;
            }
            case REPEATED -> {
                refuse(response, "signature_repeated");
                return;
            }
            case NEW -> {
            }
        }
        request.setAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE, new X509Certificate[] {certificate});
        chain.doFilter(new BodyRequest(request, body), response);
    }

    enum Nonce { NEW, REPEATED, FULL }

    private Nonce remember(String key, long now) {
        if (nonces.size() >= MAX_NONCES) {
            forget(now);
            if (nonces.size() >= MAX_NONCES) {
                return Nonce.FULL;
            }
        }
        return nonces.putIfAbsent(key, now) == null ? Nonce.NEW : Nonce.REPEATED;
    }

    /** Drops nonces older than twice the window: a request that old is refused by its time anyway. */
    void forget(long now) {
        for (Iterator<Map.Entry<String, Long>> i = nonces.entrySet().iterator(); i.hasNext();) {
            if (now - i.next().getValue() > 2 * WINDOW) {
                i.remove();
            }
        }
    }

    int remembered() {
        return nonces.size();
    }

    private static X509Certificate certificate(String base64) throws CertificateException {
        if (base64.length() > 4096) {
            throw new CertificateException("device certificate too large");
        }
        byte[] der = Base64.getDecoder().decode(base64);
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(der));
    }

    private static void refuse(HttpServletResponse response, String code) throws IOException {
        ApiErrorWriter.write(response, 401, code, "Request signature refused.");
    }

    /** The request with its body already read for the signature. */
    private static final class BodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        BodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() throws IOException {
                    return in.read();
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    return in.read(b, off, len);
                }

                @Override
                public boolean isFinished() {
                    return in.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }
    }
}
