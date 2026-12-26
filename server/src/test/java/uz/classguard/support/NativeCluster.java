package uz.classguard.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.testcontainers.containers.Container.ExecResult;

/**
 * A throwaway native PostgreSQL cluster for {@link TestDatabase} when Docker may not be used (the system property
 * {@value #PROPERTY} names the directory of the PostgreSQL programs, for example {@code /usr/lib/postgresql/18/bin}).
 * It mirrors the container of {@link TestDatabase}: the same sign-in rules (database/postgres/pg_hba.conf), TLS 1.3
 * only with the test authority's server certificate, SCRAM, bound to 127.0.0.1, database {@code classguard}, then
 * roles.sql. Differences, all on the test side: the administrator signs in over a private Unix socket with
 * {@code trust} instead of {@code peer} (the test process is not the OS user postgres), and the PostgreSQL version is
 * the installed one, not the image digest. Everything lives in a private temporary directory removed on close.
 */
final class NativeCluster {

    static final String PROPERTY = "classguard.test.native-postgres";

    private final Path bin;
    private final Path root;
    private final Path data;
    private final Path socket;
    private final Path log;
    private final int port;
    private final List<String> options;

    private NativeCluster(Path bin, Path root, int port, Path certificate, Path key, Path hbaSource) {
        this.bin = bin;
        this.root = root;
        this.data = root.resolve("data");
        this.socket = root.resolve("socket");
        this.log = root.resolve("postgres.log");
        this.port = port;
        try {
            Files.createDirectory(socket, PosixFilePermissions.asFileAttribute(
                    PosixFilePermissions.fromString("rwx------")));
            Path tls = Files.createDirectory(root.resolve("tls"), PosixFilePermissions.asFileAttribute(
                    PosixFilePermissions.fromString("rwx------")));
            Path serverCertificate = Files.copy(certificate, tls.resolve("server.crt"));
            Path serverKey = Files.copy(key, tls.resolve("server.key"));
            Files.setPosixFilePermissions(serverKey, PosixFilePermissions.fromString("rw-------"));
            Path hba = tls.resolve("pg_hba.conf");
            List<String> rules = new ArrayList<>();
            for (String line : Files.readAllLines(hbaSource, StandardCharsets.UTF_8)) {
                // The only change: the administrator over the private socket (see the class comment).
                rules.add(line.matches("^local\\s+all\\s+postgres\\s+peer\\s*$") ? "local all postgres trust" : line);
            }
            if (rules.stream().noneMatch(l -> l.equals("local all postgres trust"))) {
                throw new IllegalStateException("native PostgreSQL: pg_hba.conf has no administrator line to adapt");
            }
            Files.write(hba, rules, StandardCharsets.UTF_8);
            this.options = List.of("-c", "listen_addresses=127.0.0.1", "-p", Integer.toString(port), "-k",
                    socket.toString(), "-c", "hba_file=" + hba, "-c", "ssl=on", "-c",
                    "ssl_cert_file=" + serverCertificate, "-c", "ssl_key_file=" + serverKey, "-c",
                    "ssl_min_protocol_version=TLSv1.3", "-c", "password_encryption=scram-sha-256", "-c",
                    "log_min_error_statement=panic", "-c", "fsync=off");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The configured program directory, or {@code null} when tests use the container. */
    static Path configured() {
        String value = System.getProperty(PROPERTY, "").strip();
        return value.isEmpty() ? null : Path.of(value);
    }

    /** Creates and starts a cluster with database {@code classguard} (not yet set up with roles.sql). */
    static NativeCluster started(Path bin, int port, Path certificate, Path key, Path hbaSource) {
        try {
            Path root = Files.createTempDirectory("classguard-native-pg-",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            NativeCluster cluster = new NativeCluster(bin, root, port, certificate, key, hbaSource);
            cluster.run(true, bin.resolve("initdb").toString(), "-D", cluster.data.toString(), "-U", "postgres",
                    "-A", "reject", "-E", "UTF8", "--locale=en_US.UTF-8", "--no-sync");
            cluster.start();
            cluster.psql("postgres", "CREATE DATABASE classguard;");
            return cluster;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void start() {
        run(true, bin.resolve("pg_ctl").toString(), "-D", data.toString(), "-l", log.toString(), "-w", "-t", "60",
                "-o", String.join(" ", options), "start");
    }

    void stop() {
        run(false, bin.resolve("pg_ctl").toString(), "-D", data.toString(), "-w", "-m", "fast", "stop");
    }

    /** Runs SQL as the administrator; the result as {@code psql -A -t} gives it. */
    ExecResult psql(String database, String sql) {
        Path file = root.resolve("statement-" + System.nanoTime() + ".sql");
        try {
            Files.writeString(file, sql, StandardCharsets.UTF_8);
            return execResult(bin.resolve("psql").toString(), "-X", "-q", "-A", "-t", "-v", "ON_ERROR_STOP=1",
                    "-h", socket.toString(), "-p", Integer.toString(port), "-U", "postgres", "-d", database,
                    "-f", file.toString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                // removed with the directory on close
            }
        }
    }

    void close() {
        stop();
        try (Stream<Path> all = Files.walk(root)) {
            all.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void run(boolean required, String... command) {
        ExecResult result = execResult(command);
        if (required && result.getExitCode() != 0) {
            throw new IllegalStateException("native PostgreSQL: " + Path.of(command[0]).getFileName() + " failed ("
                    + result.getExitCode() + "): " + result.getStderr() + logTail());
        }
    }

    private String logTail() {
        try {
            List<String> lines = Files.exists(log) ? Files.readAllLines(log) : List.of();
            return " | log: " + String.join(" / ", lines.subList(Math.max(0, lines.size() - 5), lines.size()));
        } catch (IOException e) {
            return "";
        }
    }

    private static ExecResult execResult(String... command) {
        try {
            Process process = new ProcessBuilder(command).redirectInput(ProcessBuilder.Redirect.from(
                    Path.of("/dev/null").toFile())).start();
            // Both streams are small (statements of tests); read them in parallel so neither can block.
            java.util.concurrent.CompletableFuture<byte[]> err = java.util.concurrent.CompletableFuture.supplyAsync(
                    () -> readAll(process.getErrorStream()));
            byte[] out = readAll(process.getInputStream());
            if (!process.waitFor(5, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new IllegalStateException("native PostgreSQL: " + command[0] + " did not end");
            }
            return result(process.exitValue(), new String(out, StandardCharsets.UTF_8),
                    new String(err.join(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static byte[] readAll(java.io.InputStream in) {
        try (in) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Testcontainers' result type, so that callers of {@link TestDatabase#psql} stay the same in both modes. */
    private static ExecResult result(int code, String out, String err) {
        try {
            java.lang.reflect.Constructor<ExecResult> constructor = ExecResult.class.getDeclaredConstructor(int.class,
                    String.class, String.class);
            constructor.setAccessible(true);
            return constructor.newInstance(code, out, err);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("native PostgreSQL: cannot build the result", e);
        }
    }
}
