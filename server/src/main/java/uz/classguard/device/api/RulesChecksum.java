package uz.classguard.device.api;

import java.util.Optional;
import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

/**
 * The checksum of the signed rules a device would get now (classroom track C-4 and C-6), defined here for the
 * heartbeat and implemented by the policy module: the heartbeat answers {@code policyChanged} when the agent reports
 * another checksum, so a rule change reaches the computer within one heartbeat (CT-3, D-157).
 */
public interface RulesChecksum {

    /** No rules are delivered (no policy module, or no signing key): the heartbeat never says policyChanged. */
    RulesChecksum NONE = (session, organization, device) -> Optional.empty();

    /** The current checksum inside the caller's organization transaction; empty while rules are not delivered. */
    Optional<String> current(StorageSession session, OrganizationId organization, UUID device);
}
