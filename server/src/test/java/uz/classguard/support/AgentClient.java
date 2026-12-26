package uz.classguard.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

/**
 * A small HTTPS/1.1 client for agent tests: it connects to 127.0.0.1 (the agent name resolves to ::1 on the test
 * machine) and sets the TLS name, the Host header and the client key independently, so that the name checks of D-158
 * can be tested. It trusts only the test authority and checks the server name like a real agent (FR-AGENT-003).
 */
public final class AgentClient {

    /** One answer; {@code serverAskedForCertificate} is true if the server's handshake requested a client key. */
    public record Answer(int status, Map<String, String> headers, String body, boolean keyRequested) {
    }

    private final Path caCertificate;
    private final int port;

    public AgentClient(Path caCertificate, int port) {
        this.caCertificate = caCertificate;
        this.port = port;
    }

    /**
     * One request.
     *
     * @param sni the TLS name, or {@code null} for none
     * @param host the Host header
     * @param keyStore the device key store, or {@code null} for no client key
     * @param protocols enabled TLS protocols, or {@code null} for the default
     */
    public Answer request(String sni, String host, Path keyStore, List<String> protocols, String method, String path,
            String contentType, String body) throws IOException {
        boolean[] requested = {false};
        SSLContext context = context(keyStore, requested);
        try (SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket("127.0.0.1", port)) {
            socket.setSoTimeout(10_000);
            SSLParameters parameters = socket.getSSLParameters();
            if (sni != null) {
                parameters.setServerNames(List.of(new SNIHostName(sni)));
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
            } else {
                parameters.setServerNames(List.of());
            }
            if (protocols != null) {
                parameters.setProtocols(protocols.toArray(String[]::new));
            }
            socket.setSSLParameters(parameters);
            socket.startHandshake();
            byte[] payload = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
            StringBuilder head = new StringBuilder(method + " " + path + " HTTP/1.1\r\nHost: " + host
                    + "\r\nConnection: close\r\n");
            if (contentType != null) {
                head.append("Content-Type: ").append(contentType).append("\r\n");
            }
            if (body != null) {
                head.append("Content-Length: ").append(payload.length).append("\r\n");
            }
            head.append("\r\n");
            OutputStream out = socket.getOutputStream();
            out.write(head.toString().getBytes(StandardCharsets.US_ASCII));
            out.write(payload);
            out.flush();
            return parse(socket.getInputStream(), requested[0]);
        }
    }

    /** A request with the agent name as TLS name and Host. */
    public Answer agent(Path keyStore, String method, String path, String body) throws IOException {
        return request(TestMaterial.AGENT_NAME, TestMaterial.AGENT_NAME, keyStore, null, method, path,
                body == null ? null : "application/json", body);
    }

    private SSLContext context(Path keyStore, boolean[] requested) {
        try (InputStream in = Files.newInputStream(caCertificate)) {
            KeyStore trust = KeyStore.getInstance(KeyStore.getDefaultType());
            trust.load(null, null);
            trust.setCertificateEntry("ca", CertificateFactory.getInstance("X.509").generateCertificate(in));
            TrustManagerFactory trustFactory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            trustFactory.init(trust);
            KeyManagerFactory keyFactory = null;
            if (keyStore != null) {
                keyFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                keyFactory.init(DeviceKeys.load(keyStore), DeviceKeys.PASSWORD);
            }
            SSLContext context = SSLContext.getInstance("TLS");
            javax.net.ssl.KeyManager[] keys = keyFactory == null ? null
                    : new javax.net.ssl.KeyManager[] {recording((javax.net.ssl.X509ExtendedKeyManager)
                            keyFactory.getKeyManagers()[0], requested)};
            context.init(keys, trustFactory.getTrustManagers(), null);
            return context;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A key manager that notes whether the server asked for a client key (a CertificateRequest). */
    private static javax.net.ssl.X509ExtendedKeyManager recording(javax.net.ssl.X509ExtendedKeyManager keys,
            boolean[] requested) {
        return new javax.net.ssl.X509ExtendedKeyManager() {
            @Override
            public String[] getClientAliases(String keyType, java.security.Principal[] issuers) {
                return keys.getClientAliases(keyType, issuers);
            }

            @Override
            public String chooseClientAlias(String[] keyType, java.security.Principal[] issuers,
                    java.net.Socket socket) {
                requested[0] = true;
                return keys.chooseClientAlias(keyType, issuers, socket);
            }

            @Override
            public String[] getServerAliases(String keyType, java.security.Principal[] issuers) {
                return null;
            }

            @Override
            public String chooseServerAlias(String keyType, java.security.Principal[] issuers,
                    java.net.Socket socket) {
                return null;
            }

            @Override
            public java.security.cert.X509Certificate[] getCertificateChain(String alias) {
                return keys.getCertificateChain(alias);
            }

            @Override
            public java.security.PrivateKey getPrivateKey(String alias) {
                return keys.getPrivateKey(alias);
            }
        };
    }

    private static Answer parse(InputStream in, boolean keyRequested) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        in.transferTo(all);
        String text = all.toString(StandardCharsets.UTF_8);
        int end = text.indexOf("\r\n\r\n");
        String head = end < 0 ? text : text.substring(0, end);
        String body = end < 0 ? "" : text.substring(end + 4);
        String[] lines = head.split("\r\n");
        int status = Integer.parseInt(lines[0].split(" ")[1]);
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) {
                headers.put(lines[i].substring(0, colon).toLowerCase(Locale.ROOT), lines[i].substring(colon + 1).trim());
            }
        }
        if ("chunked".equalsIgnoreCase(headers.get("transfer-encoding"))) {
            body = dechunk(body);
        }
        return new Answer(status, headers, body, keyRequested);
    }

    private static String dechunk(String body) {
        StringBuilder out = new StringBuilder();
        int at = 0;
        while (at < body.length()) {
            int line = body.indexOf("\r\n", at);
            if (line < 0) {
                break;
            }
            int size = Integer.parseInt(body.substring(at, line).trim(), 16);
            if (size == 0) {
                break;
            }
            out.append(body, line + 2, line + 2 + size);
            at = line + 2 + size + 2;
        }
        return out.toString();
    }
}
