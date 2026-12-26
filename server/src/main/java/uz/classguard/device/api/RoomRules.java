package uz.classguard.device.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.StorageSession;

/**
 * The rules of rooms (classroom track C-2): device defines this interface and policy implements it, so device never
 * uses policy (BACKEND_ARCHITECTURE §2). Runs in the caller's transaction, inside the organization context.
 */
public interface RoomRules {

    /**
     * Ends the website rule assignment of a room that is being deleted and writes a
     * {@code siterules.assignment_changed} record on that rule set. The caller holds the room row lock (FOR UPDATE);
     * the rule set row is not locked, so the order room, assignment stays the same as in an assignment (which locks
     * set, room, assignment) and no deadlock can arise.
     *
     * @return the name of the rule set the room used, if any
     */
    Optional<String> endForDeletedRoom(StorageSession session, UUID room, String roomName, ConsolePrincipal actor,
            String requestId, String address);

    /**
     * The lessons of the room's timetable (classroom track C-3) that end with the room, described for the record of
     * the deletion ("Mon 08:30-09:15 Rule set"), in timetable order. The caller holds the room row lock, which a
     * timetable change takes too, so the list is the one that is deleted.
     */
    default List<String> lessonsOfDeletedRoom(StorageSession session, UUID room) {
        return List.of();
    }

    /**
     * Ends the website rule assignment of a branch that is being deleted (map 7.6) and writes a
     * {@code siterules.assignment_changed} record on that rule set. The caller holds the branch row lock.
     *
     * @return the name of the rule set the branch used, if any
     */
    default Optional<String> endForDeletedBranch(StorageSession session, UUID branch, String branchName,
            ConsolePrincipal actor, String requestId, String address) {
        return Optional.empty();
    }
}
