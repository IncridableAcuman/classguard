package uz.classguard.organization.api;

import java.time.Instant;
import java.util.Optional;
import uz.classguard.platform.api.StorageSession;

/**
 * Map section 17 (D-218, D-220): whether the organization of a session may enroll one more computer. Called by the
 * device module in the organization context of the enrollment, before the new device is inserted; it serializes the
 * enrollments of one organization until the end of the transaction, so that two parallel enrollments cannot both take
 * the last free place.
 */
public interface Licensing {

    /** Refusal: the subscription ended more than the grace period ago (read-only). */
    String SUBSCRIPTION_EXPIRED = "subscription_expired";

    /** Refusal: the computers waiting or active already reach the device limit. */
    String DEVICE_LIMIT_REACHED = "device_limit_reached";

    /**
     * @return empty when one more computer may enroll (also for an organization without a subscription, D-218), else
     *         {@link #SUBSCRIPTION_EXPIRED} or {@link #DEVICE_LIMIT_REACHED}
     */
    Optional<String> refuseEnrollment(StorageSession session, Instant now);
}
