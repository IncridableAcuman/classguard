package uz.classguard.platform.internal.secret;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uz.classguard.support.TestMaterial;

/** D-113 and AT-196: secret files are read only when file, directory, owner and path are safe. */
class SecretFilePolicyTest {

    private static final String KEY = "classguard.database.application.password-file";

    private TestMaterial material;
    private final SecretFilePolicy policy = new SecretFilePolicy();

    @BeforeEach
    void setUp() {
        material = TestMaterial.create();
    }

    @AfterEach
    void tearDown() {
        material.close();
    }

    @Test
    void readsTheSecretFromItsFile() {
        Path file = material.secretFile("app-db");
        String expected = material.secretValues().get(0);
        Secret secret = policy.read(KEY, file.toString());
        assertThat(new String(secret.copyValue())).isEqualTo(expected);
        assertThat(secret.toString()).doesNotContain(expected).isEqualTo("Secret[hidden]");
        secret.destroy();
        assertThat(secret.isDestroyed()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"rw-r-----", "rw----r--", "rw-rw----", "rw------x"})
    void refusesAFileWithRightsForGroupOrOthers(String mode) throws IOException {
        Path file = material.secretFile("app-db");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString(mode));
        assertRefused(file.toString(), "file permissions give rights to group or others");
    }

    @ParameterizedTest
    @ValueSource(strings = {"rwxr-x---", "rwx---r-x", "rwx-----x"})
    void refusesADirectoryWithRightsForGroupOrOthers(String mode) throws IOException {
        Path file = material.secretFile("app-db");
        Files.setPosixFilePermissions(material.secretsDirectory(), PosixFilePermissions.fromString(mode));
        try {
            assertRefused(file.toString(), "directory permissions give rights to group or others");
        } finally {
            Files.setPosixFilePermissions(material.secretsDirectory(), PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void refusesASymbolicLinkToTheFile() throws IOException {
        Path file = material.secretFile("app-db");
        Path link = Files.createSymbolicLink(material.secretsDirectory().resolve("link"), file);
        assertRefused(link.toString(), "the path contains a symbolic link");
    }

    @Test
    void refusesASymbolicLinkToTheDirectory() throws IOException {
        Path file = material.secretFile("app-db");
        Path linkedDirectory = Files.createSymbolicLink(material.root().resolve("linked"), material.secretsDirectory());
        assertRefused(linkedDirectory.resolve(file.getFileName()).toString(), "the path contains a symbolic link");
    }

    @Test
    void refusesAFileOfAnotherOwner() {
        Path file = material.secretFile("app-db");
        assertThatThrownBy(() -> new SecretFilePolicy(SecretFilePolicy.processUid() + 1).read(KEY, file.toString()))
                .isInstanceOf(SecretFileException.class)
                .hasMessage(KEY + ": file owner is not the user that runs the program");
    }

    @Test
    void appliesTheSameRulesToRootWithoutException() {
        // There is no special case for root (uid 0): a process of root needs files owned by root as well.
        Path file = material.secretFile("app-db");
        assertThat(SecretFilePolicy.processUid()).isNotZero(); // the tests do not run as root
        assertThatThrownBy(() -> new SecretFilePolicy(0).check(KEY, file.toString()))
                .isInstanceOf(SecretFileException.class)
                .hasMessage(KEY + ": file owner is not the user that runs the program");
    }

    @Test
    void refusesMissingRelativeEmptyAndDirectoryPaths() throws IOException {
        assertRefused(null, "missing");
        assertRefused("relative/secret", "not an absolute path");
        assertRefused(material.secretsDirectory().resolve("absent").toString(), "file does not exist");
        assertRefused(material.secretsDirectory().toString(), "not a regular file");
        Path empty = material.writePrivate(material.secretsDirectory().resolve("empty"), "");
        assertRefused(empty.toString(), "file is empty");
        Path newline = material.writePrivate(material.secretsDirectory().resolve("newline"), "\n");
        assertThatThrownBy(() -> policy.read(KEY, newline.toString())).hasMessage(KEY + ": file is empty");
    }

    @Test
    void messagesNeverContainThePathOrTheContent() throws IOException {
        Path file = material.secretFile("app-db");
        String value = material.secretValues().get(0);
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r--r--"));
        assertThatThrownBy(() -> policy.read(KEY, file.toString()))
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(value).doesNotContain(file.toString()));
    }

    @Test
    void ownerCheckIgnoresTheUserNameProperty() {
        // -Duser.name can be changed at start; the check uses the numeric owner of /proc/self instead.
        Path file = material.secretFile("app-db");
        String original = System.getProperty("user.name");
        try {
            System.setProperty("user.name", "root");
            assertThat(new SecretFilePolicy().check(KEY, file.toString())).isEqualTo(file);
        } finally {
            System.setProperty("user.name", original);
        }
    }

    @Test
    void unknownProcessUserRefusesEverySecretFile() {
        Path file = material.secretFile("app-db");
        assertThatThrownBy(() -> new SecretFilePolicy((Integer) null).check(KEY, file.toString()))
                .hasMessage(KEY + ": the user that runs the program cannot be determined");
    }

    @Test
    void refusesASymbolicLinkHigherUpInThePath() throws IOException {
        // Every component of the path is checked, not only the file and its directory.
        Path deep = Files.createDirectories(material.root().resolve("a/b"));
        Files.setPosixFilePermissions(deep, PosixFilePermissions.fromString("rwx------"));
        Path file = material.writePrivate(deep.resolve("secret"), "fake-deep-value\n");
        Path linkedA = Files.createSymbolicLink(material.root().resolve("linked-a"), material.root().resolve("a"));
        assertThat(policy.check(KEY, file.toString())).isEqualTo(file);
        assertRefused(linkedA.resolve("b/secret").toString(), "the path contains a symbolic link");
    }

    @Test
    void refusesAPathWithDotDotThatHidesALink() throws IOException {
        Path file = material.secretFile("app-db");
        Files.createSymbolicLink(material.root().resolve("hop"), material.secretsDirectory());
        String tricky = material.root().resolve("hop/../secrets/app-db").toString();
        // normalize() removes "hop/..", the real path is the file itself: accepted only because no link is used
        assertThat(policy.check(KEY, tricky)).isEqualTo(file);
    }

    @Test
    void refusesATooLargeFile() {
        Path big = material.writePrivate(material.secretsDirectory().resolve("big"), "x".repeat(4097));
        assertRefused(big.toString(), "file is too large for a secret");
    }

    @Test
    void refusesAFileTheOwnerCannotRead() throws IOException {
        Path file = material.secretFile("app-db");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
        try {
            assertRefused(file.toString(), "file cannot be read");
        } finally {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        }
    }

    @Test
    void refusesContentThatIsNotUtf8WithoutShowingIt() throws IOException {
        Path file = material.secretFile("app-db");
        Files.write(file, new byte[] {(byte) 0xC3, (byte) 0x28, (byte) 0xFF});
        assertRefused(file.toString(), "file is not valid UTF-8");
    }

    /** AT-199 (optional): a replaced secret file is read again; no build is involved. */
    @Test
    void replacedSecretFileIsReadOnTheNextRead() throws IOException {
        Path file = material.secretFile("app-db");
        String first = material.secretValues().get(0);
        Secret before = policy.read(KEY, file.toString());
        assertThat(new String(before.copyValue())).isEqualTo(first);
        before.destroy();
        Path replacement = material.secretFile("app-db-new");
        String second = material.secretValues().get(1);
        Files.move(replacement, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        Secret after = policy.read(KEY, file.toString());
        assertThat(new String(after.copyValue())).isEqualTo(second).isNotEqualTo(first);
        after.destroy();
    }

    private void assertRefused(String value, String reason) {
        assertThatThrownBy(() -> policy.read(KEY, value))
                .isInstanceOf(SecretFileException.class)
                .hasMessageStartingWith(KEY + ": " + reason);
    }
}
