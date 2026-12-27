package uz.classguard.platform.internal.web;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.ConsoleRequestLimit;
import uz.classguard.platform.api.RequestLimits;
import uz.classguard.platform.api.SlidingWindowLimit;

/**
 * {@link ConsoleRequestLimit} in memory (ADR-014): 300 per user and sliding minute; at most 100,000 users held. A
 * refusal is counted for the operations view (map 18.7).
 */
@Component
class InMemoryConsoleRequestLimit implements ConsoleRequestLimit {

    private final SlidingWindowLimit limit = new SlidingWindowLimit(PER_MINUTE, Duration.ofMinutes(1), 100_000,
            Clock.systemUTC());
    private final RequestLimits limits;

    InMemoryConsoleRequestLimit(RequestLimits limits) {
        this.limits = limits;
    }

    @Override
    public Optional<Duration> admit(UUID user) {
        Optional<Duration> wait = limit.tryAcquire(user == null ? "unknown" : user.toString());
        wait.ifPresent(w -> limits.refused(RequestLimits.Limit.CONSOLE));
        return wait;
    }
}
