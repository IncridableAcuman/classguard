package uz.classguard.platform.api;

import java.time.Duration;
import java.util.Optional;

/**
 * The agent limit of NFR-SEC-005 (map 18.7, D-233): 100 requests per device key in a sliding 10 minutes, which is 10 a
 * minute on average and leaves room for a burst after a restart. In memory (ADR-014).
 */
public interface AgentRequestLimit {

    /** Why a request was not admitted: the key used up its allowance, or the table of keys is full (503). */
    record Refusal(Duration waitingTime, boolean full) {
    }

    /** Counts one request of the device key (its fingerprint); empty when allowed. */
    Optional<Refusal> admit(String fingerprint);

    /** No limit, for code built without a server (tests). */
    AgentRequestLimit NONE = fingerprint -> Optional.empty();
}
