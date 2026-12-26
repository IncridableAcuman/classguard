package uz.classguard.platform.api;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * The general console limit of NFR-SEC-005 (D-159): 300 requests per signed-in user per minute, in memory (ADR-014).
 * Every signed-in {@code /api/} request counts (platform's console limit filter, plan §6, Q5); above it 429
 * {@code limit_reached} with {@code Retry-After}.
 */
public interface ConsoleRequestLimit {

    int PER_MINUTE = 300;

    /** Counts one request of the user; empty when allowed, else the waiting time. */
    Optional<Duration> admit(UUID user);

    /** No limit, for code built without a server (tests). */
    ConsoleRequestLimit NONE = user -> Optional.empty();
}
