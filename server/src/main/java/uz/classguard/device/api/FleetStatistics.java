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

    /** The numbers a reader may see: a limited reader (D-186) counts only devices and rooms it reaches. */
    Fleet fleet(StorageSession session, ConsolePrincipal reader);

    /** One line of the daily history (D-211): the whole organization, for the job. */
    record Daily(long devices, long active, long online, long seenLast24Hours, long openCritical, long openWarning,
            long devicesWithUnwanted) {
    }

    Daily daily(StorageSession session);
}
