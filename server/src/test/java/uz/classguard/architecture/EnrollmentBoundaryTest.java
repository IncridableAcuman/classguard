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
 * The boundaries of enrollment after D-110 option A (M4-1, register §1.24): exactly one class of the server creates
 * devices and credentials ({@code DeviceEnrollment}, behind {@code DeviceRegistration} of device), exactly one class
 * marks a token as used ({@code EnrollmentRedemption}), and the only agent route is {@code POST /agent/v1/enroll}:
 * agent authentication of every other agent route waits for D-157. The database enforces the rest: the application
 * account may insert devices and credentials and write the use columns of a token, nothing more (change file 0018,
 * {@code At107RightsListTest}).
 */
class EnrollmentBoundaryTest {

    private static final JavaClasses SERVER = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    private static String text(JavaClass c) throws Exception {
        try (InputStream in = c.getSource().orElseThrow().getUri().toURL().openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).toLowerCase(java.util.Locale.ROOT)
                    .replaceAll("\\s+", " ");
        }
    }

    @Test
    void onlyDeviceEnrollmentCreatesDevicesAndCredentials() throws Exception {
        List<String> writers = new ArrayList<>();
        for (JavaClass c : SERVER) {
            String text = text(c);
            if (text.contains("insert into app.device (") || text.contains("insert into app.device_credential")) {
                writers.add(c.getName());
            }
        }
        assertThat(SERVER.size()).isGreaterThan(50);
        // FR-AGENT-004: renewal adds a credential to an existing device (never a device), with the old key and a proof.
        assertThat(writers).containsExactlyInAnyOrder("uz.classguard.device.internal.DeviceEnrollment",
                "uz.classguard.device.internal.DeviceCredentialRenewal");
    }

    @Test
    void theOnlyAgentRoutesAreEnrollmentHeartbeatInventoryAndRules() {
        List<String> routes = SERVER.stream().flatMap(c -> c.getMethods().stream())
                .flatMap(m -> m.getAnnotations().stream())
                .filter(a -> a.getRawType().getPackageName().equals("org.springframework.web.bind.annotation"))
                .flatMap(a -> a.getProperties().values().stream())
                .map(v -> v instanceof Object[] array ? String.join(",", java.util.Arrays.stream(array)
                        .map(String::valueOf).toList()) : String.valueOf(v))
                .filter(v -> v.startsWith("/") && (v.contains("/agent") || v.contains("enroll")))
                .sorted().toList();
        // C-5a (D-157 approved 2026-12-26): the heartbeat is the second agent route; C-4 adds the signed rules.
        // FR-AGENT-004 adds the credential renewal; map section 11 the device tasks; D-240 the setting results; map
        // 6.10 the agent update; D-282 the open installer download of the landing page.
        assertThat(routes).containsExactly("/agent/v1/credential", "/agent/v1/credential/confirm",
                "/agent/v1/enroll", "/agent/v1/heartbeat",
                "/agent/v1/inventory", "/agent/v1/metrics", "/agent/v1/policy-results", "/agent/v1/rules",
                "/agent/v1/screen-sessions/{id}/answer", "/agent/v1/screen-sessions/{id}/end",
                "/agent/v1/screen-sessions/{id}/frame", "/agent/v1/screen-sessions/{id}/input",
                "/agent/v1/screen-sessions/{id}/start",
                "/agent/v1/site-categories/{id}",
                "/agent/v1/software/{id}/file",
                "/agent/v1/tasks",
                "/agent/v1/tasks/{id}/result",
                "/agent/v1/updates/{id}", "/agent/v1/updates/{id}/package", "/agent/v1/updates/{id}/result",
                "/agent/v1/web-blocks",
                "/api/v1/agent-installer", "/api/v1/agent-installer/file", "/api/v1/agent-installers",
                "/api/v1/agent-installers", "/api/v1/agent-installers/{id}", "/api/v1/agent-installers/{id}/completion",
                "/api/v1/agent-installers/{id}/parts/{part}",
                "/api/v1/agent-releases", "/api/v1/agent-releases", "/api/v1/agent-releases/{id}",
                "/api/v1/agent-releases/{id}", "/api/v1/agent-releases/{id}/completion",
                "/api/v1/agent-releases/{id}/parts/{part}", "/api/v1/agent-releases/{id}/repeat",
                "/api/v1/agent-releases/{id}/stage", "/api/v1/agent-releases/{id}/stop",
                "/api/v1/agent-update-keys/{keyId}",
                "/api/v1/enrollment-tokens",
                "/api/v1/enrollment-tokens", "/api/v1/enrollment-tokens/{id}",
                "/api/v1/public/agent-installer", "/api/v1/public/agent-installer/file",
                "/api/v1/room-enrollment-codes/{id}", "/api/v1/rooms/{id}/enrollment-codes",
                "/api/v1/rooms/{id}/enrollment-codes", "/enrollment-tokens");
    }

    @Test
    void onlyTheRedemptionMarksATokenAsUsed() throws Exception {
        List<String> users = new ArrayList<>();
        for (JavaClass c : SERVER) {
            String text = text(c);
            if (text.contains("app.enrollment_token") && (text.contains("used_at =") || text.contains("device_id =")
                    || text.contains("state = 'used'"))) {
                users.add(c.getName());
            }
        }
        assertThat(users).containsExactly("uz.classguard.enrollment.internal.EnrollmentRedemption");
    }

    /**
     * Plan §4 slice 2: the device-key trust manager is used only by the agent TLS configuration (D-156 condition 8)
     * and by the signed agent requests of D-289, which apply its certificate check to the device certificate of a
     * signed request on agent routes only; never on the console name.
     */
    @Test
    void onlyTheAgentTlsConfigurationUsesTheDeviceKeyTrustManager() {
        String manager = "uz.classguard.platform.internal.web.DeviceKeyTrustManager";
        List<String> users = SERVER.stream()
                .filter(c -> !c.getName().equals(manager) && !c.getName().startsWith(manager + "$"))
                .filter(c -> c.getDirectDependenciesFromSelf().stream()
                        .anyMatch(d -> d.getTargetClass().getName().equals(manager)))
                .map(JavaClass::getName).distinct().sorted().toList();
        assertThat(users).containsExactly("uz.classguard.platform.internal.web.AgentTlsConfiguration",
                "uz.classguard.platform.internal.web.SignedAgentRequestFilter");
    }
}
