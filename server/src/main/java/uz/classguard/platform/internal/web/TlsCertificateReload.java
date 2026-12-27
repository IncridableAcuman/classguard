package uz.classguard.platform.internal.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.AbstractHttp11Protocol;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslBundleRegistry;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.boot.ssl.SslOptions;
import org.springframework.boot.ssl.pem.PemContent;
import org.springframework.boot.ssl.pem.PemSslStoreBundle;
import org.springframework.boot.ssl.pem.PemSslStoreDetails;
import uz.classguard.platform.api.TlsCertificates;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;
import uz.classguard.platform.internal.config.ConfigurationValidator;
import uz.classguard.platform.internal.secret.SecretFileException;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * Map 13.14 (D-255): loads a changed TLS certificate and key while the server runs. Every minute the files of the
 * console name and of the agent name are read; when their content differs from the pair in use, the new pair is
 * checked first: the key file passes the secret-file rules, both files are PEM, the key belongs to the first
 * certificate, the certificate is valid now, and the agent certificate names the agent name. Only then is it loaded:
 * the console name through Spring's SSL bundle (the same protocols TLS 1.3 and 1.2), the agent name through Tomcat's
 * reload of its host configuration on every connector that has it. A refused pair is logged with its reason code
 * once, never with file content, and the earlier pair keeps serving. Connections already open keep their session.
 */
public final class TlsCertificateReload implements TlsCertificates, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(TlsCertificateReload.class);
    static final String[] PROTOCOLS = AgentTlsConfiguration.PROTOCOLS.split(",");

    /** How a checked pair is put in use. */
    interface Loader {
        void load(String certificatePem, String keyPem) throws Exception;
    }

    private static final class Watched {
        final String name;
        final Path certificate;
        final Path key;
        final String keySetting;
        final String serverName;
        final Loader loader;
        byte[] inUse;
        byte[] lastRefused;
        Instant validUntil;
        Instant loadedAt;
        String refused;
        Instant refusedAt;

        Watched(String name, Path certificate, Path key, String keySetting, String serverName, Loader loader) {
            this.name = name;
            this.certificate = certificate;
            this.key = key;
            this.keySetting = keySetting;
            this.serverName = serverName;
            this.loader = loader;
        }
    }

    /** A refused pair, with its reason code. */
    static final class Refusal extends Exception {
        private static final long serialVersionUID = 1L;
        final transient String code;

        Refusal(String code) {
            super(code, null, false, false);
            this.code = code;
        }
    }

    private final List<Watched> watched = new ArrayList<>();
    private final SecretFilePolicy secretFiles;
    private final Clock clock;
    private final ScheduledExecutorService runner;

    private TlsCertificateReload(SecretFilePolicy secretFiles, Clock clock) {
        this.secretFiles = secretFiles;
        this.clock = clock;
        this.runner = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-tls-reload");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Watches the server's TLS files; {@code connectors} gives the running connectors once the web server has
     * started (the agent name is reloaded on each that has it).
     */
    static TlsCertificateReload start(ClassGuardConfiguration configuration, SslBundles bundles,
            SslBundleRegistry registry, java.util.function.Supplier<Collection<Connector>> connectors,
            SecretFilePolicy secretFiles, Clock clock) {
        TlsCertificateReload reload = new TlsCertificateReload(secretFiles, clock);
        reload.watch("console", configuration.tlsCertificateFile(), configuration.tlsPrivateKeyFile(),
                ConfigurationValidator.TLS_PRIVATE_KEY_FILE, null, consoleLoader(bundles, registry));
        ClassGuardConfiguration.AgentName agent = configuration.agent();
        if (agent != null) {
            reload.watch("agent", agent.certificateFile(), agent.privateKeyFile(),
                    ConfigurationValidator.AGENT_PRIVATE_KEY_FILE, agent.serverName(),
                    agentLoader(agent.serverName(), connectors));
        }
        reload.markStartingPairs();
        reload.runner.scheduleWithFixedDelay(reload::checkSafely, 1, 1, TimeUnit.MINUTES);
        return reload;
    }

    /** The console name: a new SSL bundle with the checked content; Spring Boot hands it to Tomcat. */
    static Loader consoleLoader(SslBundles bundles, SslBundleRegistry registry) {
        return (certificate, key) -> {
            SslBundle current = bundles.getBundle(ClassGuardConfiguration.SSL_BUNDLE);
            SslBundle next = SslBundle.of(
                    new PemSslStoreBundle(PemSslStoreDetails.forCertificates(certificate).withPrivateKey(key), null),
                    current.getKey(), SslOptions.of(null, PROTOCOLS), current.getProtocol());
            next.createSslContext();
            registry.updateBundle(ClassGuardConfiguration.SSL_BUNDLE, next);
        };
    }

    /** The agent name: Tomcat reads its files again on every connector that has the name. */
    static Loader agentLoader(String serverName, java.util.function.Supplier<Collection<Connector>> connectors) {
        return (certificate, key) -> {
            int reloaded = 0;
            for (Connector connector : connectors.get()) {
                if (connector.getProtocolHandler() instanceof AbstractHttp11Protocol<?> protocol
                        && Arrays.stream(protocol.findSslHostConfigs())
                                .anyMatch(h -> serverName.equals(h.getHostName()))) {
                    protocol.reloadSslHostConfig(serverName);
                    reloaded++;
                }
            }
            if (reloaded == 0) {
                throw new IllegalStateException("no connector has the agent name");
            }
        };
    }

    /** For tests: no thread, files checked only by {@link #checkNow()}. */
    static TlsCertificateReload forTest(SecretFilePolicy secretFiles, Clock clock) {
        TlsCertificateReload reload = new TlsCertificateReload(secretFiles, clock);
        reload.runner.shutdownNow();
        return reload;
    }

    void watch(String name, Path certificate, Path key, String keySetting, String serverName, Loader loader) {
        watched.add(new Watched(name, certificate, key, keySetting, serverName, loader));
    }

    /** The pairs in place at the start are the ones the server was started with. */
    synchronized void markStartingPairs() {
        for (Watched w : watched) {
            try {
                Checked c = check(w);
                w.inUse = c.digest;
                w.validUntil = c.validUntil;
                w.loadedAt = clock.instant();
            } catch (Refusal e) {
                // The server started with them, so Spring or Tomcat accepted them; the next change is checked.
                w.loadedAt = clock.instant();
            }
        }
    }

    @Override
    public synchronized List<Status> status() {
        return watched.stream().map(w -> new Status(w.name, w.validUntil, w.loadedAt, w.refused, w.refusedAt))
                .toList();
    }

    @Override
    public void checkNow() {
        checkSafely();
    }

    private void checkSafely() {
        try {
            checkAll();
        } catch (RuntimeException e) {
            LOG.warn("TLS certificate check failed: {}", e.getClass().getSimpleName());
        }
    }

    synchronized void checkAll() {
        for (Watched w : watched) {
            byte[] digest;
            try {
                digest = digest(w);
            } catch (Refusal e) {
                refuse(w, null, e.code);
                continue;
            }
            if (Arrays.equals(digest, w.inUse) || Arrays.equals(digest, w.lastRefused)) {
                continue;
            }
            Checked checked;
            try {
                checked = check(w);
            } catch (Refusal e) {
                refuse(w, digest, e.code);
                continue;
            }
            try {
                w.loader.load(checked.certificatePem, checked.keyPem);
            } catch (Exception e) {
                LOG.warn("TLS certificate {}: loading failed: {}", w.name, e.getClass().getSimpleName());
                refuse(w, checked.digest, "load_failed");
                continue;
            }
            w.inUse = checked.digest;
            w.lastRefused = null;
            w.validUntil = checked.validUntil;
            w.loadedAt = clock.instant();
            w.refused = null;
            w.refusedAt = null;
            LOG.info("TLS certificate {} loaded while running, valid until {}", w.name, checked.validUntil);
        }
    }

    private void refuse(Watched w, byte[] digest, String code) {
        if (code.equals(w.refused) && (digest == null || Arrays.equals(digest, w.lastRefused))) {
            return;
        }
        w.lastRefused = digest;
        w.refused = code;
        w.refusedAt = clock.instant();
        LOG.warn("TLS certificate {}: the changed files were refused ({}); the earlier certificate stays in use",
                w.name, code);
    }

    private record Checked(byte[] digest, String certificatePem, String keyPem, Instant validUntil) {
    }

    private byte[] digest(Watched w) throws Refusal {
        Checked c = read(w);
        return c.digest;
    }

    private Checked read(Watched w) throws Refusal {
        try {
            secretFiles.check(w.keySetting, w.key.toString());
        } catch (SecretFileException e) {
            throw new Refusal("key_file_unsafe");
        }
        String certificate;
        String key;
        try {
            certificate = Files.readString(w.certificate, StandardCharsets.US_ASCII);
            key = Files.readString(w.key, StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new Refusal("unreadable");
        }
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(certificate.getBytes(StandardCharsets.US_ASCII));
            sha.update((byte) 0);
            sha.update(key.getBytes(StandardCharsets.US_ASCII));
            return new Checked(sha.digest(), certificate, key, null);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private Checked check(Watched w) throws Refusal {
        Checked read = read(w);
        List<X509Certificate> chain;
        PrivateKey privateKey;
        try {
            chain = PemContent.of(read.certificatePem).getCertificates();
            privateKey = PemContent.of(read.keyPem).getPrivateKey();
        } catch (RuntimeException e) {
            throw new Refusal("not_pem");
        }
        if (chain == null || chain.isEmpty() || privateKey == null) {
            throw new Refusal("not_pem");
        }
        X509Certificate leaf = chain.get(0);
        if (!belongTogether(privateKey, leaf.getPublicKey())) {
            throw new Refusal("key_mismatch");
        }
        try {
            leaf.checkValidity(Date.from(clock.instant()));
        } catch (CertificateExpiredException e) {
            throw new Refusal("expired");
        } catch (CertificateNotYetValidException e) {
            throw new Refusal("not_yet_valid");
        }
        if (w.serverName != null && !names(leaf, w.serverName)) {
            throw new Refusal("name_mismatch");
        }
        return new Checked(read.digest, read.certificatePem, read.keyPem, leaf.getNotAfter().toInstant());
    }

    /** Signs random bytes with the key and verifies them with the certificate's public key. */
    static boolean belongTogether(PrivateKey privateKey, PublicKey publicKey) {
        String algorithm = switch (privateKey.getAlgorithm()) {
            case "EC" -> "SHA256withECDSA";
            case "RSA" -> "SHA256withRSA";
            case "Ed25519", "EdDSA" -> "Ed25519";
            default -> null;
        };
        if (algorithm == null || !privateKey.getAlgorithm().equals(publicKey.getAlgorithm())
                && !(algorithm.equals("Ed25519") && publicKey.getAlgorithm().startsWith("Ed"))) {
            return false;
        }
        try {
            byte[] data = new byte[32];
            new SecureRandom().nextBytes(data);
            Signature signer = Signature.getInstance(algorithm);
            signer.initSign(privateKey);
            signer.update(data);
            byte[] signature = signer.sign();
            Signature verifier = Signature.getInstance(algorithm);
            verifier.initVerify(publicKey);
            verifier.update(data);
            return verifier.verify(signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    /** Whether a DNS name of the certificate covers the server name (one leading wildcard label allowed). */
    static boolean names(X509Certificate certificate, String serverName) {
        String wanted = serverName.toLowerCase(Locale.ROOT);
        try {
            Collection<List<?>> alternatives = certificate.getSubjectAlternativeNames();
            if (alternatives == null) {
                return false;
            }
            for (List<?> entry : alternatives) {
                if (entry.size() == 2 && Integer.valueOf(2).equals(entry.get(0))
                        && entry.get(1) instanceof String dns) {
                    String name = dns.toLowerCase(Locale.ROOT);
                    if (name.equals(wanted) || name.startsWith("*.") && wanted.indexOf('.') > 0
                            && wanted.substring(wanted.indexOf('.')).equals(name.substring(1))) {
                        return true;
                    }
                }
            }
            return false;
        } catch (CertificateParsingException e) {
            return false;
        }
    }

    @Override
    public void close() {
        runner.shutdownNow();
    }
}
