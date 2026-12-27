package uz.classguard.platform.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Map section 18: the state the Platform Operator sets for the whole service and per organization.
 * <ul>
 * <li>Maintenance mode (18.10, D-223): organization users may sign in and read; every change they ask for is refused
 * with 503 {@code maintenance}. Operators and agents are not affected.</li>
 * <li>Features (18.11, D-224): product areas the operator turned off for one organization; their routes answer 403
 * {@code feature_disabled} to its users, and their background work skips the organization.</li>
 * <li>Server-wide settings (18.1, D-268): the support contact, an announcement for every signed-in user and the
 * language new organizations start with.</li>
 * </ul>
 * Answers may be a few seconds old on other servers; {@link #refresh()} drops the copy of this server at once.
 */
public interface ServiceState {

    /** The product areas that can be turned off per organization, in the order the console shows them. */
    List<String> FEATURES = List.of("room_live", "unwanted_software", "reports", "remote_actions", "email_alerts");

    /** Maintenance mode while it is on. */
    record Maintenance(String message, Instant since) {
    }

    Optional<Maintenance> maintenance();

    /** Whom users contact for help (map 18.1, D-268); every part is optional. */
    record Support(String name, String email, String phone, String link) {
        public static final Support NONE = new Support(null, null, null, null);

        public boolean isEmpty() {
            return name == null && email == null && phone == null && link == null;
        }
    }

    /** A banner for every signed-in user (D-268); {@code level} is info or warning, {@code until} optional. */
    record Announcement(String message, String level, Instant until) {
        public boolean shownAt(Instant now) {
            return until == null || until.isAfter(now);
        }
    }

    /** The server-wide settings (D-268) with their revision and last change. */
    record Settings(Support support, Optional<Announcement> announcement, String defaultLanguage, long revision,
            Instant changedAt, String changedByName) {
        public static final Settings DEFAULT = new Settings(Support.NONE, Optional.empty(), "uz", 1, null, null);
    }

    /** The server-wide settings; the defaults when they cannot be read. */
    default Settings settings() {
        return Settings.DEFAULT;
    }

    /** The features turned off for the organization (empty for none). */
    Set<String> disabledFeatures(OrganizationId organization);

    default boolean enabled(OrganizationId organization, String feature) {
        return !disabledFeatures(organization).contains(feature);
    }

    /** Drops the copy kept by this server, after a change. */
    void refresh();

    /** For servers and tests without the state: no maintenance, every feature on. */
    ServiceState NONE = new ServiceState() {
        @Override
        public Optional<Maintenance> maintenance() {
            return Optional.empty();
        }

        @Override
        public Set<String> disabledFeatures(OrganizationId organization) {
            return Set.of();
        }

        @Override
        public void refresh() {
        }
    };
}
