package uz.classguard.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.support.TestMaterial;

/**
 * Settings of the migration program (D-94). Includes the checks that moved here from the server (D-119): the
 * migration account is not the application account (AT-195) and the two accounts do not share one secret file,
 * also not through a hard link (AT-196). No database.
 */
class MigrationSettingsTest {

    private TestMaterial material;
    private Path password;
    private Path ca;

    @BeforeEach
    void create() throws Exception {
        material = TestMaterial.create();
        password = material.secretFile("migration-db");
        ca = Files.writeString(material.root().resolve("ca.crt"), "not read by the settings\n");
    }

    @AfterEach
    void remove() {
        material.close();
    }

    private List<String> valid() {
        return new ArrayList<>(List.of(
                "--classguard.migration.url=jdbc:postgresql://127.0.0.1:5442/classguard",
                "--classguard.migration.username=classguard_migration",
                "--classguard.migration.password-file=" + password,
                "--classguard.migration.ca-certificate-file=" + ca));
    }

    private static MigrationSettings parse(List<String> arguments) {
        return MigrationSettings.parse(arguments.toArray(String[]::new), new SecretFilePolicy());
    }

    private void assertRefused(List<String> arguments, String... reasons) {
        assertThatThrownBy(() -> parse(arguments))
                .isInstanceOfSatisfying(MigrationException.class, e -> {
                    assertThat(e.exitCode()).isEqualTo(MigrationException.CONFIGURATION);
                    assertThat(e.getMessage()).contains(reasons);
                    for (String secret : material.secretValues()) {
                        assertThat(e.getMessage()).doesNotContain(secret);
                    }
                });
    }

    @Test
    void acceptsValidSettings() {
        MigrationSettings settings = parse(valid());
        assertThat(settings.username()).isEqualTo("classguard_migration");
        assertThat(settings.passwordFile()).isEqualTo(password);
        assertThat(settings.toString()).doesNotContain(material.secretValues().getFirst());
    }

    @Test
    void listsEveryMissingSetting() {
        assertRefused(List.of(), "classguard.migration.url: missing", "classguard.migration.username: missing",
                "classguard.migration.password-file: missing", "classguard.migration.ca-certificate-file: missing");
    }

    @Test
    void refusesUnknownRepeatedAndMalformedArguments() {
        List<String> arguments = valid();
        arguments.add("--classguard.migration.password=fake-inline");
        arguments.add("--classguard.migration.username=other");
        arguments.add("plain");
        assertRefused(arguments, "classguard.migration.password: unknown setting",
                "classguard.migration.username: given more than once", "not of the form --key=value");
        assertThatThrownBy(() -> parse(arguments)).hasMessageNotContaining("fake-inline");
    }

    @Test
    void refusesADatabaseThatIsNotLoopbackOrAUrlWithParameters() {
        assertRefused(replace(valid(), "--classguard.migration.url=", "jdbc:postgresql://db.example.org:5432/classguard"),
                "classguard.migration.url: must be jdbc:postgresql://<loopback>");
        assertRefused(replace(valid(), "--classguard.migration.url=",
                "jdbc:postgresql://127.0.0.1:5442/classguard?sslmode=disable"), "must not contain parameters");
        assertRefused(replace(valid(), "--classguard.migration.url=",
                "jdbc:postgresql://127.0.0.1:5442/classguard?password=fake-x"), "must not contain parameters");
    }

    /** AT-195 (moved from the server, D-119): the migration account may not be the application account. */
    @Test
    void refusesTheApplicationAccountAsMigrationAccount() {
        assertRefused(replace(valid(), "--classguard.migration.username=", "classguard_app"),
                "classguard.migration.username: must differ from the application account");
        assertRefused(replace(valid(), "--classguard.migration.username=", "Robert'); DROP"),
                "classguard.migration.username: not a valid database account name");
    }

    /** AT-196 (moved from the server, D-119): one secret file per account, also not through a hard link. */
    @Test
    void refusesTheSecretFileOfTheApplicationAlsoThroughAHardLink() throws Exception {
        List<String> same = valid();
        same.add("--classguard.migration.application-password-file=" + password);
        assertRefused(same, "classguard.migration.password-file: must differ from "
                + "classguard.migration.application-password-file");

        Path link = material.secretsDirectory().resolve("application-db-link");
        Files.createLink(link, password);
        List<String> hardLink = valid();
        hardLink.add("--classguard.migration.application-password-file=" + link);
        assertRefused(hardLink, "must differ from classguard.migration.application-password-file");
    }

    @Test
    void refusesAnApplicationFileThatCannotBeExaminedAndAcceptsAnotherFile() {
        List<String> missing = valid();
        missing.add("--classguard.migration.application-password-file=/nonexistent/classguard/app-db");
        assertRefused(missing, "must differ from classguard.migration.application-password-file");

        List<String> other = valid();
        other.add("--classguard.migration.application-password-file=" + material.secretFile("application-db"));
        assertThat(parse(other).passwordFile()).isEqualTo(password);
    }

    /** D-105, D-113: the secret file rules of the server apply to the migration secret. */
    @Test
    void refusesASecretFileThatOthersCanRead() throws Exception {
        Files.setPosixFilePermissions(password, PosixFilePermissions.fromString("rw-r-----"));
        assertRefused(valid(), "classguard.migration.password-file: file permissions give rights to group or others");
        Files.setPosixFilePermissions(password, PosixFilePermissions.fromString("rw-------"));
        assertRefused(replace(valid(), "--classguard.migration.password-file=", "relative/file"),
                "classguard.migration.password-file: not an absolute path");
        assertThatThrownBy(() -> MigrationSettings.parse(valid().toArray(String[]::new),
                new SecretFilePolicy(Integer.MAX_VALUE - 1)))
                .hasMessageContaining("classguard.migration.password-file: file owner is not the user that runs");
    }

    private static List<String> replace(List<String> arguments, String prefix, String value) {
        List<String> result = new ArrayList<>(arguments);
        result.replaceAll(a -> a.startsWith(prefix) ? prefix + value : a);
        return result;
    }
}
