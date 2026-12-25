package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.internal.config.ConfigurationException;
import uz.classguard.platform.internal.storage.DatabaseStartupException;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * Part 3: the server starts only with a usable database, reached over TLS with a checked certificate and
 * name, and the application account (AT-200 a, AT-201, AT-202, AT-206). No secret appears in any output.
 */
@ExtendWith(OutputCaptureExtension.class)
class DatabaseStartupTest {

    private TestMaterial material;

    @BeforeEach
    void setUp() {
        material = TestMaterial.create().withTls();
    }

    @AfterEach
    void tearDown() {
        material.close();
    }

    @Test
    void startsWithTheDatabaseAndHasExactlyOneDataSourceAndTransactionManager(CapturedOutput output) {
        try (ConfigurableApplicationContext context = start(material.validArguments(0))) {
            assertThat(context.getBeansOfType(DataSource.class)).hasSize(1);
            assertThat(context.getBeansOfType(PlatformTransactionManager.class)).hasSize(1);
            assertThat(context.getBeansOfType(Storage.class)).hasSize(1);
            assertThat(context.getBean(Storage.class).<String>inPlatform(Access.READ_ONLY,
                    s -> s.queryOne("SELECT current_user AS u").orElseThrow().getString("u"))).isEqualTo("classguard_app");
            assertThat(context.getEnvironment().getProperty("spring.sql.init.mode")).isEqualTo("never");
            assertThat(context.getBeanNamesForType(JdbcClient.class)).hasSizeLessThanOrEqualTo(1);
            // Since part 4 the test class path holds Liquibase (the tests run the migration program); that it is
            // never on the server's run-time class path is checked by verifyRuntimeClasspath (K-13). Here: the
            // running server has no Liquibase object.
            assertThat(java.util.Arrays.stream(context.getBeanDefinitionNames()).map(context::getType)
                    .filter(java.util.Objects::nonNull).map(Class::getName))
                    .noneMatch(name -> name.startsWith("liquibase."));
            assertThat(classPresent("org.flywaydb.core.Flyway")).isFalse();
        }
        assertNoSecret(output);
    }

    /**
     * The server signs in only with the application account (P3-3, D-119); since part 4 the migration account can
     * sign in, but only the migration program uses it.
     */
    @Test
    void serverNeverSignsInWithTheMigrationAccount() {
        try (ConfigurableApplicationContext context = start(material.validArguments(0))) {
            assertThat(context.isRunning()).isTrue();
            String accounts = TestDatabase.shared().admin("classguard",
                    "SELECT string_agg(DISTINCT usename, ',') FROM pg_stat_activity"
                            + " WHERE application_name = 'classguard-server';");
            assertThat(accounts).isEqualTo("classguard_app");
            assertThat(TestDatabase.shared().admin("classguard",
                    "SELECT count(*) FROM pg_stat_activity WHERE usename = 'classguard_migration';")).isEqualTo("0");
        }
    }

    @Test
    void refusesToStartWithAWrongPassword(CapturedOutput output) throws IOException {
        List<String> arguments = material.validArguments(0);
        String app = value(arguments, "--classguard.database.application.password-file=");
        material.writePrivate(java.nio.file.Path.of(app), "fake-wrong-" + System.nanoTime() + "\n");
        assertRefusedWith(arguments, "SQLSTATE 28P01");
        assertNoSecret(output);
        assertThat(output.getAll()).doesNotContain(Files.readString(java.nio.file.Path.of(app)).strip());
    }

    @Test
    void refusesToStartWithAnUnknownAccountOrDatabase(CapturedOutput output) {
        List<String> arguments = replace(material.validArguments(0), "--classguard.database.application.username=",
                "nobody");
        assertRefusedWith(arguments, "SQLSTATE 28000");
        arguments = replace(material.validArguments(0), "--classguard.database.application.url=",
                TestDatabase.shared().url("missing_db"));
        assertRefusedWith(arguments, "SQLSTATE 28000"); // no sign-in rule for another database
        assertNoSecret(output);
    }

    @Test
    void refusesToStartWhenNothingListensOnThePort() throws IOException {
        int closed;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closed = socket.getLocalPort();
        }
        long started = System.nanoTime();
        assertRefusedWith(material.argumentsWithoutDatabase(0,
                "jdbc:postgresql://127.0.0.1:" + closed + "/classguard"), "SQLSTATE 08001");
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(10));
    }

    @Test
    void refusesToStartWhenTheServerDoesNotAnswer() throws Exception {
        try (FakeServer silent = new FakeServer(FakeServer.Mode.SILENT)) {
            long started = System.nanoTime();
            assertRefusedWith(silent.arguments(material), "database: cannot connect");
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(20));
        }
    }

    /** AT-206 (proposed): a fake server without TLS gets nothing beyond the TLS request; no password. */
    @Test
    void fakeServerWithoutTlsReceivesNoCredential(CapturedOutput output) throws Exception {
        try (FakeServer fake = new FakeServer(FakeServer.Mode.NO_TLS)) {
            assertRefusedWith(fake.arguments(material), "database: cannot connect");
            assertThat(fake.bytesReceived.get()).as("only the 8-byte TLS request").isEqualTo(8);
        }
        assertNoSecret(output);
    }

    /** AT-206 (proposed): a server whose certificate comes from another authority is refused. */
    @Test
    void refusesAServerWithACertificateOfAnotherAuthority() {
        List<String> arguments = replace(material.validArguments(0), "--classguard.database.ca-certificate-file=",
                material.caCertificate().toString()); // the HTTPS test authority, not the database one
        assertRefusedWith(arguments, "database: cannot connect");
    }

    /** AT-206 (proposed): a certificate of the right authority but for another name is refused. */
    @Test
    void refusesAServerWhoseCertificateNamesAnotherHost() {
        try (TestDatabase other = TestDatabase.dedicatedWithoutMigration("db.invalid")) {
            assertRefusedWith(material.validArguments(0, other), "database: cannot connect");
        }
    }

    /**
     * Part 4 (D-94): the server starts only on the structure version of its own build. It refuses a database that
     * was never migrated, an older and a newer version, and starts once the migration program has run.
     */
    @Test
    void refusesToStartUnlessTheStructureVersionIsTheExpectedOne(CapturedOutput output) {
        try (TestDatabase other = TestDatabase.dedicatedWithoutMigration("localhost")) {
            List<String> arguments = material.validArguments(0, other);
            assertRefusedWith(arguments, "database: no structure version found");
            other.migrate();
            other.admin("classguard", "UPDATE app.structure_version SET version = "
                    + (StructureVersion.EXPECTED - 1) + ";");
            assertRefusedWith(arguments, "is older than " + StructureVersion.EXPECTED);
            other.admin("classguard", "UPDATE app.structure_version SET version = "
                    + (StructureVersion.EXPECTED + 1) + ";");
            assertRefusedWith(arguments, "is newer than " + StructureVersion.EXPECTED);
            other.admin("classguard", "UPDATE app.structure_version SET version = " + StructureVersion.EXPECTED + ";");
            try (ConfigurableApplicationContext context = start(arguments)) {
                assertThat(context.isRunning()).isTrue();
            }
        }
        assertNoSecret(output);
    }

    /** AT-004: the normal server and the normal migration program refuse a database with the test mark. */
    @Test
    void refusesADatabaseWithTheTestMark(CapturedOutput output) {
        try (TestDatabase other = TestDatabase.dedicated("localhost")) {
            List<String> arguments = material.validArguments(0, other);
            try (ConfigurableApplicationContext context = start(arguments)) {
                assertThat(context.isRunning()).as("no mark: starts").isTrue();
            }
            other.admin("classguard", java.nio.file.Files.exists(java.nio.file.Path.of("../database/setup/test-mark.sql"))
                    ? readTestMarkScript() : "INSERT INTO mark.test_mark DEFAULT VALUES;");
            assertRefusedWith(arguments, "this database has the test mark");
            assertThatThrownBy(other::migrate).hasMessageContaining("this database has the test mark");
            assertThat(other.psql("classguard", "SET ROLE classguard_app; DELETE FROM mark.test_mark;").getExitCode())
                    .as("no product account can remove the mark").isNotZero();
            assertThat(other.psql("classguard", "SET ROLE classguard_migration; DELETE FROM mark.test_mark;")
                    .getExitCode()).isNotZero();
        }
        assertNoSecret(output);
    }

    private static String readTestMarkScript() {
        try {
            return java.nio.file.Files.readString(java.nio.file.Path.of("../database/setup/test-mark.sql"));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Part 8: the key of failed sign-ins must have at least 32 bytes; its value is never shown. */
    @Test
    void refusesAShortSignInFailureKey(CapturedOutput output) {
        java.nio.file.Path shortKey = material.writePrivate(material.secretsDirectory().resolve("short-key"), "too-short-key\n");
        List<String> arguments = replace(material.validArguments(0), "--classguard.sign-in.failure-key-file=",
                shortKey.toString());
        assertThatThrownBy(() -> start(arguments).close())
                .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                        .hasMessageContaining("classguard.sign-in.failure-key-file: the key must have at least 32 bytes"));
        assertThat(output.getAll()).doesNotContain("too-short-key");
    }

    @Test
    void refusesADatabaseHostThatIsNotLoopback() {
        assertThatThrownBy(() -> start(material.argumentsWithoutDatabase(0,
                "jdbc:postgresql://db.example.org:5432/classguard")).close())
                .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                        .hasMessageContaining("classguard.database.application.url: the database host must be a loopback"));
    }

    @Test
    void refusesAMissingDatabaseAuthority() {
        List<String> arguments = material.argumentsWithoutDatabase(0, "jdbc:postgresql://127.0.0.1:1/classguard");
        arguments.removeIf(a -> a.startsWith("--classguard.database.ca-certificate-file="));
        assertThatThrownBy(() -> start(arguments).close())
                .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                        .hasMessageContaining("classguard.database.ca-certificate-file: missing"));
    }

    @Test
    void refusesSpringBootDatabaseSettings() {
        for (String setting : List.of("--spring.datasource.url=jdbc:postgresql://127.0.0.1:1/x",
                "--spring.sql.init.mode=always", "--spring.liquibase.enabled=true",
                "--spring.datasource.hikari.maximumPoolSize=50")) {
            List<String> arguments = material.argumentsWithoutDatabase(0, "jdbc:postgresql://127.0.0.1:1/classguard");
            arguments.add(setting);
            assertThatThrownBy(() -> start(arguments).close())
                    .satisfies(e -> assertThat(rootOf(e)).isInstanceOf(ConfigurationException.class)
                            .hasMessageContaining("Spring Boot database settings are not used"));
        }
    }

    private void assertRefusedWith(List<String> arguments, String message) {
        assertThatThrownBy(() -> start(arguments).close())
                .satisfies(e -> {
                    Throwable refused = e;
                    while (refused != null && !(refused instanceof DatabaseStartupException)) {
                        refused = refused.getCause();
                    }
                    assertThat(refused).as("refused by the database check").isNotNull();
                    assertThat(refused.getMessage()).contains(message);
                });
    }

    private void assertNoSecret(CapturedOutput output) {
        for (String secret : material.secretValues()) {
            assertThat(output.getAll()).doesNotContain(secret);
        }
    }

    private static ConfigurableApplicationContext start(List<String> arguments) {
        return new SpringApplicationBuilder(ClassGuardApplication.class).run(arguments.toArray(String[]::new));
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    static List<String> replace(List<String> arguments, String prefix, String value) {
        List<String> changed = new ArrayList<>();
        for (String argument : arguments) {
            changed.add(argument.startsWith(prefix) ? prefix + value : argument);
        }
        return changed;
    }

    private static String value(List<String> arguments, String prefix) {
        return arguments.stream().filter(a -> a.startsWith(prefix)).findFirst().orElseThrow().substring(prefix.length());
    }

    private static Throwable rootOf(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root;
    }

    /** A local listener that plays a fake database: silent, or answering "no TLS" to the TLS request. */
    static final class FakeServer implements AutoCloseable {

        enum Mode { SILENT, NO_TLS }

        final AtomicInteger bytesReceived = new AtomicInteger();
        private final ServerSocket socket;
        private final Thread thread;

        FakeServer(Mode mode) throws IOException {
            socket = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
            thread = new Thread(() -> serve(mode), "fake-database");
            thread.setDaemon(true);
            thread.start();
        }

        List<String> arguments(TestMaterial material) {
            return material.argumentsWithoutDatabase(0,
                    "jdbc:postgresql://127.0.0.1:" + socket.getLocalPort() + "/classguard");
        }

        private void serve(Mode mode) {
            while (!socket.isClosed()) {
                try (Socket client = socket.accept()) {
                    client.setSoTimeout(15000);
                    InputStream in = client.getInputStream();
                    OutputStream out = client.getOutputStream();
                    byte[] buffer = new byte[8192];
                    if (mode == Mode.NO_TLS) {
                        int n = in.readNBytes(buffer, 0, 8);
                        bytesReceived.addAndGet(n);
                        out.write('N'); // "no TLS here; send your password in plain text"
                        out.flush();
                    }
                    int n;
                    while ((n = in.read(buffer)) > 0) {
                        bytesReceived.addAndGet(n);
                    }
                } catch (IOException e) {
                    // connection ended or listener closed
                }
            }
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

}
