package uz.classguard.device.api;

import java.util.List;
import java.util.Map;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.StorageSession;

/**
 * Counts of the devices of an organization for the dashboard (map section 14, D-209 to D-212), read in the caller's
 * transaction. Device lists stay in the device module; this gives numbers only. Implemented by the device module, used
 * by policy (dashboard).
 */
public interface FleetStatistics {

    /** A name and how many devices have it. */
    record Count(String name, long devices) {
    }

    record Devices(long total, Map<String, Long> byState, Map<String, Long> byOs, Map<String, Long> byOwnership,
            List<Count> agentVersions) {
    }

    record Structure(long branches, long rooms, long departments, long groups, long devicesWithoutRoom) {
    }

    record Connections(long online, long offline, long neverConnected, long seenLast24Hours, long seenLast7Days) {
    }

    record Security(long suspectedCopies, Map<String, Long> keyProtection, long openCritical, long openWarning,
            Map<String, Long> openAlertsByKind, long revokedLast30Days, long devicesWithUnwanted) {
    }

    record Applications(long devicesWithInventory, long distinctPrograms, List<Count> topPrograms,
            long unwantedPatterns, long devicesWithUnwanted, List<Count> topUnwanted) {
    }

    record Fleet(Devices devices, Structure structure, Connections connections, Security security,
            Applications applications) {
    }

    /**
     * Where the dashboard looks (map 20.2, D-250): the whole organization, one branch or one room. Devices count by the
     * room they are in; a device without a room belongs to no branch.
     */
    record Place(java.util.UUID branch, java.util.UUID room) {
        public static final Place ALL = new Place(null, null);

        public Place {
            if (branch != null && room != null) {
                throw new IllegalArgumentException("one place");
            }
        }

        public boolean all() {
            return branch == null && room == null;
        }

        /** Whether a device in {@code room} of {@code branch} (both null without a room) is in the place. */
        public boolean holds(java.util.UUID deviceBranch, java.util.UUID deviceRoom) {
            return all() || (room != null ? room.equals(deviceRoom) : branch.equals(deviceBranch));
        }
    }

    /** The numbers a reader may see: a limited reader (D-186) counts only devices and rooms it reaches. */
    default Fleet fleet(StorageSession session, ConsolePrincipal reader) {
        return fleet(session, reader, Place.ALL);
    }

    /** As {@link #fleet(StorageSession, ConsolePrincipal)}, only devices in the place. */
    Fleet fleet(StorageSession session, ConsolePrincipal reader, Place place);

    /** One line of the daily history (D-211): the whole organization, for the job. */
    record Daily(long devices, long active, long online, long seenLast24Hours, long openCritical, long openWarning,
            long devicesWithUnwanted) {
    }

    Daily daily(StorageSession session);
}
