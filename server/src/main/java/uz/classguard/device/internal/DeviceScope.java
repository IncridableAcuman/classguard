package uz.classguard.device.internal;

import java.util.UUID;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.StorageSession;

/**
 * Room and branch level reach of devices (map sections 2.6 to 2.8, D-186): a user whose scope is limited reaches a
 * device only while it is in a room the user reaches; a device in no room is reached only with the whole
 * organization. A device out of reach is answered like a foreign one (404, empty list).
 */
final class DeviceScope {

    /**
     * Condition on {@code app.device d} for a list: the device is in a room the user reaches (named or inherited, view
     * {@code app.user_room_scope}). One placeholder: the user.
     */
    static final String IN_REACH = " AND EXISTS (SELECT 1 FROM app.room_device rs JOIN app.user_room_scope us"
            + " ON us.organization_id = rs.organization_id AND us.room_id = rs.room_id"
            + " WHERE rs.organization_id = d.organization_id AND rs.device_id = d.id AND us.user_id = ?)";

    private DeviceScope() {
    }

    static boolean limited(ConsolePrincipal p) {
        return p != null && !p.scope().organizationWide();
    }

    /** Whether the user reaches the device, read in the caller's transaction. */
    static boolean reaches(StorageSession s, ConsolePrincipal p, UUID device) {
        if (!limited(p)) {
            return true;
        }
        return s.queryOne("SELECT room_id FROM app.room_device WHERE device_id = ?", device)
                .map(r -> p.scope().reachesRoom(r.getUuid("room_id"))).orElse(false);
    }
}
