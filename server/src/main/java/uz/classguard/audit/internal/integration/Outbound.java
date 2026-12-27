package uz.classguard.audit.internal.integration;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import java.util.List;
import java.util.function.IntUnaryOperator;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/**
 * Connections of the server to addresses an organization names (webhooks D-228, SIEM D-229): always TLS 1.2 or 1.3
 * with the host name checked against the certificate; the name is resolved once, every address it gives must be public
 * (no loopback, private, link-local, carrier-grade NAT, unique-local or multicast address) unless the installation
 * allows private addresses ({@code classguard.integration.private-addresses}), and the connection goes to the checked
 * address, so a second answer of the name server cannot lead elsewhere.
 */
class Outbound {

    /** A refusal with a fixed reason (lower case, digits and underscores), never a remote text. */
    static final class Refused extends Exception {
        private static final long serialVersionUID = 1L;
        private final String reason;

        Refused(String reason) {
            super(reason, null, false, false);
            this.reason = reason;
        }

        String reason() {
            return reason;
        }
    }

    static final int TIMEOUT_MS = 10_000;

    private final SSLSocketFactory tls;
    private final boolean privateAllowed;
    private final IntUnaryOperator ports;

    Outbound(SSLSocketFactory tls, boolean privateAllowed, IntUnaryOperator ports) {
        this.tls = tls;
        this.privateAllowed = privateAllowed;
        this.ports = ports;
    }

    /** The JDK's trusted authorities. */
    static Outbound standard(boolean privateAllowed) {
        return new Outbound((SSLSocketFactory) SSLSocketFactory.getDefault(), privateAllowed, p -> p);
    }

    /** The same rules with only the given authorities trusted (an organization's own certificate authority). */
    Outbound trusting(String pem) throws Refused {
        return new Outbound(factoryFor(pem), privateAllowed, ports);
    }

    boolean privateAllowed() {
        return privateAllowed;
    }

    /** Opens a TLS connection to {@code host:port} after the address check; the caller closes it. */
    SSLSocket open(String host, int port) throws Refused {
        InetAddress address = resolve(host);
        Socket plain = new Socket();
        try {
            plain.connect(new InetSocketAddress(address, ports.applyAsInt(port)), TIMEOUT_MS);
            plain.setSoTimeout(TIMEOUT_MS);
            SSLSocket socket = (SSLSocket) tls.createSocket(plain, host, port, true);
            SSLParameters parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            parameters.setProtocols(new String[] {"TLSv1.3", "TLSv1.2"});
            if (!literal(host)) {
                parameters.setServerNames(List.of(new SNIHostName(host)));
            }
            socket.setSSLParameters(parameters);
            socket.startHandshake();
            return socket;
        } catch (javax.net.ssl.SSLException e) {
            close(plain);
            throw new Refused("tls_failed");
        } catch (java.net.SocketTimeoutException e) {
            close(plain);
            throw new Refused("timeout");
        } catch (IOException | IllegalArgumentException e) {
            close(plain);
            throw new Refused("connection_failed");
        }
    }

    InetAddress resolve(String host) throws Refused {
        InetAddress[] all;
        try {
            all = InetAddress.getAllByName(host);
        } catch (UnknownHostException | SecurityException e) {
            throw new Refused("host_unknown");
        }
        if (all.length == 0) {
            throw new Refused("host_unknown");
        }
        if (!privateAllowed) {
            for (InetAddress a : all) {
                if (!publicAddress(a)) {
                    throw new Refused("address_refused");
                }
            }
        }
        return all[0];
    }

    /** Whether an address is reachable on the public internet (not local, private or reserved). */
    static boolean publicAddress(InetAddress a) {
        if (a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress() || a.isAnyLocalAddress()
                || a.isMulticastAddress()) {
            return false;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            int first = b[0] & 0xff;
            int second = b[1] & 0xff;
            return first != 0 && first != 255 // this network, broadcast
                    && !(first == 100 && second >= 64 && second <= 127) // carrier-grade NAT
                    && !(first == 192 && second == 0 && (b[2] & 0xff) == 0) // IETF protocol assignments
                    && !(first == 198 && (second == 18 || second == 19)) // benchmarking
                    && first < 224;
        }
        if (a instanceof Inet6Address) {
            int first = b[0] & 0xff;
            return (first & 0xfe) != 0xfc; // unique local fc00::/7
        }
        return false;
    }

    static boolean literal(String host) {
        return host.contains(":") || host.matches("[0-9.]+");
    }

    /** Parses one to five PEM certificates; refuses anything else. */
    static List<Certificate> certificates(String pem) throws Refused {
        if (pem == null || pem.isBlank() || pem.length() > 20_000 || !pem.contains("-----BEGIN CERTIFICATE-----")) {
            throw new Refused("certificate_invalid");
        }
        try {
            Collection<? extends Certificate> all = CertificateFactory.getInstance("X.509")
                    .generateCertificates(new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
            if (all.isEmpty() || all.size() > 5) {
                throw new Refused("certificate_invalid");
            }
            return List.copyOf(all);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new Refused("certificate_invalid");
        }
    }

    private static SSLSocketFactory factoryFor(String pem) throws Refused {
        List<Certificate> certificates = certificates(pem);
        try {
            KeyStore trust = KeyStore.getInstance(KeyStore.getDefaultType());
            trust.load(null, null);
            for (int i = 0; i < certificates.size(); i++) {
                trust.setCertificateEntry("ca" + i, certificates.get(i));
            }
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(trust);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, factory.getTrustManagers(), null);
            return context.getSocketFactory();
        } catch (GeneralSecurityException | IOException e) {
            throw new Refused("certificate_invalid");
        }
    }

    private static void close(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // closing only
        }
    }
}
