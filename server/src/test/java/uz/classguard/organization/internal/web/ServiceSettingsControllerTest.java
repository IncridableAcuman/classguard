package uz.classguard.organization.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.StartupSettings;

/** Map 18.1 (D-268): answers of the settings routes that need no database. */
class ServiceSettingsControllerTest {

    private static final Instant NOW = Instant.parse("2027-01-10T10:00:00Z");
    private static final ServiceState.Settings SETTINGS = new ServiceState.Settings(
            new ServiceState.Support("Help desk", "help@example.org", null, "https://t.me/help"),
            Optional.of(new ServiceState.Announcement("Update tonight", "warning", NOW.minusSeconds(60))), "ru", 7,
            NOW.minusSeconds(3600), "Olim Operator");

    private final ServiceState state = new ServiceState() {
        @Override
        public Optional<Maintenance> maintenance() {
            return Optional.empty();
        }

        @Override
        public java.util.Set<String> disabledFeatures(OrganizationId organization) {
            return java.util.Set.of();
        }

        @Override
        public void refresh() {
        }

        @Override
        public Settings settings() {
            return SETTINGS;
        }
    };
    private final ServiceSettingsController controller = new ServiceSettingsController(null, state,
            () -> List.of(new StartupSettings.Entry("classguard.tls.private-key-file", null, true, true)),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    @SuppressWarnings("unchecked")
    void theOperatorSeesEverythingAndTheSignInPageOnlyContactAndLanguage() {
        Map<String, Object> view = (Map<String, Object>) controller.view().getBody();
        assertThat(view).containsEntry("defaultLanguage", "ru").containsEntry("revision", 7L)
                .containsEntry("changedByName", "Olim Operator");
        // The operator sees an ended announcement too, to change or remove it.
        assertThat((Map<String, Object>) view.get("announcement")).containsEntry("level", "warning");
        assertThat((List<Map<String, Object>>) view.get("startup")).singleElement()
                .satisfies(e -> assertThat(e).containsEntry("value", null).containsEntry("secret", true));

        Map<String, Object> open = (Map<String, Object>) controller.publicSettings().getBody();
        assertThat(open).containsOnlyKeys("support", "defaultLanguage");
        assertThat((Map<String, Object>) open.get("support")).containsEntry("name", "Help desk")
                .containsEntry("phone", null);
    }

    @Test
    void anEndedAnnouncementIsNotShownToUsers() {
        assertThat(controller.announcement(SETTINGS.announcement().orElseThrow(), false)).isNull();
        assertThat(controller.announcement(new ServiceState.Announcement("Hi", "info", null), false))
                .containsEntry("message", "Hi");
    }

    @Test
    void aWrongEndTimeIsRefusedBeforeAnythingIsChanged() {
        ResponseEntity<?> answer = controller.change(new ServiceSettingsController.SettingsBody(null,
                new ServiceSettingsController.AnnouncementBody("Hi", "info", "tomorrow"), "uz", 7L), null, null);
        assertThat(answer.getStatusCode().value()).isEqualTo(422);
        assertThat(((ApiError) answer.getBody()).field()).isEqualTo("announcementUntil");
    }
}
