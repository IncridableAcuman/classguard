package uz.classguard.audit.internal.integration;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.net.ssl.SSLSocket;

/**
 * One HTTPS POST of a webhook (D-228) over {@link Outbound}: HTTP/1.1, {@code Connection: close}, no redirects
 * followed; only the status line of the answer is read. A 2xx status counts as delivered.
 */
class HttpsPoster {

    /** Sends a webhook POST; returns the HTTP status of the answer. */
    interface Sender {
        int post(URI url, Map<String, String> headers, byte[] body) throws Outbound.Refused;
    }

    private final Outbound outbound;

    HttpsPoster(Outbound outbound) {
        this.outbound = outbound;
    }

    int post(URI url, Map<String, String> headers, byte[] body) throws Outbound.Refused {
        if (!"https".equals(url.getScheme()) || url.getHost() == null || url.getRawUserInfo() != null) {
            throw new Outbound.Refused("url_refused");
        }
        int port = url.getPort() == -1 ? 443 : url.getPort();
        String target = (url.getRawPath() == null || url.getRawPath().isEmpty() ? "/" : url.getRawPath())
                + (url.getRawQuery() == null ? "" : "?" + url.getRawQuery());
        String host = url.getHost().startsWith("[") ? url.getHost().substring(1, url.getHost().length() - 1)
                : url.getHost();
        try (SSLSocket socket = outbound.open(host, port)) {
            StringBuilder head = new StringBuilder();
            head.append("POST ").append(target).append(" HTTP/1.1\r\n");
            head.append("Host: ").append(url.getHost()).append(url.getPort() == -1 ? "" : ":" + port).append("\r\n");
            for (Map.Entry<String, String> h : headers.entrySet()) {
                head.append(h.getKey()).append(": ").append(h.getValue()).append("\r\n");
            }
            head.append("Content-Length: ").append(body.length).append("\r\n");
            head.append("Connection: close\r\n\r\n");
            OutputStream out = socket.getOutputStream();
            out.write(head.toString().getBytes(StandardCharsets.US_ASCII));
            out.write(body);
            out.flush();
            return status(socket.getInputStream());
        } catch (java.net.SocketTimeoutException e) {
            throw new Outbound.Refused("timeout");
        } catch (IOException e) {
            throw new Outbound.Refused("connection_failed");
        }
    }

    /** The status of {@code HTTP/1.x NNN ...}; at most 1000 bytes are read for it. */
    static int status(InputStream in) throws IOException, Outbound.Refused {
        StringBuilder line = new StringBuilder();
        int c;
        while ((c = in.read()) != -1 && c != '\n') {
            if (line.length() >= 1000) {
                throw new Outbound.Refused("answer_invalid");
            }
            line.append((char) c);
        }
        String text = line.toString().strip();
        if (!text.matches("HTTP/1\\.[01] [1-5][0-9]{2}( .*)?")) {
            throw new Outbound.Refused("answer_invalid");
        }
        return Integer.parseInt(text.substring(9, 12));
    }
}
