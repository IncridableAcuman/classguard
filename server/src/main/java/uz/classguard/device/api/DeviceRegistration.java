package uz.classguard.device.api;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import uz.classguard.platform.api.StorageSession;

/**
 * Creation of devices by enrollment (FR-DEV-002, D-110 option A): enrollment, the higher module, uses this API of
 * device (approved arrow enrollment → device). Every method works inside the caller's transaction in the context of
 * the token's organization, so the device, its credential, the token use and their audit records are stored together
 * or not at all (FR-AUD-004/4).
 */
public interface DeviceRegistration {

    /** A credential ends 90 days after its start (FR-AGENT-004: "The credential expired after 90 days"). */
    Duration CREDENTIAL_LIFETIME = Duration.ofDays(90);

    /**
     * Basic facts sent by the agent at enrollment, and its key.
     *
     * @param fingerprint SHA-256 hex of the device key's SubjectPublicKeyInfo
     * @param keyProtection how the key is stored on the device (FR-AGENT-002/3), or {@code null} when not reported
     */
    record NewDevice(String name, String os, String osVersion, String agentVersion, String fingerprint,
            String keyProtection) {
    }

    /** The pending device and its credential. */
    record Registered(UUID deviceId, String fingerprint, Instant credentialExpiresAt) {
    }

    /**
     * What enrollment needs to decide a repeat (FR-DEV-002/4, PA-11): the device state and whether the key is its
     * present, not ended credential.
     */
    record Present(UUID deviceId, String state, boolean keyIsPresentCredential, Instant credentialExpiresAt) {
    }

    /** A fact is not acceptable; {@link #field()} names it. */
    final class InvalidFact extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        private final String field;

        public InvalidFact(String field) {
            super("device fact not acceptable: " + field);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /**
     * Checks and normalizes the facts without storing anything.
     *
     * @throws InvalidFact naming the first fact that is not acceptable
     */
    /**
     * Map section 17 (D-220): the organization's subscription allows no new computer now; the reason is
     * {@code subscription_expired} or {@code device_limit_reached}. Nothing was inserted; storage passes this
     * exception through unchanged and rolls the transaction back.
     */
    final class NotLicensed extends IllegalStateException {
        private static final long serialVersionUID = 1L;
        private final String reason;

        public NotLicensed(String reason) {
            super("enrollment not licensed: " + reason);
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }

    NewDevice check(NewDevice facts);

    /**
     * What a device was enrolled with: a single-use token, or a room enrollment code (D-176) whose room the device is
     * placed in. The caller must have locked the room ({@link RoomReach#lockExisting}) in the same transaction.
     */
    record Enrollment(UUID token, UUID roomCode, UUID room) {
        public Enrollment {
            if ((token == null) == (roomCode == null) || (roomCode == null) != (room == null)) {
                throw new IllegalArgumentException("enrollment: a token, or a room code with its room");
            }
        }

        public static Enrollment token(UUID token) {
            return new Enrollment(token, null, null);
        }

        public static Enrollment roomCode(UUID code, UUID room) {
            return new Enrollment(null, code, room);
        }
    }

    /**
     * Creates the device as pending, ownership corporate (FR-DEV-002/3, FR-DEV-006), with its credential, a history
     * entry and the record {@code device.enrolled}; with a room code it is also put into the code's room (the room's
     * revision grows, {@code room.changed} is recorded). The facts must have passed {@link #check}.
     *
     * @param now the server's time of the request; the stored times are the database time of the transaction (the
     *     insert policies of 0020 check them against it), a difference to {@code now} is only logged
     * @param enrolledWith the token or room code used, named in the record (never its value)
     */
    Registered registerPending(StorageSession session, NewDevice facts, Instant now, Enrollment enrolledWith,
            String requestId, String address);

    /** The device's state and whether the key is its present credential; empty when the device does not exist. */
    Optional<Present> present(StorageSession session, UUID deviceId, String fingerprint, Instant now);
}
