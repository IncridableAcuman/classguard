package uz.classguard.platform.internal.tls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uz.classguard.support.DeviceKeys;
import uz.classguard.support.TestMaterial;

/** D-156 conditions 2, 3, 6, 7: the trust manager of the agent name, on certificates made by keytool. */
class DeviceKeyTrustManagerTest {

    private static TestMaterial material;
    private final DeviceKeyTrustManager trust = new DeviceKeyTrustManager();

    @BeforeAll
    static void create() {
        material = TestMaterial.create();
    }

    @AfterAll
    static void remove() {
        material.close();
    }

    private static X509Certificate[] chain(DeviceKeys.Kind kind) throws Exception {
        Path store = DeviceKeys.create(material.root(), kind);
        KeyStore keys = DeviceKeys.load(store);
        Certificate[] chain = keys.getCertificateChain("device");
        return Arrays.copyOf(chain, chain.length, X509Certificate[].class);
    }

    @ParameterizedTest
    @EnumSource(value = DeviceKeys.Kind.class, names = {"P256", "P256_EXPIRED"})
    void oneSelfSignedP256CertificateIsAcceptedEvenAfterItsEnd(DeviceKeys.Kind kind) throws Exception {
        X509Certificate[] chain = chain(kind);
        assertThatCode(() -> trust.checkClientTrusted(chain, "EC")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(value = DeviceKeys.Kind.class, names = {"P384", "RSA", "P256_CHAIN"})
    void everyOtherClientCertificateIsRefused(DeviceKeys.Kind kind) throws Exception {
        X509Certificate[] chain = chain(kind);
        assertThatThrownBy(() -> trust.checkClientTrusted(chain, "EC")).isInstanceOf(CertificateException.class);
    }

    @Test
    void aCertificateSignedByAnotherKeyIsRefused() throws Exception {
        // The device certificate of a chain carries a P-256 key but is signed by the authority's key.
        X509Certificate[] chain = chain(DeviceKeys.Kind.P256_CHAIN);
        assertThatThrownBy(() -> trust.checkClientTrusted(new X509Certificate[] {chain[0]}, "EC"))
                .isInstanceOf(CertificateException.class).hasMessageContaining("own key");
    }

    @Test
    void noChainOrAnEmptyChainIsRefused() {
        assertThatThrownBy(() -> trust.checkClientTrusted(null, "EC")).isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> trust.checkClientTrusted(new X509Certificate[0], "EC"))
                .isInstanceOf(CertificateException.class);
    }

    @Test
    void itNamesNoAuthorityAndTrustsNoServer() throws Exception {
        assertThat(trust.getAcceptedIssuers()).isEmpty();
        X509Certificate[] chain = chain(DeviceKeys.Kind.P256);
        assertThatThrownBy(() -> trust.checkServerTrusted(chain, "EC")).isInstanceOf(CertificateException.class);
    }
}
