package uz.classguard.device.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/** {@link RoomReach} on the room table (change file 0021). */
public class DeviceRoomReach implements RoomReach {

    static final int MAX_ROOMS = 500;

    @Override
    public Map<UUID, String> lockExisting(StorageSession session, Collection<UUID> rooms) {
        // FOR UPDATE, not FOR SHARE: two transactions that assign one room in parallel queue here, so the second
        // sees the first one's row and moves it instead of failing on the room's primary key (23505).
        return names(session, rooms, " FOR UPDATE");
    }

    @Override
    public Map<UUID, String> names(StorageSession session, Collection<UUID> rooms) {
        return names(session, rooms, "");
    }

    private static Map<UUID, String> names(StorageSession session, Collection<UUID> rooms, String lock) {
        if (rooms.isEmpty()) {
            return Map.of();
        }
        if (rooms.size() > MAX_ROOMS) {
            throw new IllegalArgumentException("too many rooms");
        }
        List<UUID> ids = new ArrayList<>(rooms);
        Map<UUID, String> found = new LinkedHashMap<>();
        for (Row r : session.query("SELECT id, name FROM app.room WHERE id IN ("
                + String.join(", ", Collections.nCopies(ids.size(), "?")) + ") ORDER BY id" + lock, ids.toArray())) {
            found.put(r.getUuid("id"), r.getString("name"));
        }
        return Collections.unmodifiableMap(found);
    }
}
