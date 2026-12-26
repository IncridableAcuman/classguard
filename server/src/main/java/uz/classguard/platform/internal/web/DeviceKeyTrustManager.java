package uz.classguard.platform.internal.web;

import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedTrustManager;
import uz.classguard.platform.api.DeviceKeys;

/**
 * Trust manager of the agent TLS name only (ADR-008, D-156 conditions 2, 3, 4, 7; trial in
 * {@code ENROLLMENT_AND_AGENT_READINESS.md} §2). It accepts exactly one self-signed certificate with an EC P-256 key
 * whose signature verifies with its own key (proof of possession happens in the TLS handshake itself). It names no
 * certificate authority to the client, trusts none, and never decides who the device is: identity and validity of a
 * credential are decided by the server's records (conditions 4 to 6). Validity dates of the certificate are therefore
 * not checked here (an expired credential is refused by the database, not by TLS).
 *
 * <p>Tomcat creates this class by name ({@code trustManagerClassName}) for the agent host configuration; it is never
 * used for the console name (condition 8).
 */
public final class DeviceKeyTrustManager extends X509ExtendedTrustManager {

    public DeviceKeyTrustManager() {
    }

    static void check(X509Certificate[] chain) throws CertificateException {
        if (chain == null || chain.length != 1 || chain[0] == null) {
            throw new CertificateException("device key: exactly one certificate expected");
        }
        X509Certificate certificate = chain[0];
        if (!DeviceKeys.isP256(certificate.getPublicKey())) {
            throw new CertificateException("device key: not an EC P-256 key");
        }
        if (!certificate.getSubjectX500Principal().equals(certificate.getIssuerX500Principal())) {
            throw new CertificateException("device key: not self-signed");
        }
        try {
            certificate.verify(certificate.getPublicKey());
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new CertificateException("device key: signature does not verify with its own key");
        }
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        check(chain);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket)
            throws CertificateException {
        check(chain);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
            throws CertificateException {
        check(chain);
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        throw new CertificateException("device key trust manager: servers are never checked here");
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket)
            throws CertificateException {
        throw new CertificateException("device key trust manager: servers are never checked here");
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
            throws CertificateException {
        throw new CertificateException("device key trust manager: servers are never checked here");
    }

    /** No authority is named to the client (condition 3), so a standard client offers its self-signed key. */
    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return new X509Certificate[0];
    }
}
