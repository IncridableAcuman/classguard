package uz.classguard.device.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import uz.classguard.platform.api.StorageSession;

/**
 * Creation of a device by enrollment (FR-DEV-002, D-110 A; approved arrow enrollment → device). Every method works
 * inside the caller's transaction, in the context of the token's organization; the row rules hide other organizations.
 * The credential is the device's own key, stored only as its fingerprint; the private key never reaches the server
 * (AC-05.2).
 */
public interface DeviceRegistration {

    /** Lifetime of a credential (FR-AGENT-004: "expired after 90 days: the device must enroll again"). */
    java.time.Duration CREDENTIAL_LIFETIME = java.time.Duration.ofDays(90);

    /**
     * Basic facts sent by the agent at enrollment, already checked by the caller against {@link #checkFacts}.
     *
     * @param name host name, 1 to 255 characters without control characters
     * @param os {@code linux}, {@code windows} or {@code macos}
     * @param osVersion at most 100 characters, or {@code null}
     * @param agentVersion 1 to 40 characters
     * @param keyProtection how the private key is stored (FR-AGENT-002/3), {@code [a-z_]{1,40}}
     */
    record Facts(String name, String os, String osVersion, String agentVersion, String keyProtection) {
    }

    /** A new or found device with its present credential. */
    record Enrolled(UUID deviceId, String name, String fingerprint, Instant credentialExpiresAt) {
    }

    /**
     * The device a used token created, with its state and its latest credential (also an ended one, so that a revoked
     * device is recognized), as needed for a repeat (FR-DEV-002/4).
     */
    record Existing(UUID deviceId, String name, String state, String fingerprint, Instant credentialExpiresAt,
            boolean credentialEnded) {
    }

    /**
     * Creates a device in state {@code pending} (ownership corporate, FR-DEV-006/2; no group, no policy, FR-DEV-003/2)
     * with one credential for {@code fingerprint}, and its first history entry.
     */
    Enrolled register(StorageSession session, Facts facts, String fingerprint, Instant now);

    /** The device with this identity and its latest credential, if any. */
    Optional<Existing> find(StorageSession session, UUID deviceId);

    /**
     * The name of the first invalid field ({@code name}, {@code os}, {@code osVersion}, {@code agentVersion},
     * {@code keyProtection}), or empty when all are valid. The same limits as the table checks.
     */
    static Optional<String> checkFacts(Facts f) {
        if (f.name() == null || f.name().isEmpty() || f.name().length() > 255
                || f.name().chars().anyMatch(Character::isISOControl) || !f.name().equals(f.name().strip())) {
            return Optional.of("name");
        }
        if (f.os() == null || !java.util.Set.of("linux", "windows", "macos").contains(f.os())) {
            return Optional.of("os");
        }
        if (f.osVersion() != null && (f.osVersion().length() > 100
                || f.osVersion().chars().anyMatch(Character::isISOControl))) {
            return Optional.of("osVersion");
        }
        if (f.agentVersion() == null || f.agentVersion().isEmpty() || f.agentVersion().length() > 40
                || f.agentVersion().chars().anyMatch(Character::isISOControl)) {
            return Optional.of("agentVersion");
        }
        if (f.keyProtection() == null || !f.keyProtection().matches("[a-z_]{1,40}")) {
            return Optional.of("keyProtection");
        }
        return Optional.empty();
    }
}
