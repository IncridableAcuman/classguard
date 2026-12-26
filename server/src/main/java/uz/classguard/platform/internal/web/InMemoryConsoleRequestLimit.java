package uz.classguard.platform.internal.web;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.ConsoleRequestLimit;
import uz.classguard.platform.api.SlidingWindowLimit;

/** {@link ConsoleRequestLimit} in memory (ADR-014): 300 per user and sliding minute; at most 100,000 users held. */
@Component
class InMemoryConsoleRequestLimit implements ConsoleRequestLimit {

    private final SlidingWindowLimit limit = new SlidingWindowLimit(PER_MINUTE, Duration.ofMinutes(1), 100_000,
            Clock.systemUTC());

    @Override
    public Optional<Duration> admit(UUID user) {
        return limit.tryAcquire(user == null ? "unknown" : user.toString());
    }
}
