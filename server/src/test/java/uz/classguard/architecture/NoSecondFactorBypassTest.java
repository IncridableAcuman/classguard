package uz.classguard.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import org.junit.jupiter.api.Test;
import uz.classguard.identity.internal.signin.SignInCompletion;

/**
 * AT-004, build part (SECURITY_ARCHITECTURE §2.2, D-44, D-181): the normal program contains no code that completes a
 * sign-in without the second factor. Its only completion after the password is {@code SecondFactorRequired}, which
 * opens no session; the only class that writes the record of a successful sign-in is {@code SessionOpening}, and in
 * the normal program only {@code SecondFactorStep} calls it, after a correct second factor.
 */
class NoSecondFactorBypassTest {

    private static final JavaClasses SERVER = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    @Test
    void theOnlyCompletionOfTheNormalProgramNeedsTheSecondFactor() {
        List<String> completions = SERVER.stream()
                .filter(c -> c.isAssignableTo(SignInCompletion.class) && !c.isInterface())
                .map(JavaClass::getName).toList();
        assertThat(completions).containsExactly(SignInCompletion.SecondFactorRequired.class.getName());
    }

    /** FR-IAM-009/3 with FR-IAM-002/4: the only reset factor check of the normal program checks the factor. */
    @Test
    void theOnlyResetFactorCheckOfTheNormalProgramChecksTheFactor() {
        List<String> checks = SERVER.stream()
                .filter(c -> c.isAssignableTo(uz.classguard.identity.internal.reset.ResetFactorCheck.class)
                        && !c.isInterface())
                .map(JavaClass::getName).toList();
        assertThat(checks).containsExactlyInAnyOrder(
                uz.classguard.identity.internal.reset.ResetFactorCheck.FactorNotAvailable.class.getName(),
                uz.classguard.identity.internal.reset.SecondFactorResetCheck.class.getName());
        assertThat(new uz.classguard.identity.internal.reset.ResetFactorCheck.FactorNotAvailable()
                .check(null, null, null, "123456"))
                .isEqualTo(uz.classguard.identity.internal.reset.ResetFactorCheck.Outcome.NOT_AVAILABLE);
    }

    /** D-181: a session opens only through SessionOpening, and in the normal program only after the second step. */
    @Test
    void onlyTheSecondStepOpensASession() {
        JavaClass opening = SERVER.get(uz.classguard.identity.internal.signin.SessionOpening.class);
        List<String> callers = opening.getAccessesToSelf().stream()
                .map(a -> a.getOriginOwner().getName())
                .filter(n -> !n.equals(opening.getName()))
                .distinct().toList();
        assertThat(callers).containsExactly(uz.classguard.identity.internal.signin.SecondFactorStep.class.getName());
    }

    /** The bypass and the rule that requires the test mark exist, but only in the insecure-test build. */
    @Test
    void theBypassLivesOnlyInTheInsecureTestBuild() {
        JavaClasses insecure = new ClassFileImporter()
                .withImportOption(location -> location.contains(MigrationArchitectureTest.INSECURE_TEST_OUTPUT))
                .importPackages("uz.classguard");
        List<String> names = List.of("uz.classguard.identity.internal.signin.PasswordOnlyCompletion",
                "uz.classguard.platform.internal.storage.TestDatabaseOnly",
                "uz.classguard.insecure.InsecureTestApplication");
        for (String name : names) {
            assertThat(insecure.contain(name)).as(name).isTrue();
            assertThat(SERVER.contain(name)).as(name).isFalse();
        }
    }

    /** Searches the class files for the exact string constant (a UTF-8 entry with its 2-byte length). */
    @Test
    void onlySessionOpeningWritesASuccessfulSignIn() throws Exception {
        byte[] text = "signin.succeeded".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] entry = new byte[text.length + 2];
        entry[1] = (byte) text.length;
        System.arraycopy(text, 0, entry, 2, text.length);
        java.util.List<String> writers = new java.util.ArrayList<>();
        for (JavaClass c : SERVER) {
            java.net.URI uri = c.getSource().orElseThrow().getUri();
            byte[] bytes;
            try (java.io.InputStream in = uri.toURL().openStream()) {
                bytes = in.readAllBytes();
            }
            if (indexOf(bytes, entry) >= 0) {
                writers.add(c.getName());
            }
        }
        assertThat(SERVER.size()).isGreaterThan(50);
        assertThat(writers).containsExactly(uz.classguard.identity.internal.signin.SessionOpening.class.getName());
    }

    private static int indexOf(byte[] data, byte[] pattern) {
        outer:
        for (int i = 0; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
