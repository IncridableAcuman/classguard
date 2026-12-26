package uz.classguard.support;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Device keys for tests, made with openssl the way an agent would (ADR-008): a P-256 key and a self-signed certificate.
 * Also the wrong kinds the trust manager must refuse: RSA, P-384, a certificate signed by an authority.
 */
public final class DeviceKeyMaterial {

    /** A key and its certificate chain (leaf first). */
    public record Key(PrivateKey privateKey, X509Certificate[] chain, Path keyFile, Path certificateFile) {

        public X509Certificate certificate() {
            return chain[0];
        }

        /** Base64 of the DER SubjectPublicKeyInfo, as the agent sends it. */
        public String publicKeyBase64() {
            return Base64.getEncoder().encodeToString(chain[0].getPublicKey().getEncoded());
        }

        /** A key store with this key, for a TLS client. */
        public KeyStore keyStore() {
            try {
                KeyStore store = KeyStore.getInstance("PKCS12");
                store.load(null, null);
                store.setKeyEntry("device", privateKey, new char[0], chain);
                return store;
            } catch (IOException | GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private final Path directory;
    private int counter;

    public DeviceKeyMaterial(Path directory) {
        this.directory = directory;
    }

    /** A new P-256 key with a self-signed certificate (the approved device key). */
    public Key p256() {
        return selfSigned("ec", "ec_paramgen_curve:P-256", "1");
    }

    public Key p384() {
        return selfSigned("ec", "ec_paramgen_curve:P-384", "1");
    }

    public Key rsa() {
        return selfSigned("rsa", "rsa_keygen_bits:2048", "1");
    }

    /** A P-256 key whose certificate is signed by a new authority; the chain has the leaf and the authority. */
    public Key p256SignedByAuthority() {
        String ca = "ca" + (++counter);
        run("openssl", "req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256", "-nodes",
                "-keyout", ca + ".key", "-out", ca + ".crt", "-days", "1", "-subj", "/CN=authority",
                "-addext", "basicConstraints=critical,CA:TRUE", "-addext", "keyUsage=critical,keyCertSign");
        String name = "k" + (++counter);
        run("openssl", "req", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256", "-nodes",
                "-keyout", name + ".key", "-out", name + ".csr", "-subj", "/CN=device");
        run("openssl", "x509", "-req", "-in", name + ".csr", "-CA", ca + ".crt", "-CAkey", ca + ".key",
                "-CAcreateserial", "-out", name + ".crt", "-days", "1");
        return load(name, List.of(name + ".crt", ca + ".crt"));
    }

    private Key selfSigned(String algorithm, String option, String days) {
        String name = "k" + (++counter);
        run("openssl", "req", "-x509", "-newkey", algorithm, "-pkeyopt", option, "-nodes", "-keyout", name + ".key",
                "-out", name + ".crt", "-days", days, "-subj", "/CN=device");
        return load(name, List.of(name + ".crt"));
    }

    private Key load(String name, List<String> certificates) {
        try {
            Path keyFile = directory.resolve(name + ".key");
            String pem = Files.readString(keyFile, StandardCharsets.US_ASCII);
            byte[] der = Base64.getMimeDecoder().decode(pem.replaceAll("-----[A-Z ]+-----", ""));
            PrivateKey key;
            try {
                key = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der));
            } catch (GeneralSecurityException e) {
                key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            }
            List<X509Certificate> chain = new ArrayList<>();
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            for (String c : certificates) {
                chain.add((X509Certificate) factory.generateCertificate(
                        new ByteArrayInputStream(Files.readAllBytes(directory.resolve(c)))));
            }
            return new Key(key, chain.toArray(X509Certificate[]::new), keyFile, directory.resolve(name + ".crt"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private void run(String... command) {
        try {
            Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IllegalStateException("openssl failed: " + String.join(" ", command));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
