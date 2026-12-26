package uz.classguard.platform.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.HexFormat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.classguard.support.DeviceKeyMaterial;

/** Device keys of ADR-008: P-256 only, fingerprint SHA-256 over the DER SubjectPublicKeyInfo. */
class DeviceKeysTest {

    @TempDir
    static Path directory;
    private static DeviceKeyMaterial keys;
    private static DeviceKeyMaterial.Key device;

    @BeforeAll
    static void make() {
        keys = new DeviceKeyMaterial(directory);
        device = keys.p256();
    }

    @Test
    void theFingerprintIsSha256OverTheSubjectPublicKeyInfoLikeOpenssl() throws Exception {
        // openssl x509 -pubkey | openssl pkey -pubin -outform DER | sha256 gives the same bytes.
        Process p = new ProcessBuilder("sh", "-c", "openssl x509 -in \"$1\" -pubkey -noout | openssl pkey -pubin"
                + " -outform DER | openssl dgst -sha256 -r", "sh", device.certificateFile().toString())
                .redirectErrorStream(true).start();
        String openssl = new String(p.getInputStream().readAllBytes()).split(" ")[0].trim();
        p.waitFor();
        assertThat(DeviceKeys.fingerprint(device.certificate().getPublicKey())).isEqualTo(openssl)
                .matches("[0-9a-f]{64}");
        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(device.certificate().getPublicKey().getEncoded())))
                .isEqualTo(DeviceKeys.fingerprint(device.certificate().getPublicKey()));
    }

    @Test
    void onlyAP256KeyIsParsed() {
        assertThat(DeviceKeys.parse(device.publicKeyBase64())).contains(device.certificate().getPublicKey());
        assertThat(DeviceKeys.parse(keys.p384().publicKeyBase64())).isEmpty();
        assertThat(DeviceKeys.parse(keys.rsa().publicKeyBase64())).isEmpty();
        assertThat(DeviceKeys.parse("not base64 !")).isEmpty();
        assertThat(DeviceKeys.parse(Base64.getEncoder().encodeToString(new byte[91]))).isEmpty();
        assertThat(DeviceKeys.parse("")).isEmpty();
        assertThat(DeviceKeys.parse(null)).isEmpty();
        assertThat(DeviceKeys.parse("A".repeat(10_000))).isEmpty();
        // Extra bytes after the structure are refused (the key must be exactly its DER encoding).
        byte[] der = device.certificate().getPublicKey().getEncoded();
        byte[] longer = java.util.Arrays.copyOf(der, der.length + 1);
        assertThat(DeviceKeys.parse(Base64.getEncoder().encodeToString(longer))).isEmpty();
    }

    @Test
    void theConnectionKeyNeedsExactlyOneP256Certificate() {
        assertThat(DeviceKeys.fromConnection(new X509Certificate[] {device.certificate()}))
                .contains(device.certificate().getPublicKey());
        assertThat(DeviceKeys.fromConnection(null)).isEmpty();
        assertThat(DeviceKeys.fromConnection("text")).isEmpty();
        assertThat(DeviceKeys.fromConnection(new X509Certificate[0])).isEmpty();
        assertThat(DeviceKeys.fromConnection(keys.p256SignedByAuthority().chain())).isEmpty();
        assertThat(DeviceKeys.fromConnection(keys.rsa().chain())).isEmpty();
    }

    @Test
    void theKeyFilesStayInTheTemporaryDirectory() {
        assertThat(Files.exists(device.keyFile())).isTrue();
        assertThat(device.keyFile().startsWith(directory)).isTrue();
    }
}
