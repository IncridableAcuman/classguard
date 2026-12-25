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
 * D-110 is not decided, so enrollment (FR-DEV-002) is not built: no class of the server may create a device or a
 * device credential. The console side of M3 only reads and changes devices that enrollment will create. The database
 * enforces the same: the application account has no INSERT right on these tables (change file 0014,
 * {@code At107RightsListTest}).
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
    void noRouteForEnrollmentOrAgentsExists() {
        List<String> routes = new ArrayList<>();
        for (JavaClass c : SERVER) {
            String text = c.getFullName();
            if (c.getPackageName().startsWith("uz.classguard.enrollment")) {
                routes.add(text);
            }
        }
        assertThat(routes).isEmpty();
        assertThat(SERVER.stream().flatMap(c -> c.getMethods().stream())
                .flatMap(m -> m.getAnnotations().stream())
                .filter(a -> a.getRawType().getPackageName().equals("org.springframework.web.bind.annotation"))
                .flatMap(a -> a.getProperties().values().stream())
                .map(v -> v instanceof Object[] array ? String.join(",", java.util.Arrays.stream(array)
                        .map(String::valueOf).toList()) : String.valueOf(v))
                .filter(v -> v.contains("/agent/") || v.contains("enrollment"))).isEmpty();
    }
}
