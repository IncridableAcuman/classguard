package uz.classguard.device.internal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import uz.classguard.support.TestMaterial;

/**
 * A small SMTP server on localhost for tests: STARTTLS (or TLS at once), AUTH PLAIN, one message per connection.
 * The certificate comes from {@link TestMaterial#withTls()}. Records what it received.
 */
final class FakeSmtpServer implements AutoCloseable {

    /** One received message: the decoded AUTH PLAIN value, the envelope and the raw data. */
    record Received(String auth, String from, String to, String data) {
    }

    private final ServerSocket server;
    private final SSLContext serverTls;
    private final boolean tlsAtOnce;
    private final List<Received> received = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean refuseAuth;
    private volatile boolean offerStarttls = true;
    private final Thread thread;

    FakeSmtpServer(TestMaterial material, boolean tlsAtOnce) {
        this.tlsAtOnce = tlsAtOnce;
        try {
            this.serverTls = serverContext(material);
            this.server = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.thread = new Thread(this::serve, "fake-smtp");
        thread.setDaemon(true);
        thread.start();
    }

    int port() {
        return server.getLocalPort();
    }

    List<Received> received() {
        return List.copyOf(received);
    }

    void refuseAuth(boolean refuse) {
        this.refuseAuth = refuse;
    }

    void offerStarttls(boolean offer) {
        this.offerStarttls = offer;
    }

    /** A client trusting the test authority that reaches this server for every allowed port. */
    SmtpClient client(TestMaterial material) {
        return new SmtpClient(clientFactory(material.caCertificate()), true, p -> port());
    }

    static SSLSocketFactory clientFactory(Path caCertificate) {
        try (InputStream in = Files.newInputStream(caCertificate)) {
            KeyStore trust = KeyStore.getInstance(KeyStore.getDefaultType());
            trust.load(null, null);
            trust.setCertificateEntry("ca", CertificateFactory.getInstance("X.509").generateCertificate(in));
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(trust);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, factory.getTrustManagers(), null);
            return context.getSocketFactory();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SSLContext serverContext(TestMaterial material) throws IOException {
        Path p12 = material.root().resolve("smtp-" + System.nanoTime() + ".p12");
        try {
            Process process = new ProcessBuilder("openssl", "pkcs12", "-export", "-in",
                    material.serverCertificate().toString(), "-inkey", material.serverKey().toString(), "-out",
                    p12.toString(), "-passout", "pass:test").redirectErrorStream(true).start();
            process.getInputStream().readAllBytes();
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IOException("openssl pkcs12 failed");
            }
            KeyStore keys = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(p12)) {
                keys.load(in, "test".toCharArray());
            }
            KeyManagerFactory factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(keys, "test".toCharArray());
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(factory.getKeyManagers(), null, null);
            return context;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    private void serve() {
        while (!server.isClosed()) {
            try (Socket plain = server.accept()) {
                plain.setSoTimeout(10_000);
                talk(plain);
            } catch (IOException e) {
                // next connection, or closed
            }
        }
    }

    private Socket secure(Socket plain) throws IOException {
        SSLSocket socket = (SSLSocket) serverTls.getSocketFactory().createSocket(plain, null, plain.getPort(), true);
        socket.setUseClientMode(false);
        socket.startHandshake();
        return socket;
    }

    private void talk(Socket plain) throws IOException {
        Socket socket = tlsAtOnce ? secure(plain) : plain;
        boolean secured = tlsAtOnce;
        BufferedReader in = reader(socket);
        OutputStream out = socket.getOutputStream();
        say(out, "220 fake ESMTP");
        String auth = null;
        String from = null;
        String to = null;
        while (true) {
            String line = in.readLine();
            if (line == null) {
                return;
            }
            String upper = line.toUpperCase();
            if (upper.startsWith("EHLO")) {
                if (!secured && offerStarttls) {
                    say(out, "250-fake\r\n250 STARTTLS");
                } else {
                    say(out, "250-fake\r\n250 AUTH PLAIN");
                }
            } else if (upper.equals("STARTTLS")) {
                say(out, "220 go ahead");
                socket = secure(plain);
                secured = true;
                in = reader(socket);
                out = socket.getOutputStream();
            } else if (upper.startsWith("AUTH PLAIN ")) {
                if (refuseAuth) {
                    say(out, "535 nope");
                } else {
                    auth = new String(Base64.getDecoder().decode(line.substring(11)), StandardCharsets.UTF_8);
                    say(out, "235 ok");
                }
            } else if (upper.startsWith("MAIL FROM:")) {
                from = line.substring(10);
                say(out, "250 ok");
            } else if (upper.startsWith("RCPT TO:")) {
                to = line.substring(8);
                say(out, "250 ok");
            } else if (upper.equals("DATA")) {
                say(out, "354 go");
                StringBuilder data = new StringBuilder();
                String l;
                while ((l = in.readLine()) != null && !l.equals(".")) {
                    data.append(l).append('\n');
                }
                received.add(new Received(auth, from, to, data.toString()));
                say(out, "250 queued");
            } else if (upper.equals("QUIT")) {
                say(out, "221 bye");
                return;
            } else {
                say(out, "500 what");
            }
        }
    }

    private static BufferedReader reader(Socket socket) throws IOException {
        return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
    }

    private static void say(OutputStream out, String text) throws IOException {
        out.write((text + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    @Override
    public void close() {
        try {
            server.close();
        } catch (IOException ignored) {
            // closing only
        }
    }
}
