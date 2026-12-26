package uz.classguard.device.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.device.api.GroupReach;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/** {@link GroupReach} on the device tables (change file 0014). */
public class DeviceGroupReach implements GroupReach {

    /** One statement checks at most this many groups; policy sends at most 100 (FR-POL-002). */
    static final int MAX_GROUPS = 500;

    @Override
    public Map<UUID, String> lockExisting(StorageSession session, Collection<UUID> groups) {
        return names(session, groups, " FOR SHARE");
    }

    @Override
    public Map<UUID, String> names(StorageSession session, Collection<UUID> groups) {
        return names(session, groups, "");
    }

    private static Map<UUID, String> names(StorageSession session, Collection<UUID> groups, String lock) {
        if (groups.isEmpty()) {
            return Map.of();
        }
        if (groups.size() > MAX_GROUPS) {
            throw new IllegalArgumentException("too many groups");
        }
        List<UUID> ids = new ArrayList<>(groups);
        List<Row> rows = session.query("SELECT id, name FROM app.device_group WHERE id IN (" + marks(ids.size())
                + ") ORDER BY id" + lock, ids.toArray());
        Map<UUID, String> found = new LinkedHashMap<>();
        for (Row r : rows) {
            found.put(r.getUuid("id"), r.getString("name"));
        }
        return Collections.unmodifiableMap(found);
    }

    @Override
    public Map<String, Long> reachBySystem(StorageSession session, Set<UUID> groups) {
        if (groups.isEmpty()) {
            return Map.of();
        }
        if (groups.size() > MAX_GROUPS) {
            throw new IllegalArgumentException("too many groups");
        }
        List<UUID> ids = new ArrayList<>(groups);
        List<Row> rows = session.query("SELECT d.os, count(*) AS devices FROM app.device d"
                + " WHERE d.state IN ('pending', 'active') AND EXISTS (SELECT 1 FROM app.device_group_member m"
                + " WHERE m.organization_id = d.organization_id AND m.device_id = d.id AND m.group_id IN ("
                + marks(ids.size()) + ")) GROUP BY d.os ORDER BY d.os", ids.toArray());
        Map<String, Long> reach = new TreeMap<>();
        for (Row r : rows) {
            reach.put(r.getString("os"), r.getLong("devices"));
        }
        return Collections.unmodifiableMap(reach);
    }

    @Override
    public Set<UUID> groupsOf(StorageSession session, UUID device) {
        Set<UUID> found = new java.util.HashSet<>();
        for (Row r : session.query("SELECT group_id FROM app.device_group_member WHERE device_id = ?", device)) {
            found.add(r.getUuid("group_id"));
        }
        return Set.copyOf(found);
    }

    @Override
    public Map<UUID, Set<UUID>> memberships(StorageSession session) {
        Map<UUID, Set<UUID>> found = new java.util.HashMap<>();
        for (Row r : session.query("SELECT device_id, group_id FROM app.device_group_member")) {
            found.computeIfAbsent(r.getUuid("device_id"), d -> new java.util.HashSet<>()).add(r.getUuid("group_id"));
        }
        found.replaceAll((d, groups) -> Set.copyOf(groups));
        return Collections.unmodifiableMap(found);
    }

    private static String marks(int count) {
        return String.join(", ", Collections.nCopies(count, "?"));
    }
}
