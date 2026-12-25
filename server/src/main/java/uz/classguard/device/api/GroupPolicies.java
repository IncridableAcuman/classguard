package uz.classguard.device.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.StorageSession;

/**
 * Policies of static groups, for the group routes of SRS §6.3: {@code policies} of {@code GET /api/v1/groups},
 * {@code affectedPolicies} of a member change and the confirmation of FR-DEV-007 before deleting a group with an
 * assigned policy. device defines this interface and policy implements it (BACKEND_ARCHITECTURE §2: "the lower
 * module defines an interface, and the higher one implements it"), so device never uses policy. Every method runs in
 * the caller's transaction, inside the organization context of the session.
 */
public interface GroupPolicies {

    /** Names of the policies assigned to each of the groups, sorted by name; a group without any is absent. */
    Map<UUID, List<String>> assigned(StorageSession session, Collection<UUID> groups);

    /**
     * Ends every assignment of a group that is being deleted with confirmation, and writes one
     * {@code policy.assignment_changed} record per policy. The caller holds the group row lock (FOR UPDATE), so no
     * assignment to this group can be added in parallel: an assignment locks its groups FOR SHARE first.
     *
     * @return the names of the policies whose assignment ended, sorted by name
     */
    List<String> endForDeletedGroup(StorageSession session, UUID group, String groupName, ConsolePrincipal actor,
            String requestId, String address);
}
