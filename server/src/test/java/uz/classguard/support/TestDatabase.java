package uz.classguard.support;

import com.github.dockerjava.api.model.Ulimit;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.ExecConfig;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;

/**
 * A temporary PostgreSQL instance for tests (P3-5 A), started like the local database: the same image digest,
 * the same start file (database/postgres/entrypoint.sh), the same sign-in rules (pg_hba.conf, TLS only) and the
 * same setup (database/setup/roles.sql). Secrets are fake, random, and given as files, never as environment
 * values. Bound to 127.0.0.1 only. The test process needs Docker; the server never does (P3-15).
 *
 * <p>Without Docker: the system property {@value NativeCluster#PROPERTY} makes every instance a throwaway native
 * PostgreSQL cluster with the same sign-in rules and setup ({@link NativeCluster}). Only {@link #exec} and
 * {@link #container()} need the container; a test that uses them is then skipped (aborted), never passed.
 */
public final class TestDatabase implements AutoCloseable {

    /** Same digest as database/compose.yaml. */
    public static final String IMAGE =
            "postgres:18.7@sha256:5bf055c7e002b432aea71501b03b09c53097f68e4456a87529efb48637fae579";
    public static final String APP_ROLE = "classguard_app";
    public static final String MIGRATION_ROLE = "classguard_migration";
    public static final String LABEL = "classguard.test";

    private static final Path DATABASE_DIR = Path.of("..", "database").toAbsolutePath().normalize();
    private static TestDatabase shared;

    private final TestMaterial tls;
    private final GenericContainer<?> container;
    private final Path nativeBin;
    private NativeCluster cluster;
    private final int port;

    private TestDatabase(String serverName) {
        this.tls = TestMaterial.create().withTls(serverName);
        this.port = freePort();
        this.nativeBin = NativeCluster.configured();
        if (nativeBin != null) {
            this.container = null;
            return;
        }
        String adminSecret = "fake-" + UUID.randomUUID() + UUID.randomUUID();
        @SuppressWarnings("resource")
        GenericContainer<?> c = new GenericContainer<>(DockerImageName.parse(IMAGE))
                .withLabel(LABEL, "part3")
                .withCopyToContainer(Transferable.of(read(DATABASE_DIR.resolve("postgres/entrypoint.sh")), 0755),
                        "/etc/classguard/entrypoint.sh")
                .withCopyToContainer(Transferable.of(read(DATABASE_DIR.resolve("postgres/pg_hba.conf")), 0644),
                        "/etc/classguard/pg_hba.conf")
                .withCopyToContainer(Transferable.of(adminSecret.getBytes(StandardCharsets.UTF_8), 0600),
                        "/run/secrets/postgres_admin")
                .withCopyToContainer(Transferable.of(readFile(tls.serverCertificate()), 0644),
                        "/run/secrets/postgres_tls_cert")
                .withCopyToContainer(Transferable.of(readFile(tls.serverKey()), 0600),
                        "/run/secrets/postgres_tls_key")
                .withCreateContainerCmdModifier(cmd -> {
                    cmd.withEntrypoint("/bin/sh", "/etc/classguard/entrypoint.sh");
                    cmd.getHostConfig().withMemory(1024L * 1024 * 1024).withSecurityOpts(List.of("no-new-privileges:true"))
                            .withCapDrop(com.github.dockerjava.api.model.Capability.ALL)
                            .withCapAdd(com.github.dockerjava.api.model.Capability.CHOWN,
                                    com.github.dockerjava.api.model.Capability.DAC_OVERRIDE,
                                    com.github.dockerjava.api.model.Capability.FOWNER,
                                    com.github.dockerjava.api.model.Capability.SETGID,
                                    com.github.dockerjava.api.model.Capability.SETUID)
                            .withUlimits(List.of(new Ulimit("nofile", 4096L, 4096L)));
                })
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2)
                        .withStartupTimeout(Duration.ofMinutes(3)));
        c.setPortBindings(List.of("127.0.0.1:" + port + ":5432"));
        this.container = c;
    }

    /**
     * One instance for the whole test run, set up with roles.sql and migrated by the migration program of this
     * build (part 4), so that the server may start on it; removed when the JVM ends.
     */
    public static synchronized TestDatabase shared() {
        if (shared == null) {
            TestDatabase database = new TestDatabase("localhost");
            database.start();
            database.setup();
            database.migrate();
            Runtime.getRuntime().addShutdownHook(new Thread(database::close));
            shared = database;
        }
        return shared;
    }

    /** A new instance of its own, set up and migrated; the caller closes it. The certificate names {@code serverName}. */
    public static TestDatabase dedicated(String serverName) {
        TestDatabase database = dedicatedWithoutMigration(serverName);
        database.migrate();
        return database;
    }

    /** A new instance of its own, set up with roles.sql but not migrated (for the tests of the migration program). */
    public static TestDatabase dedicatedWithoutMigration(String serverName) {
        TestDatabase database = new TestDatabase(serverName);
        database.start();
        database.setup();
        return database;
    }

    private void start() {
        if (nativeBin != null) {
            cluster = NativeCluster.started(nativeBin, port, tls.serverCertificate(), tls.serverKey(),
                    DATABASE_DIR.resolve("postgres/pg_hba.conf"));
            return;
        }
        container.start();
    }

    /** True when this instance is a native cluster (no container). */
    public boolean isNative() {
        return cluster != null;
    }

    private void requireContainer(String what) {
        if (cluster != null) {
            throw new org.opentest4j.TestAbortedException(what + " needs the PostgreSQL container; skipped with "
                    + NativeCluster.PROPERTY);
        }
    }

    /** Runs database/setup/roles.sql as the administrator, through a file inside the container. */
    public void setup() {
        runFile(read(DATABASE_DIR.resolve("setup/roles.sql")), "classguard");
    }

    /** Sets the password of the application role from a secret file, as a SCRAM verifier (P3-6 P-A). */
    public void setApplicationPassword(Path secretFile) {
        setPassword(APP_ROLE, secretFile);
    }

    /** Sets the password of the migration role from a secret file, as a SCRAM verifier (P3-6 P-A). */
    public void setMigrationPassword(Path secretFile) {
        setPassword(MIGRATION_ROLE, secretFile);
    }

    /** Arguments of the retention program for this instance, with a new fake password in a private file. */
    public List<String> retentionArguments(TestMaterial material) {
        Path secret = material.secretFile("retention-db-" + UUID.randomUUID());
        setPassword("classguard_retention", secret);
        return List.of("--classguard.retention.url=" + url(),
                "--classguard.retention.username=classguard_retention",
                "--classguard.retention.password-file=" + secret,
                "--classguard.retention.ca-certificate-file=" + caCertificate());
    }

    /** Connection arguments of the operator setup command (D-246), with a new fake password in a private file. */
    public List<String> operatorSetupArguments(TestMaterial material) {
        Path secret = material.secretFile("operator-setup-db-" + UUID.randomUUID());
        setPassword("classguard_operator_setup", secret);
        return List.of("--classguard.operator-setup.url=" + url(),
                "--classguard.operator-setup.username=classguard_operator_setup",
                "--classguard.operator-setup.password-file=" + secret,
                "--classguard.operator-setup.ca-certificate-file=" + caCertificate());
    }

    /** Arguments of the part maintenance program for this instance, with a new fake password in a private file. */
    public List<String> partitionArguments(TestMaterial material) {
        Path secret = material.secretFile("partition-db-" + UUID.randomUUID());
        setPassword("classguard_partition_maintenance", secret);
        return List.of("--classguard.partition.url=" + url(),
                "--classguard.partition.username=classguard_partition_maintenance",
                "--classguard.partition.password-file=" + secret,
                "--classguard.partition.ca-certificate-file=" + caCertificate());
    }

    private void setPassword(String role, Path secretFile) {
        String password = new String(readFile(secretFile), StandardCharsets.UTF_8).strip();
        runFile(("ALTER ROLE " + role + " PASSWORD '" + ScramVerifier.of(password) + "';\n")
                .getBytes(StandardCharsets.UTF_8), "postgres");
    }

    /**
     * Arguments of the migration program for this instance, with a new fake migration password (set in the
     * database) in a private file of {@code material}.
     */
    public List<String> migrationArguments(TestMaterial material) {
        Path secret = material.secretFile("migration-db-" + UUID.randomUUID());
        setMigrationPassword(secret);
        return List.of("--classguard.migration.url=" + url(),
                "--classguard.migration.username=" + MIGRATION_ROLE,
                "--classguard.migration.password-file=" + secret,
                "--classguard.migration.ca-certificate-file=" + caCertificate());
    }

    /** Applies the change files with the migration program of this build, as its own account (part 4). */
    public void migrate() {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        java.io.ByteArrayOutputStream err = new java.io.ByteArrayOutputStream();
        int code = uz.classguard.migration.MigrationProgram.run(migrationArguments(tls).toArray(String[]::new),
                new java.io.PrintStream(out, true, StandardCharsets.UTF_8),
                new java.io.PrintStream(err, true, StandardCharsets.UTF_8));
        if (code != 0) {
            throw new IllegalStateException("migration failed (" + code + "): " + err.toString(StandardCharsets.UTF_8));
        }
    }

    /** Runs SQL as the administrator in the given database and returns the unaligned output. */
    public String admin(String database, String sql) {
        return runFile(sql.getBytes(StandardCharsets.UTF_8), database);
    }

    private String runFile(byte[] sql, String database) {
        if (cluster != null) {
            ExecResult result = cluster.psql(database, new String(sql, StandardCharsets.UTF_8));
            if (result.getExitCode() != 0) {
                throw new IllegalStateException("psql failed: " + result.getStderr());
            }
            return result.getStdout().strip();
        }
        String file = "/tmp/cg-" + UUID.randomUUID() + ".sql";
        container.copyFileToContainer(Transferable.of(sql, 0644), file);
        try {
            ExecResult result = exec("psql", "-X", "-q", "-A", "-t", "-v", "ON_ERROR_STOP=1", "-d", database,
                    "-f", file);
            if (result.getExitCode() != 0) {
                throw new IllegalStateException("psql failed: " + result.getStderr());
            }
            return result.getStdout().strip();
        } finally {
            exec("rm", "-f", file);
        }
    }

    /** Runs SQL as the administrator without stopping the test on an error; returns the raw result. */
    public ExecResult psql(String database, String sql) {
        if (cluster != null) {
            return cluster.psql(database, "\\set VERBOSITY verbose\n" + sql);
        }
        String file = "/tmp/cg-" + UUID.randomUUID() + ".sql";
        container.copyFileToContainer(Transferable.of(("\\set VERBOSITY verbose\n" + sql)
                .getBytes(StandardCharsets.UTF_8), 0644), file);
        try {
            return exec("psql", "-X", "-q", "-A", "-t", "-v", "ON_ERROR_STOP=1", "-d", database, "-f", file);
        } finally {
            exec("rm", "-f", file);
        }
    }

    /** Runs a command as the PostgreSQL user inside the container. */
    public ExecResult exec(String... command) {
        requireContainer("exec");
        try {
            return container.execInContainer(ExecConfig.builder().user("postgres").command(command).build());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    public String url() {
        return url("classguard");
    }

    public String url(String database) {
        return "jdbc:postgresql://127.0.0.1:" + port + "/" + database;
    }

    public int port() {
        return port;
    }

    public Path caCertificate() {
        return tls.caCertificate();
    }

    public String containerId() {
        requireContainer("containerId");
        return container.getContainerId();
    }

    public GenericContainer<?> container() {
        requireContainer("container");
        return container;
    }

    /** Stops the container (the data stays) and starts it again on the same port; natively: the cluster. */
    public void stopContainer() {
        if (cluster != null) {
            cluster.stop();
            return;
        }
        container.getDockerClient().stopContainerCmd(container.getContainerId()).withTimeout(10).exec();
    }

    public void startContainer() {
        if (cluster != null) {
            cluster.start();
            return;
        }
        container.getDockerClient().startContainerCmd(container.getContainerId()).exec();
    }

    @Override
    public void close() {
        if (cluster != null) {
            cluster.close();
        } else {
            container.stop();
        }
        tls.close();
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] read(Path path) {
        return readFile(path);
    }

    private static byte[] readFile(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
