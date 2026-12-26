package uz.classguard.device.internal;

import java.time.Duration;
import java.time.Instant;

/**
 * Connection state of FR-MON-002 from the server's own time of the last heartbeat (criterion 2: the device clock
 * plays no part, because only the server writes {@code last_seen_at}).
 * <ul>
 * <li>No heartbeat yet: {@code never_connected}.</li>
 * <li>Up to 90 seconds (three heartbeats of 30 seconds, D-157): {@code online}; later {@code offline} (criterion 1).
 * The list is computed per request, so the change shows at the latest at the first request after 90 seconds.</li>
 * <li>{@code stale}: no contact for 30 days, counted from the creation for a device that never connected.</li>
 * </ul>
 * <b>Not built:</b> {@code checking} after a server or database interruption (criterion 4) and the history entries
 * for changes between online and offline (criterion 3): both need the interruption record and a job, and devices
 * send no heartbeat before B-11.
 */
public enum Connection {
    ONLINE("online"), OFFLINE("offline"), NEVER_CONNECTED("never_connected"), CHECKING("checking");

    public static final Duration ONLINE_LIMIT = Duration.ofSeconds(90);
    public static final Duration STALE_AFTER = Duration.ofDays(30);

    private final String code;

    Connection(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static Connection of(Instant lastSeen, Instant now) {
        if (lastSeen == null) {
            return NEVER_CONNECTED;
        }
        return Duration.between(lastSeen, now).compareTo(ONLINE_LIMIT) <= 0 ? ONLINE : OFFLINE;
    }

    public static boolean stale(Instant lastSeen, Instant createdAt, Instant now) {
        Instant contact = lastSeen != null ? lastSeen : createdAt;
        return contact != null && Duration.between(contact, now).compareTo(STALE_AFTER) > 0;
    }

    /** The API value, or {@code null} for an unknown one. */
    public static Connection parse(String code) {
        for (Connection c : values()) {
            if (c.code.equals(code)) {
                return c;
            }
        }
        return null;
    }
}
