package uz.classguard.platform.internal.tls;

import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedTrustManager;
import uz.classguard.platform.api.AgentKey;

/**
 * Trust manager of the agent TLS name only (ADR-008, D-156 conditions 2, 3, 4, 7; trial in
 * {@code ENROLLMENT_AND_AGENT_READINESS.md} §2). Security-relevant code: it must stay this small.
 * <ul>
 * <li>Accepts exactly one certificate (no chain) that carries an EC P-256 key and is signed by that same key (a
 * self-signed certificate, checked cryptographically).</li>
 * <li>Names no certificate authority ({@link #getAcceptedIssuers()} is empty), so a client may present its own
 * certificate; no authority is configured for this trust model.</li>
 * <li>Does not check the validity dates: an expired certificate passes TLS, and the server's records decide whether the
 * credential is still valid (ADR-008, D-156 condition 6).</li>
 * <li>Never decides who the device is: acceptance here gives no permission. Every agent route looks the key up.</li>
 * <li>Trusts no server: it is never used by a client.</li>
 * </ul>
 * Tomcat creates it by class name ({@code trustManagerClassName}) for the agent name, never for the console name
 * (D-156 condition 8).
 */
public final class DeviceKeyTrustManager extends X509ExtendedTrustManager {

    private static final X509Certificate[] NO_ISSUERS = new X509Certificate[0];

    public DeviceKeyTrustManager() {
        // Created by Tomcat by class name.
    }

    /**
     * The check of one client certificate.
     *
     * @throws CertificateException unless it is one self-signed EC P-256 certificate
     */
    static void check(X509Certificate[] chain) throws CertificateException {
        if (chain == null || chain.length != 1 || chain[0] == null) {
            throw new CertificateException("device key: exactly one certificate expected");
        }
        X509Certificate certificate = chain[0];
        if (!AgentKey.isP256(certificate.getPublicKey().getEncoded())) {
            throw new CertificateException("device key: an EC P-256 key expected");
        }
        try {
            certificate.verify(certificate.getPublicKey());
        } catch (GeneralSecurityException e) {
            throw new CertificateException("device key: not signed by its own key");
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
        throw new CertificateException("device key trust manager: trusts no server");
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket)
            throws CertificateException {
        throw new CertificateException("device key trust manager: trusts no server");
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine)
            throws CertificateException {
        throw new CertificateException("device key trust manager: trusts no server");
    }

    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return NO_ISSUERS;
    }
}
