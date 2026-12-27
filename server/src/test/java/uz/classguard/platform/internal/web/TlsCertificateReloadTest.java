package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ssl.DefaultSslBundleRegistry;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.pem.PemSslStoreBundle;
import org.springframework.boot.ssl.pem.PemSslStoreDetails;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;
import uz.classguard.platform.api.TlsCertificates;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.support.TestMaterial;

/** Map 13.14 (D-255): which changed TLS files are loaded while running and which are refused. */
class TlsCertificateReloadTest {

    private static final String AGENT = "agent.classguard.test";

    private TestMaterial first;
    private TestMaterial second;
    private Path certificate;
    private Path key;
    private final List<String> loaded = new ArrayList<>();
    private TlsCertificateReload reload;

    @BeforeEach
    void setUp() throws Exception {
        first = TestMaterial.create().withTls(AGENT);
        second = TestMaterial.create().withTls(AGENT);
        certificate = first.secretsDirectory().resolve("server.crt");
        Files.copy(first.serverCertificate(), certificate);
        key = first.writePrivate(first.secretsDirectory().resolve("server.key"),
                Files.readString(first.serverKey()));
        reload = TlsCertificateReload.forTest(new SecretFilePolicy(), Clock.systemUTC());
        reload.watch("agent", certificate, key, "classguard.agent.private-key-file", AGENT,
                (c, k) -> loaded.add(c));
        reload.markStartingPairs();
    }

    @AfterEach
    void tearDown() {
        reload.close();
        first.close();
        second.close();
    }

    private TlsCertificates.Status status() {
        return reload.status().get(0);
    }

    private void replaceKey(Path from) throws Exception {
        first.writePrivate(key, Files.readString(from));
    }

    @Test
    void theStartingPairIsInUseAndUnchangedFilesAreNotLoadedAgain() {
        assertThat(status().validUntil()).isAfter(Instant.now());
        assertThat(status().loadedAt()).isNotNull();
        reload.checkNow();
        assertThat(loaded).isEmpty();
        assertThat(status().refused()).isNull();
    }

    @Test
    void aNewValidPairIsLoaded() throws Exception {
        Instant before = status().loadedAt();
        Files.copy(second.serverCertificate(), certificate, StandardCopyOption.REPLACE_EXISTING);
        replaceKey(second.serverKey());
        reload.checkNow();
        assertThat(loaded).containsExactly(Files.readString(second.serverCertificate()));
        assertThat(status().refused()).isNull();
        assertThat(status().loadedAt()).isAfterOrEqualTo(before);
        reload.checkNow();
        assertThat(loaded).hasSize(1);
    }

    @Test
    void aCertificateWithoutItsKeyIsRefusedOnceAndTheLoadFollowsWhenTheKeyArrives() throws Exception {
        Files.copy(second.serverCertificate(), certificate, StandardCopyOption.REPLACE_EXISTING);
        reload.checkNow();
        reload.checkNow();
        assertThat(loaded).isEmpty();
        assertThat(status().refused()).isEqualTo("key_mismatch");
        assertThat(status().refusedAt()).isNotNull();
        replaceKey(second.serverKey());
        reload.checkNow();
        assertThat(loaded).hasSize(1);
        assertThat(status().refused()).isNull();
    }

    @Test
    void textThatIsNotPemIsRefused() throws Exception {
        Files.writeString(certificate, "not a certificate\n");
        reload.checkNow();
        assertThat(loaded).isEmpty();
        assertThat(status().refused()).isEqualTo("not_pem");
    }

    @Test
    void aCertificateForAnotherNameIsRefusedForTheAgentName() throws Exception {
        try (TestMaterial other = TestMaterial.create().withTls("other.classguard.test")) {
            Files.copy(other.serverCertificate(), certificate, StandardCopyOption.REPLACE_EXISTING);
            replaceKey(other.serverKey());
            reload.checkNow();
        }
        assertThat(loaded).isEmpty();
        assertThat(status().refused()).isEqualTo("name_mismatch");
    }

    @Test
    void aKeyFileReadableByOthersIsRefused() throws Exception {
        Files.copy(second.serverCertificate(), certificate, StandardCopyOption.REPLACE_EXISTING);
        replaceKey(second.serverKey());
        Files.setPosixFilePermissions(key, PosixFilePermissions.fromString("rw-r--r--"));
        reload.checkNow();
        assertThat(loaded).isEmpty();
        assertThat(status().refused()).isEqualTo("key_file_unsafe");
    }

    @Test
    void anExpiredCertificateIsRefused() throws Exception {
        TlsCertificateReload later = TlsCertificateReload.forTest(new SecretFilePolicy(),
                Clock.fixed(Instant.now().plusSeconds(3 * 86_400), ZoneOffset.UTC));
        List<String> calls = new ArrayList<>();
        later.watch("agent", certificate, key, "classguard.agent.private-key-file", AGENT, (c, k) -> calls.add(c));
        later.checkNow();
        assertThat(calls).isEmpty();
        assertThat(later.status().get(0).refused()).isEqualTo("expired");
        later.close();
    }

    @Test
    void aFailedLoadIsReportedAndTheEarlierPairStays() throws Exception {
        TlsCertificateReload failing = TlsCertificateReload.forTest(new SecretFilePolicy(), Clock.systemUTC());
        failing.watch("agent", certificate, key, "classguard.agent.private-key-file", AGENT, (c, k) -> {
            throw new IllegalStateException("no connector");
        });
        failing.markStartingPairs();
        Instant validUntil = failing.status().get(0).validUntil();
        Files.copy(second.serverCertificate(), certificate, StandardCopyOption.REPLACE_EXISTING);
        replaceKey(second.serverKey());
        failing.checkNow();
        assertThat(failing.status().get(0).refused()).isEqualTo("load_failed");
        assertThat(failing.status().get(0).validUntil()).isEqualTo(validUntil);
        failing.close();
    }

    @Test
    void theConsoleLoaderReplacesTheBundleWithTheNewCertificateAndBothProtocols() throws Exception {
        DefaultSslBundleRegistry registry = new DefaultSslBundleRegistry();
        registry.registerBundle(ClassGuardConfiguration.SSL_BUNDLE, SslBundle.of(new PemSslStoreBundle(
                PemSslStoreDetails.forCertificates(Files.readString(first.serverCertificate()))
                        .withPrivateKey(Files.readString(first.serverKey())), null)));
        List<SslBundle> updates = new ArrayList<>();
        registry.addBundleUpdateHandler(ClassGuardConfiguration.SSL_BUNDLE, updates::add);
        TlsCertificateReload.consoleLoader(registry, registry).load(Files.readString(second.serverCertificate()),
                Files.readString(second.serverKey()));
        assertThat(updates).hasSize(1);
        SslBundle next = updates.get(0);
        java.security.KeyStore store = next.getStores().getKeyStore();
        java.security.cert.Certificate served = store.getCertificate(store.aliases().nextElement());
        java.security.cert.Certificate wanted = java.security.cert.CertificateFactory.getInstance("X.509")
                .generateCertificate(Files.newInputStream(second.serverCertificate()));
        assertThat(served).isEqualTo(wanted);
        assertThat(next.getOptions().getEnabledProtocols()).containsExactly("TLSv1.3", "TLSv1.2");
    }
}
