package uz.classguard.audit.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;

/**
 * The sign-in history of one user of an organization (D-184): the user's own access records of the last days, newest
 * first, read from the organization's audit log. Shows only action, result, time, network address and the reason of a
 * refusal; never a typed value.
 */
public interface SignInHistory {

    /** The longest period shown, in days. */
    int DAYS = 90;

    /** One access event. {@code reason} is the stored reason of a refusal, or {@code null}. */
    record Event(UUID id, Instant time, String action, String result, String networkAddress, String reason) {
    }

    List<Event> of(OrganizationId organization, UUID user, int limit);
}
