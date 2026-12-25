package uz.classguard.identity.internal.signin;

import java.time.Duration;

/**
 * Limits of FR-IAM-003 and FR-AUD-004/1 (fixed by the SRS) and the delay of D-62 (a setting; starting value from the
 * measurement of part 8: about the time of one password check).
 *
 * @param accountAddress (a) failures of one account from one address in {@code shortWindow}
 * @param address (b) failures from one address in {@code shortWindow}
 * @param accountPasswords (c) password failures of one account over all addresses in {@code longWindow}
 * @param waitingTime refusal after a reached limit
 * @param recordsPerHour single failure records per log and UTC hour
 * @param recordsPerDay single failure records per log and UTC day
 * @param blockedDelay delay of an answer without calculation (D-62)
 * @param delayedLimit most answers delayed at once; above it the 401 comes at once (D-62)
 */
public record SignInSettings(int accountAddress, int address, int accountPasswords, Duration shortWindow,
        Duration longWindow, Duration waitingTime, int recordsPerHour, int recordsPerDay, Duration blockedDelay,
        int delayedLimit) {

    public static SignInSettings defaults() {
        return new SignInSettings(5, 50, 50, Duration.ofMinutes(15), Duration.ofHours(1), Duration.ofMinutes(15),
                200, 2000, Duration.ofMillis(30), 20);
    }
}
