package uz.classguard.device.api;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import uz.classguard.platform.api.StorageSession;

/**
 * What another module may know about static groups (FR-POL-002): which groups exist in the organization of the
 * session, their names, and how many devices they reach. Every method works inside the caller's transaction; the
 * row rules of that transaction hide groups of other organizations, so a foreign group looks unknown.
 */
public interface GroupReach {

    /**
     * The given groups that exist, with their names, locked against deletion until the end of the transaction
     * ({@code FOR SHARE}). A missing identity is unknown or belongs to another organization.
     */
    Map<UUID, String> lockExisting(StorageSession session, Collection<UUID> groups);

    /** Names of the given groups that exist (no lock). */
    Map<UUID, String> names(StorageSession session, Collection<UUID> groups);

    /**
     * Distinct devices in the given groups that can still receive settings (pending or active; revoked and retired
     * devices never receive anything again), counted per operating system ({@code linux}, {@code windows},
     * {@code macos}). Systems without a device are left out.
     */
    Map<String, Long> reachBySystem(StorageSession session, Set<UUID> groups);

    /** The static groups a device is in (map 7.8), in no particular order. */
    Set<UUID> groupsOf(StorageSession session, UUID device);

    /** For every device that is in at least one static group, its groups (map 7.19). */
    Map<UUID, Set<UUID>> memberships(StorageSession session);
}
