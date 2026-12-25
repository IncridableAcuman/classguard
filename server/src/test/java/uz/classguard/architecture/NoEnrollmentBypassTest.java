package uz.classguard.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * D-110 still holds for enrollment itself (FR-DEV-002): no class of the server may create a device or a device
 * credential, and no agent route exists. D-155 authorizes only token management (M4-0): the three routes of
 * {@code /api/v1/enrollment-tokens}, and no code that marks a token as used (redemption). The database enforces the
 * same: the application account has no INSERT right on the device tables and no right on {@code used_at} or
 * {@code device_id} of tokens (change files 0014 and 0016, {@code At107RightsListTest}).
 */
class NoEnrollmentBypassTest {

    private static final JavaClasses SERVER = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    @Test
    void noClassOfTheServerCreatesADeviceOrACredential() throws Exception {
        List<String> writers = new ArrayList<>();
        for (JavaClass c : SERVER) {
            byte[] bytes;
            try (InputStream in = c.getSource().orElseThrow().getUri().toURL().openStream()) {
                bytes = in.readAllBytes();
            }
            String text = new String(bytes, StandardCharsets.ISO_8859_1).toLowerCase(java.util.Locale.ROOT);
            if (text.contains("insert into app.device (") || text.contains("insert into app.device_credential")) {
                writers.add(c.getName());
            }
        }
        assertThat(SERVER.size()).isGreaterThan(50);
        assertThat(SERVER.containPackage("uz.classguard.device")).isTrue();
        assertThat(writers).isEmpty();
    }

    @Test
    void onlyTokenManagementRoutesExistAndNoAgentRoute() {
        List<String> routes = SERVER.stream().flatMap(c -> c.getMethods().stream())
                .flatMap(m -> m.getAnnotations().stream())
                .filter(a -> a.getRawType().getPackageName().equals("org.springframework.web.bind.annotation"))
                .flatMap(a -> a.getProperties().values().stream())
                .map(v -> v instanceof Object[] array ? String.join(",", java.util.Arrays.stream(array)
                        .map(String::valueOf).toList()) : String.valueOf(v))
                .filter(v -> v.startsWith("/") && (v.contains("/agent") || v.contains("enroll")))
                .sorted().toList();
        // The three API routes and the console page that shows them; nothing under /agent.
        assertThat(routes).containsExactly("/api/v1/enrollment-tokens", "/api/v1/enrollment-tokens",
                "/api/v1/enrollment-tokens/{id}", "/enrollment-tokens");
    }

    @Test
    void noClassMarksATokenAsUsed() throws Exception {
        List<String> users = new ArrayList<>();
        for (JavaClass c : SERVER) {
            byte[] bytes;
            try (InputStream in = c.getSource().orElseThrow().getUri().toURL().openStream()) {
                bytes = in.readAllBytes();
            }
            String text = new String(bytes, StandardCharsets.ISO_8859_1).toLowerCase(java.util.Locale.ROOT)
                    .replaceAll("\\s+", " ");
            if (text.contains("app.enrollment_token") && (text.contains("used_at =") || text.contains("device_id =")
                    || text.contains("state = 'used'"))) {
                users.add(c.getName());
            }
        }
        assertThat(SERVER.containPackage("uz.classguard.enrollment")).isTrue();
        assertThat(users).isEmpty();
    }
}
