package uz.classguard.device.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import uz.classguard.platform.api.StorageSession;

/**
 * What another module may know about rooms (classroom track C-2): which rooms exist in the organization of the
 * session and their names. Every method works inside the caller's transaction; the row rules hide rooms of other
 * organizations, so a foreign room looks unknown.
 */
public interface RoomReach {

    /**
     * The given rooms that exist, with their names, locked (in the order of their identity) against deletion and
     * against a parallel change of the same rooms until the end of the transaction.
     */
    Map<UUID, String> lockExisting(StorageSession session, Collection<UUID> rooms);

    /** Names of the given rooms that exist (no lock). */
    Map<UUID, String> names(StorageSession session, Collection<UUID> rooms);

    /**
     * A device and the room it is in (C-4): {@code room}, {@code roomName}, {@code branch} and {@code branchName} are
     * null when it is in none.
     */
    record Placement(UUID device, String deviceName, String state, UUID room, String roomName,
            java.time.Instant lastSeen, String sessionAccount, Boolean sessionAccountAdmin, String appliedChecksum,
            java.time.Instant appliedAt, UUID branch, String branchName) {
    }

    /** The devices of a room with their latest contact, account and applied rules (C-6), by name. */
    java.util.List<Placement> inRoom(StorageSession session, UUID room);

    /** Where a device of the organization is, or empty when there is no such device. */
    java.util.Optional<Placement> placement(StorageSession session, UUID device);

    /** Every device of the organization that can still receive rules (pending or active), by name (map 7.19). */
    java.util.List<Placement> receiving(StorageSession session);

    /** The branches of the organization with their names, by name (map 7.6). */
    Map<UUID, String> branches(StorageSession session);

    /** The name of a branch, locked against deletion ({@code FOR SHARE}) until the end of the transaction. */
    java.util.Optional<String> lockBranch(StorageSession session, UUID branch);
}
