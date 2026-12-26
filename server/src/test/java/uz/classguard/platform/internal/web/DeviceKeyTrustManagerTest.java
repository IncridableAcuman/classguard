package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.classguard.support.DeviceKeyMaterial;

/** D-156 conditions 2, 3, 7: exactly one self-signed P-256 certificate, no authority named or trusted. */
class DeviceKeyTrustManagerTest {

    @TempDir
    static Path directory;
    private static DeviceKeyMaterial keys;
    private final DeviceKeyTrustManager manager = new DeviceKeyTrustManager();

    @BeforeAll
    static void make() {
        keys = new DeviceKeyMaterial(directory);
    }

    @Test
    void aSelfSignedP256CertificateIsAccepted() throws Exception {
        manager.checkClientTrusted(keys.p256().chain(), "EC");
    }

    @Test
    void validityDatesAreNotCheckedByTls() throws Exception {
        // Condition 6: the end of a credential is decided by the server's records, not by the TLS check.
        X509Certificate certificate = spy(keys.p256().certificate());
        manager.checkClientTrusted(new X509Certificate[] {certificate}, "EC");
        verify(certificate, never()).checkValidity();
        verify(certificate, never()).checkValidity(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void otherKeysAndChainsAreRefused() {
        assertThatThrownBy(() -> manager.checkClientTrusted(keys.rsa().chain(), "RSA"))
                .isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> manager.checkClientTrusted(keys.p384().chain(), "EC"))
                .isInstanceOf(CertificateException.class);
        DeviceKeyMaterial.Key signed = keys.p256SignedByAuthority();
        assertThatThrownBy(() -> manager.checkClientTrusted(signed.chain(), "EC"))
                .isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> manager.checkClientTrusted(new X509Certificate[] {signed.certificate()}, "EC"))
                .as("issuer differs from subject").isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> manager.checkClientTrusted(new X509Certificate[0], "EC"))
                .isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> manager.checkClientTrusted(null, "EC")).isInstanceOf(CertificateException.class);
    }

    @Test
    void aCertificateWhoseSignatureDoesNotVerifyIsRefused() throws Exception {
        X509Certificate real = keys.p256().certificate();
        X509Certificate forged = spy(real);
        // Same subject and issuer, same key, but the signature check fails (as for a changed certificate).
        org.mockito.Mockito.doThrow(new java.security.SignatureException("bad")).when(forged)
                .verify(org.mockito.ArgumentMatchers.any(java.security.PublicKey.class));
        assertThatThrownBy(() -> manager.checkClientTrusted(new X509Certificate[] {forged}, "EC"))
                .isInstanceOf(CertificateException.class);
    }

    @Test
    void noAuthorityIsNamedAndServersAreNeverChecked() {
        assertThat(manager.getAcceptedIssuers()).isEmpty();
        assertThatThrownBy(() -> manager.checkServerTrusted(keys.p256().chain(), "EC"))
                .isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> manager.checkServerTrusted(keys.p256().chain(), "EC", (javax.net.ssl.SSLEngine) null))
                .isInstanceOf(CertificateException.class);
        assertThat(mock(X509Certificate.class)).isNotNull();
    }
}
