package uz.classguard.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Device keys for tests, made with the JDK's keytool in a private directory (no key leaves the test material). Each
 * key store holds one private key with its certificate chain, password {@link #PASSWORD}.
 */
public final class DeviceKeys {

    public static final char[] PASSWORD = "changeit".toCharArray();

    /** Kinds of client key that the agent name must accept or refuse. */
    public enum Kind {
        /** One self-signed EC P-256 certificate: what an agent presents (accepted). */
        P256,
        /** Self-signed P-256 whose validity ended (accepted by TLS; the server's records decide, ADR-008). */
        P256_EXPIRED,
        /** Self-signed EC P-384 (refused). */
        P384,
        /** Self-signed RSA 2048 (refused). */
        RSA,
        /** A P-256 key with a chain signed by an authority (refused: exactly one certificate). */
        P256_CHAIN
    }

    private DeviceKeys() {
    }

    /** A PKCS#12 key store of this kind, in a new file under {@code directory}. */
    public static Path create(Path directory, Kind kind) {
        Path store = directory.resolve("device-" + UUID.randomUUID() + ".p12");
        switch (kind) {
            case P256 -> generate(store, "device", "-keyalg", "EC", "-groupname", "secp256r1", "-sigalg",
                    "SHA256withECDSA", "-validity", "1");
            case P256_EXPIRED -> generate(store, "device", "-keyalg", "EC", "-groupname", "secp256r1", "-sigalg",
                    "SHA256withECDSA", "-startdate", "-10d", "-validity", "1");
            case P384 -> generate(store, "device", "-keyalg", "EC", "-groupname", "secp384r1", "-sigalg",
                    "SHA384withECDSA", "-validity", "1");
            case RSA -> generate(store, "device", "-keyalg", "RSA", "-keysize", "2048", "-validity", "1");
            case P256_CHAIN -> {
                generate(store, "authority", "-keyalg", "EC", "-groupname", "secp256r1", "-validity", "1",
                        "-ext", "bc:c");
                generate(store, "device", "-keyalg", "EC", "-groupname", "secp256r1", "-validity", "1");
                Path request = directory.resolve("device-" + UUID.randomUUID() + ".csr");
                Path signed = directory.resolve("device-" + UUID.randomUUID() + ".crt");
                keytool("-certreq", "-alias", "device", "-keystore", store.toString(), "-storepass", "changeit",
                        "-file", request.toString());
                keytool("-gencert", "-alias", "authority", "-keystore", store.toString(), "-storepass", "changeit",
                        "-infile", request.toString(), "-outfile", signed.toString(), "-validity", "1");
                keytool("-importcert", "-alias", "device", "-keystore", store.toString(), "-storepass", "changeit",
                        "-file", signed.toString(), "-noprompt");
                // Only the device entry stays, so the client presents it with its chain of two.
                keytool("-delete", "-alias", "authority", "-keystore", store.toString(), "-storepass", "changeit");
            }
            default -> throw new IllegalArgumentException(kind.name());
        }
        return store;
    }

    public static KeyStore load(Path store) {
        try (InputStream in = Files.newInputStream(store)) {
            KeyStore keys = KeyStore.getInstance("PKCS12");
            keys.load(in, PASSWORD);
            return keys;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The DER SubjectPublicKeyInfo of the device key. */
    public static byte[] publicKey(Path store) {
        try {
            return ((X509Certificate) load(store).getCertificate("device")).getPublicKey().getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void generate(Path store, String alias, String... options) {
        List<String> command = new ArrayList<>(List.of("-genkeypair", "-alias", alias, "-dname", "CN=" + alias,
                "-keystore", store.toString(), "-storetype", "PKCS12", "-storepass", "changeit"));
        command.addAll(List.of(options));
        keytool(command.toArray(String[]::new));
    }

    private static void keytool(String... arguments) {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        command.addAll(List.of(arguments));
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes());
            if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IllegalStateException("keytool " + arguments[0] + " failed: " + output);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
