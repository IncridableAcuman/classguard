package uz.classguard.platform.internal.web;

import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.AgentRequestLimit;
import uz.classguard.platform.api.RequestLimits;
import uz.classguard.platform.api.RequestLimits.Limit;
import uz.classguard.platform.api.SlidingWindowLimit;

/**
 * {@link AgentRequestLimit} in memory (ADR-014): 100 per device key in a sliding 10 minutes; at most 20,000 keys held
 * (a key with a full window holds about 3 KB). A refusal is counted for the operations view.
 */
@Component
class InMemoryAgentRequestLimit implements AgentRequestLimit {

    static final int MAX_KEYS = 20_000;

    private final SlidingWindowLimit limit;
    private final RequestLimits limits;

    @org.springframework.beans.factory.annotation.Autowired
    InMemoryAgentRequestLimit(RequestLimits limits) {
        this(limits, Clock.systemUTC());
    }

    InMemoryAgentRequestLimit(RequestLimits limits, Clock clock) {
        this.limit = new SlidingWindowLimit(Limit.AGENT.max(), Limit.AGENT.window(), MAX_KEYS, clock);
        this.limits = limits;
    }

    @Override
    public Optional<Refusal> admit(String fingerprint) {
        Optional<Refusal> refusal = limit.admit(fingerprint == null ? "unknown" : fingerprint)
                .map(r -> new Refusal(r.waitingTime(), r.full()));
        refusal.ifPresent(r -> limits.refused(Limit.AGENT));
        return refusal;
    }
}
