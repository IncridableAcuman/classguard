package uz.classguard.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.internal.storage.StructureVersion;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/**
 * The packaged migration program (build/migration-dist, made by installMigration) as its own process, as it is
 * installed for the system user classguard-migrate (P3-11): own entry point, own libraries, no Spring, no web
 * server, no test library.
 */
class MigrationProgramProcessTest {

    private static final Path DIST = Path.of(System.getProperty("classguard.test.migration-dist", "build/migration-dist"));
    private static TestMaterial material;

    @BeforeAll
    static void create() {
        material = TestMaterial.create();
    }

    @AfterAll
    static void remove() {
        material.close();
    }

    record Run(int code, String out) {
    }

    private static Run run(List<String> arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(ProcessHandle.current().info().command().orElse("java"));
        command.add("-jar");
        command.add(DIST.resolve("classguard-migrate.jar").toString());
        command.addAll(arguments);
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        process.getOutputStream().close();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(3, TimeUnit.MINUTES)).isTrue();
        return new Run(process.exitValue(), out);
    }

    @Test
    void thePackagedProgramHasItsOwnEntryPointAndNoServerLibrary() throws IOException {
        try (JarFile jar = new JarFile(DIST.resolve("classguard-migrate.jar").toFile())) {
            assertThat(jar.getManifest().getMainAttributes().getValue("Main-Class"))
                    .isEqualTo("uz.classguard.migration.MigrationProgram");
            assertThat(jar.getEntry("db/changelog/changelog.xml")).isNotNull();
            assertThat(jar.getEntry("db/changelog/0001-structure-version.sql")).isNotNull();
            assertThat(jar.getEntry("db/changelog/0002-context-check.sql")).isNotNull();
            assertThat(jar.getEntry("migration-test/only-file-1.xml")).as("no test change log").isNull();
            assertThat(jar.stream().map(e -> e.getName()).filter(n -> n.startsWith("uz/classguard/"))
                    .filter(n -> n.endsWith(".class")))
                    .allMatch(n -> n.startsWith("uz/classguard/migration/")
                            || n.startsWith("uz/classguard/platform/internal/secret/")
                            || n.equals("uz/classguard/platform/internal/storage/StructureVersion.class")
                            || n.equals("uz/classguard/platform/internal/storage/TestMark.class"));
        }
        try (Stream<Path> libraries = Files.list(DIST.resolve("lib"))) {
            List<String> names = libraries.map(p -> p.getFileName().toString()).toList();
            assertThat(names).anyMatch(n -> n.startsWith("liquibase-core-"))
                    .anyMatch(n -> n.startsWith("postgresql-"))
                    .noneMatch(n -> n.startsWith("spring") || n.startsWith("tomcat") || n.startsWith("HikariCP")
                            || n.startsWith("testcontainers") || n.startsWith("docker-java"));
        }
    }

    @Test
    void refusesWithoutSettingsAndRunsAgainstTheMigratedDatabase() throws Exception {
        Run refused = run(List.of());
        assertThat(refused.code()).isEqualTo(MigrationException.CONFIGURATION);
        assertThat(refused.out()).contains("classguard.migration.url: missing");

        Run done = run(TestDatabase.shared().migrationArguments(material));
        assertThat(done.code()).as(done.out()).isZero();
        assertThat(done.out()).contains("migration: done; 0 change set(s) applied; structure version "
                + StructureVersion.EXPECTED);
        for (String secret : material.secretValues()) {
            assertThat(done.out() + refused.out()).doesNotContain(secret);
        }
    }
}
