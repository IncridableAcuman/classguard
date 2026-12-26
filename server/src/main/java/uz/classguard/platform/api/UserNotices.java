package uz.classguard.platform.api;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Notices inside the console of users of an organization (D-182, map 12.1). The identity module stores them and shows
 * them in the header; another module adds one through this interface in its own transaction, so no module reaches
 * another (BACKEND_ARCHITECTURE §2). A notice never holds a secret, code or token; details are short display texts.
 */
public interface UserNotices {

    /** Adds one notice of {@code kind} per distinct user, in the caller's transaction (organization context). */
    void add(StorageSession s, OrganizationId organization, Collection<UUID> users, String kind,
            Map<String, String> details, Instant now);
}
