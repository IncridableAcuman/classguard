package uz.classguard.device.internal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * A small SMTP client for alert e-mails (D-225), on the JDK only. Every connection is encrypted: {@code tls} opens
 * TLS at once (port 465), {@code starttls} upgrades before anything else is said and stops if the server does not
 * offer it. The server certificate and its name are checked (HTTPS rules). Authentication is AUTH PLAIN, only over
 * TLS. The connection goes only to the ports of {@link #PORTS} and never to a loopback, link-local, wildcard or
 * multicast address (an organization's setting must not reach the server itself).
 * <p>
 * Failures are reported as a {@link Failure} with a fixed reason, never with the server's own text, the password or
 * the message: the reason is shown to the organization and stored.
 */
final class SmtpClient {

    static final Set<Integer> PORTS = Set.of(25, 465, 587, 2525);
    static final int TIMEOUT_MS = 15_000;

    /** Why sending failed; {@code code} is stored and shown. */
    static final class Failure extends Exception {
        private static final long serialVersionUID = 1L;
        private final String code;

        Failure(String code) {
            super(code, null, false, false);
            this.code = code;
        }

        String code() {
            return code;
        }
    }

    /** Where and how to connect. */
    record Server(String host, int port, String security, String username, String password, String from) {
        @Override
        public String toString() {
            return "Server[" + host + ":" + port + ", " + security + "]";
        }
    }

    private final SSLSocketFactory tls;
    private final boolean localAllowed;
    private final java.util.function.IntUnaryOperator ports;

    /** A client with the JDK's trusted authorities that refuses local addresses. */
    SmtpClient() {
        this((SSLSocketFactory) SSLSocketFactory.getDefault(), false, port -> port);
    }

    /**
     * A client with other trusted authorities. Only tests allow local addresses and move an allowed port to the port
     * a test server listens on.
     */
    SmtpClient(SSLSocketFactory tls, boolean localAllowed, java.util.function.IntUnaryOperator ports) {
        this.tls = tls;
        this.localAllowed = localAllowed;
        this.ports = ports;
    }

    /** A file sent with a message (map 15.8, D-235: the CSV of a scheduled report). */
    record Attachment(String fileName, String contentType, byte[] content) {
        Attachment {
            if (fileName == null || !fileName.matches("[A-Za-z0-9._-]{1,100}")) {
                throw new IllegalArgumentException("attachment: file name");
            }
            if (contentType == null || !contentType.matches("[a-z]+/[a-z0-9.+-]+")) {
                throw new IllegalArgumentException("attachment: content type");
            }
        }

        @Override
        public String toString() {
            return "Attachment[" + fileName + ", " + content.length + " bytes]";
        }
    }

    /** Sends one plain-text message to one recipient. */
    void send(Server server, String to, String subject, String body) throws Failure {
        send(server, to, subject, body, null);
    }

    /** Sends one plain-text message, with an attachment or none, to one recipient. */
    void send(Server server, String to, String subject, String body, Attachment attachment) throws Failure {
        if (!PORTS.contains(server.port())) {
            throw new Failure("port_refused");
        }
        InetAddress address = resolve(server.host());
        Socket plain = null;
        try {
            plain = new Socket();
            plain.connect(new InetSocketAddress(address, ports.applyAsInt(server.port())), TIMEOUT_MS);
            plain.setSoTimeout(TIMEOUT_MS);
            Socket socket = plain;
            if ("tls".equals(server.security())) {
                socket = upgrade(plain, server.host());
            }
            Conversation c = new Conversation(socket);
            c.expect(220, "greeting_failed");
            List<String> features = c.ehlo();
            if ("starttls".equals(server.security())) {
                if (features.stream().noneMatch(f -> f.toUpperCase(Locale.ROOT).startsWith("STARTTLS"))) {
                    throw new Failure("starttls_missing");
                }
                c.command("STARTTLS", 220, "starttls_failed");
                socket = upgrade(plain, server.host());
                c = new Conversation(socket);
                features = c.ehlo();
            }
            if (server.username() != null && !server.username().isEmpty()) {
                byte[] token = ("\0" + server.username() + "\0" + (server.password() == null ? "" : server.password()))
                        .getBytes(StandardCharsets.UTF_8);
                c.command("AUTH PLAIN " + Base64.getEncoder().encodeToString(token), 235, "authentication_refused");
            }
            c.command("MAIL FROM:<" + server.from() + ">", 250, "sender_refused");
            c.command("RCPT TO:<" + to + ">", 250, "recipient_refused");
            c.command("DATA", 354, "message_refused");
            c.write(message(server.from(), to, subject, body, attachment));
            c.expect(250, "message_refused");
            try {
                c.command("QUIT", 221, "quit_failed");
            } catch (Failure ignored) {
                // The message is accepted; a rude goodbye changes nothing.
            }
        } catch (javax.net.ssl.SSLException e) {
            throw new Failure("tls_failed");
        } catch (java.net.SocketTimeoutException e) {
            throw new Failure("timeout");
        } catch (IOException e) {
            throw new Failure("connection_failed");
        } finally {
            if (plain != null) {
                try {
                    plain.close();
                } catch (IOException ignored) {
                    // closing only
                }
            }
        }
    }

    private InetAddress resolve(String host) throws Failure {
        InetAddress address;
        try {
            address = InetAddress.getByName(host);
        } catch (UnknownHostException e) {
            throw new Failure("host_unknown");
        }
        if (!localAllowed && (address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isAnyLocalAddress() || address.isMulticastAddress())) {
            throw new Failure("address_refused");
        }
        return address;
    }

    private SSLSocket upgrade(Socket plain, String host) throws IOException {
        SSLSocket socket = (SSLSocket) tls.createSocket(plain, host, plain.getPort(), true);
        SSLParameters parameters = socket.getSSLParameters();
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        parameters.setProtocols(new String[] {"TLSv1.3", "TLSv1.2"});
        if (!host.isEmpty() && !Character.isDigit(host.charAt(host.length() - 1)) && !host.contains(":")) {
            parameters.setServerNames(List.of(new SNIHostName(host)));
        }
        socket.setSSLParameters(parameters);
        socket.startHandshake();
        return socket;
    }

    /** The message with headers; lines end in CRLF, a leading dot is doubled, and it ends with the lone dot. */
    static String message(String from, String to, String subject, String body) {
        return message(from, to, subject, body, null);
    }

    /**
     * The message with headers, as multipart/mixed when there is an attachment. Every part is base64, so no line of
     * the data starts with a dot; the data ends with the lone dot.
     */
    static String message(String from, String to, String subject, String body, Attachment attachment) {
        StringBuilder out = new StringBuilder();
        out.append("From: ClassGuard <").append(from).append(">\r\n");
        out.append("To: <").append(to).append(">\r\n");
        out.append("Subject: ").append(subjectHeader(subject)).append("\r\n");
        out.append("Date: ").append(DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now())).append("\r\n");
        out.append("Message-ID: <").append(UUID.randomUUID()).append('@').append(from.substring(from.indexOf('@') + 1))
                .append(">\r\n");
        out.append("Auto-Submitted: auto-generated\r\n");
        out.append("MIME-Version: 1.0\r\n");
        byte[] text = body.replace("\r\n", "\n").replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8);
        if (attachment == null) {
            out.append("Content-Type: text/plain; charset=UTF-8\r\n");
            out.append("Content-Transfer-Encoding: base64\r\n\r\n");
            out.append(base64(text)).append("\r\n.\r\n");
            return out.toString();
        }
        String boundary = "classguard-" + UUID.randomUUID();
        out.append("Content-Type: multipart/mixed; boundary=\"").append(boundary).append("\"\r\n\r\n");
        out.append("--").append(boundary).append("\r\n");
        out.append("Content-Type: text/plain; charset=UTF-8\r\n");
        out.append("Content-Transfer-Encoding: base64\r\n\r\n");
        out.append(base64(text)).append("\r\n");
        out.append("--").append(boundary).append("\r\n");
        out.append("Content-Type: ").append(attachment.contentType()).append("; name=\"").append(attachment.fileName())
                .append("\"\r\n");
        out.append("Content-Disposition: attachment; filename=\"").append(attachment.fileName()).append("\"\r\n");
        out.append("Content-Transfer-Encoding: base64\r\n\r\n");
        out.append(base64(attachment.content())).append("\r\n");
        out.append("--").append(boundary).append("--\r\n.\r\n");
        return out.toString();
    }

    private static String base64(byte[] data) {
        return Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(data);
    }

    /** The subject as an encoded word when it is not plain ASCII; line breaks never pass. */
    static String subjectHeader(String subject) {
        String flat = subject.replaceAll("[\\r\\n]+", " ");
        if (flat.chars().allMatch(ch -> ch >= 0x20 && ch < 0x7f)) {
            return flat;
        }
        return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(flat.getBytes(StandardCharsets.UTF_8)) + "?=";
    }

    /** Line-based talk with the server. */
    private static final class Conversation {
        private final BufferedReader in;
        private final OutputStream out;

        Conversation(Socket socket) throws IOException {
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            this.out = socket.getOutputStream();
        }

        List<String> ehlo() throws IOException, Failure {
            write("EHLO classguard\r\n");
            List<String> lines = reply(250, "greeting_failed");
            return lines.size() > 1 ? lines.subList(1, lines.size()) : List.of();
        }

        void command(String line, int expected, String failure) throws IOException, Failure {
            write(line + "\r\n");
            reply(expected, failure);
        }

        void expect(int expected, String failure) throws IOException, Failure {
            reply(expected, failure);
        }

        void write(String text) throws IOException {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }

        /** The text of each line of one reply (multi-line replies use "250-"). */
        private List<String> reply(int expected, String failure) throws IOException, Failure {
            List<String> lines = new ArrayList<>();
            while (true) {
                String line = in.readLine();
                if (line == null || line.length() < 3) {
                    throw new Failure(failure);
                }
                int code;
                try {
                    code = Integer.parseInt(line.substring(0, 3));
                } catch (NumberFormatException e) {
                    throw new Failure(failure);
                }
                lines.add(line.length() > 4 ? line.substring(4) : "");
                if (line.length() == 3 || line.charAt(3) != '-') {
                    if (code != expected) {
                        throw new Failure(failure);
                    }
                    return lines;
                }
                if (lines.size() > 100) {
                    throw new Failure(failure);
                }
            }
        }
    }
}
