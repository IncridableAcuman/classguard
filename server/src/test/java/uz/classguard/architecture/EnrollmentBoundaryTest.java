package uz.classguard.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * The boundary of enrollment (FR-DEV-002; D-110 A, D-155, D-158 A). Exactly one class creates devices and credentials
 * (the device module's registration, used by enrollment through the approved arrow), exactly one class marks a token as
 * used (the enrollment service, under a row lock), and the only agent route is {@code POST /agent/v1/enroll}: agent
 * authentication of every other agent route waits for D-157. The database enforces the same rights (change files 0014,
 * 0016, 0018; {@code At107RightsListTest}).
 */
class EnrollmentBoundaryTest {

    private static final JavaClasses SERVER = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    private static String text(JavaClass c) {
        try (InputStream in = c.getSource().orElseThrow().getUri().toURL().openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT)
                    .replaceAll("\\s+", " ");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void onlyTheDeviceRegistrationCreatesDevicesAndCredentials() {
        List<String> writers = new ArrayList<>();
        for (JavaClass c : SERVER) {
            String text = text(c);
            if (text.contains("insert into app.device (") || text.contains("insert into app.device_credential")) {
                writers.add(c.getName());
            }
        }
        assertThat(SERVER.size()).isGreaterThan(50);
        assertThat(writers).containsExactly("uz.classguard.device.internal.DeviceEnrollment");
    }

    @Test
    void onlyTheEnrollmentServiceMarksATokenAsUsed() {
        List<String> users = new ArrayList<>();
        for (JavaClass c : SERVER) {
            String text = text(c);
            if (text.contains("app.enrollment_token") && (text.contains("used_at =") || text.contains("device_id =")
                    || text.contains("state = 'used'"))) {
                users.add(c.getName());
            }
        }
        assertThat(users).containsExactly("uz.classguard.enrollment.internal.DeviceEnrollmentService");
    }

    @Test
    void theOnlyAgentRouteIsEnrollment() {
        List<String> routes = SERVER.stream().flatMap(c -> c.getMethods().stream())
                .flatMap(m -> m.getAnnotations().stream())
                .filter(a -> a.getRawType().getPackageName().equals("org.springframework.web.bind.annotation"))
                .flatMap(a -> a.getProperties().values().stream())
                .map(v -> v instanceof Object[] array ? String.join(",", java.util.Arrays.stream(array)
                        .map(String::valueOf).toList()) : String.valueOf(v))
                .filter(v -> v.startsWith("/") && (v.contains("/agent") || v.contains("enroll")))
                .sorted().toList();
        assertThat(routes).containsExactly("/agent/v1/enroll", "/api/v1/enrollment-tokens",
                "/api/v1/enrollment-tokens", "/api/v1/enrollment-tokens/{id}", "/enrollment-tokens");
    }

    /** ADR-021, AGENT_ARCHITECTURE §1: the server never runs a program on behalf of an agent. */
    @Test
    void noServerClassStartsAProcess() {
        List<String> starters = new ArrayList<>();
        for (JavaClass c : SERVER) {
            boolean starts = c.getMethodCallsFromSelf().stream().anyMatch(call ->
                    call.getTargetOwner().isEquivalentTo(ProcessBuilder.class)
                            || (call.getTargetOwner().isEquivalentTo(Runtime.class)
                                    && call.getName().equals("exec")));
            if (starts) {
                starters.add(c.getName());
            }
        }
        assertThat(starters).isEmpty();
    }
}
