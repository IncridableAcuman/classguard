package uz.classguard.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Material for one test run, in a new private temporary directory outside the repository (D-90, D-93):
 * fake random secrets and a new local test authority with a server certificate valid for one day.
 * Nothing is added to a trust store. {@link #close()} removes everything.
 */
public final class TestMaterial implements AutoCloseable {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path root;
    private final Path secrets;
    private final Map<String, String> secretValues = new LinkedHashMap<>();
    private Path caCertificate;
    private Path serverCertificate;
    private Path serverKey;

    private TestMaterial(Path root) throws IOException {
        this.root = root;
        this.secrets = Files.createDirectory(root.resolve("secrets"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
    }

    public static TestMaterial create() {
        try {
            Path root = Files.createTempDirectory("classguard-test-",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            return new TestMaterial(root);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path root() {
        return root;
    }

    public Path secretsDirectory() {
        return secrets;
    }

    /** Writes a fake random secret, mode 600, and returns its path. */
    public Path secretFile(String name) {
        String value = "fake-" + HexFormat.of().formatHex(randomBytes(24));
        secretValues.put(name, value);
        return writePrivate(secrets.resolve(name), value + "\n");
    }

    /** Writes the given content with mode 600. */
    public Path writePrivate(Path file, String content) {
        try {
            Files.deleteIfExists(file);
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            Files.writeString(file, content, StandardCharsets.UTF_8);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** All fake secret values written so far; used to search logs and messages for leaks. */
    public List<String> secretValues() {
        List<String> values = new ArrayList<>(secretValues.values());
        if (serverKey != null) {
            try (Stream<String> lines = Files.lines(serverKey)) {
                lines.filter(line -> !line.startsWith("-----")).forEach(values::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return values;
    }

    /** Creates a new test authority and a server certificate for localhost and 127.0.0.1 (openssl). */
    public TestMaterial withTls() {
        return withTls("localhost");
    }

    /**
     * Creates a new test authority and a server certificate. For {@code localhost} the certificate names
     * localhost and 127.0.0.1; for any other name only that name (used to prove the name check, part 3).
     */
    public TestMaterial withTls(String serverName) {
        String names = serverName.equals("localhost") ? "DNS:localhost,IP:127.0.0.1" : "DNS:" + serverName;
        Path tls = root.resolve("tls");
        try {
            Files.createDirectory(tls,
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            Path ext = tls.resolve("server.ext");
            Files.writeString(ext, "basicConstraints=CA:FALSE\nkeyUsage=critical,digitalSignature\n"
                    + "extendedKeyUsage=serverAuth\nsubjectAltName=" + names + "\n");
            run(tls, "openssl", "req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256", "-nodes",
                    "-keyout", "ca.key", "-out", "ca.crt", "-days", "1", "-subj", "/CN=ClassGuard local test CA",
                    "-addext", "basicConstraints=critical,CA:TRUE", "-addext", "keyUsage=critical,keyCertSign");
            run(tls, "openssl", "req", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256", "-nodes",
                    "-keyout", "server.key", "-out", "server.csr", "-subj", "/CN=" + serverName);
            run(tls, "openssl", "x509", "-req", "-in", "server.csr", "-CA", "ca.crt", "-CAkey", "ca.key",
                    "-CAcreateserial", "-out", "server.crt", "-days", "1", "-extfile", "server.ext");
            Files.delete(tls.resolve("ca.key")); // the test authority signs once; its key is not kept
            serverKey = tls.resolve("server.key");
            Files.setPosixFilePermissions(serverKey, PosixFilePermissions.fromString("rw-------"));
            caCertificate = tls.resolve("ca.crt");
            serverCertificate = tls.resolve("server.crt");
            return this;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path caCertificate() {
        return caCertificate;
    }

    public Path serverCertificate() {
        return serverCertificate;
    }

    public Path serverKey() {
        return serverKey;
    }

    /**
     * A complete valid configuration as command arguments (paths only, never secrets). Since part 3 the server
     * needs a database at the start: the arguments point to the shared test database, whose application role
     * gets the fake password of the new secret file.
     */
    public List<String> validArguments(int port) {
        return validArguments(port, TestDatabase.shared());
    }

    /**
     * A complete configuration that needs no Docker: the database address is given (for example a closed port
     * or a fake listener) and the HTTPS test authority stands in as the database authority.
     */
    public List<String> argumentsWithoutDatabase(int port, String databaseUrl) {
        Path app = secretFile("app-db");
        Path migration = secretFile("migration-db");
        return new ArrayList<>(List.of(
                "--classguard.server.port=" + port,
                "--classguard.tls.certificate-file=" + serverCertificate,
                "--classguard.tls.private-key-file=" + serverKey,
                "--classguard.database.application.url=" + databaseUrl,
                "--classguard.database.application.username=" + TestDatabase.APP_ROLE,
                "--classguard.database.application.password-file=" + app,
                "--classguard.database.migration.url=" + databaseUrl,
                "--classguard.database.migration.username=classguard_migration",
                "--classguard.database.migration.password-file=" + migration,
                "--classguard.database.ca-certificate-file=" + caCertificate));
    }

    public List<String> validArguments(int port, TestDatabase database) {
        Path app = secretFile("app-db");
        Path migration = secretFile("migration-db");
        database.setApplicationPassword(app);
        return new ArrayList<>(List.of(
                "--classguard.server.port=" + port,
                "--classguard.tls.certificate-file=" + serverCertificate,
                "--classguard.tls.private-key-file=" + serverKey,
                "--classguard.database.application.url=" + database.url(),
                "--classguard.database.application.username=" + TestDatabase.APP_ROLE,
                "--classguard.database.application.password-file=" + app,
                "--classguard.database.migration.url=" + database.url(),
                "--classguard.database.migration.username=classguard_migration",
                "--classguard.database.migration.password-file=" + migration,
                "--classguard.database.ca-certificate-file=" + database.caCertificate()));
    }

    private static void run(Path directory, String... command) throws IOException {
        Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IOException("openssl failed: " + command[1]);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    private static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    @Override
    public void close() {
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted((a, b) -> b.getNameCount() - a.getNameCount()).forEach(path -> {
                try {
                    Files.delete(path);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
