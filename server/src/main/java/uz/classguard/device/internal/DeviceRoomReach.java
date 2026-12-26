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

    @Override
    public java.util.Optional<Placement> placement(StorageSession session, UUID device) {
        return session.queryOne(PLACEMENT + " WHERE d.id = ?", device).map(DeviceRoomReach::placement);
    }

    @Override
    public java.util.List<Placement> inRoom(StorageSession session, UUID room) {
        return session.query(PLACEMENT + " WHERE r.id = ? ORDER BY d.name, d.id", room).stream()
                .map(DeviceRoomReach::placement).toList();
    }

    @Override
    public java.util.List<Placement> receiving(StorageSession session) {
        return session.query(PLACEMENT + " WHERE d.state IN ('pending', 'active') ORDER BY lower(d.name), d.id")
                .stream().map(DeviceRoomReach::placement).toList();
    }

    @Override
    public Map<UUID, String> branches(StorageSession session) {
        Map<UUID, String> found = new LinkedHashMap<>();
        for (Row r : session.query("SELECT id, name FROM app.branch ORDER BY lower(name), id")) {
            found.put(r.getUuid("id"), r.getString("name"));
        }
        return Collections.unmodifiableMap(found);
    }

    @Override
    public java.util.Optional<String> lockBranch(StorageSession session, UUID branch) {
        return session.queryOne("SELECT name FROM app.branch WHERE id = ? FOR SHARE", branch)
                .map(r -> r.getString("name"));
    }

    private static final String PLACEMENT = "SELECT d.id, d.name, d.state, r.id AS room_id, r.name AS room_name,"
            + " d.last_seen_at, d.session_account, d.session_account_admin, d.applied_rules_checksum,"
            + " d.applied_rules_at, b.id AS branch_id, b.name AS branch_name FROM app.device d"
            + " LEFT JOIN app.room_device m ON m.organization_id = d.organization_id AND m.device_id = d.id"
            + " LEFT JOIN app.room r ON r.organization_id = m.organization_id AND r.id = m.room_id"
            + " LEFT JOIN app.branch b ON b.organization_id = r.organization_id AND b.id = r.branch_id";

    private static Placement placement(uz.classguard.platform.api.Row r) {
        return new Placement(r.getUuid("id"), r.getString("name"), r.getString("state"), r.getUuid("room_id"),
                r.getString("room_name"), r.getInstant("last_seen_at"), r.getString("session_account"),
                r.getBoolean("session_account_admin"), r.getString("applied_rules_checksum"),
                r.getInstant("applied_rules_at"), r.getUuid("branch_id"), r.getString("branch_name"));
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
