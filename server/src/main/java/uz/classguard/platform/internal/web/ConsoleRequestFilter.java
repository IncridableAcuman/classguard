package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.ByteArrayInputStream;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Forged requests (SECURITY_ARCHITECTURE §2): every changing console request, also sign-in, needs an {@code Origin}
 * that is exactly the console address, else 403 {@code origin_refused}; only JSON is accepted, else 415
 * {@code unsupported_type}. In M1 there is no console yet; its address is this server's own HTTPS address with the host
 * {@code localhost} and the port the request came in on. M2 makes it a setting.
 */
final class ConsoleRequestFilter extends OncePerRequestFilter {

    private static final Set<String> READING = Set.of("GET", "HEAD", "OPTIONS");

    /** The one route a page on another address may send to: the contact form of the landing page. */
    static final String INQUIRIES = "/api/v1/inquiries";

    private final Set<String> inquiryOrigins;

    ConsoleRequestFilter() {
        this(Set.of());
    }

    /** @param inquiryOrigins addresses besides the console allowed to send {@code POST /api/v1/inquiries} */
    ConsoleRequestFilter(Set<String> inquiryOrigins) {
        this.inquiryOrigins = Set.copyOf(inquiryOrigins);
    }

    /** NFR-SEC-006: the largest console request (1 MB); the inventory limit of 5 MB belongs to the agent API. */
    static final int MAX_BODY = 1024 * 1024;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || READING.contains(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String console = "https://localhost:" + request.getLocalPort();
        String origin = request.getHeader("Origin");
        boolean inquiry = "POST".equals(request.getMethod()) && INQUIRIES.equals(request.getRequestURI())
                && origin != null && inquiryOrigins.contains(origin);
        if (!console.equals(origin) && !inquiry) {
            ApiErrorWriter.write(response, 403, "origin_refused", "Origin refused.");
            return;
        }
        String type = request.getContentType();
        boolean json;
        try {
            json = type != null && MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(type));
        } catch (RuntimeException e) {
            json = false;
        }
        boolean body = request.getContentLengthLong() > 0 || request.getHeader("Transfer-Encoding") != null;
        if (!json && body) {
            ApiErrorWriter.write(response, 415, "unsupported_type", "Only JSON is accepted.");
            return;
        }
        if (request.getContentLengthLong() > MAX_BODY) {
            ApiErrorWriter.write(response, 413, "too_large", "Request too large.");
            return;
        }
        if (request.getContentLengthLong() < 0 && body) {
            // No length given (chunked): read at most one byte more than the limit, then pass the read body on.
            byte[] read = request.getInputStream().readNBytes(MAX_BODY + 1);
            if (read.length > MAX_BODY) {
                ApiErrorWriter.write(response, 413, "too_large", "Request too large.");
                return;
            }
            chain.doFilter(new ReadBody(request, read), response);
            return;
        }
        chain.doFilter(request, response);
    }

    /** A request whose body was already read, within the limit. */
    private static final class ReadBody extends HttpServletRequestWrapper {

        private final byte[] body;

        ReadBody(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return in.read();
                }

                @Override
                public int read(byte[] b, int off, int len) {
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
                    throw new UnsupportedOperationException("no asynchronous reading");
                }
            };
        }
    }
}
