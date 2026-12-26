package uz.classguard.platform.api;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * The general console limit of NFR-SEC-005 (D-159): 300 requests per signed-in user per minute, in memory (ADR-014).
 * A route that falls under it asks before its work and answers 429 {@code limit_reached} with {@code Retry-After} when
 * the limit is reached. Applied to the enrollment-token routes (D-159); other console routes do not use it yet.
 */
public interface ConsoleRequestLimit {

    int PER_MINUTE = 300;

    /** Counts one request of the user; empty when allowed, else the waiting time. */
    Optional<Duration> admit(UUID user);

    /** No limit, for code built without a server (tests). */
    ConsoleRequestLimit NONE = user -> Optional.empty();
}
