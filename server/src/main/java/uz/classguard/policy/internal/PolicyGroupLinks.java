package uz.classguard.policy.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.GroupPolicies;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * The policy side of {@link GroupPolicies} (FR-DEV-007, SRS §6.3). Only policies that are not archived can have
 * assignments (an archive needs none), so every name is unique in the organization.
 */
public class PolicyGroupLinks implements GroupPolicies {

    static final int MAX_GROUPS = 500;

    private final AuditLog audit;

    public PolicyGroupLinks(AuditLog audit) {
        this.audit = audit;
    }

    @Override
    public Map<UUID, List<String>> assigned(StorageSession session, Collection<UUID> groups) {
        if (groups.isEmpty()) {
            return Map.of();
        }
        if (groups.size() > MAX_GROUPS) {
            throw new IllegalArgumentException("group policies: at most " + MAX_GROUPS + " groups");
        }
        Map<UUID, List<String>> found = new LinkedHashMap<>();
        for (Row r : session.query("SELECT a.group_id, p.name FROM app.policy_assignment a JOIN app.policy p"
                + " ON p.organization_id = a.organization_id AND p.id = a.policy_id WHERE a.group_id IN ("
                + String.join(", ", Collections.nCopies(groups.size(), "?")) + ") ORDER BY lower(p.name), p.id",
                groups.toArray())) {
            found.computeIfAbsent(r.getUuid("group_id"), g -> new ArrayList<>()).add(r.getString("name"));
        }
        found.replaceAll((g, names) -> List.copyOf(names));
        return found;
    }

    @Override
    public List<String> endForDeletedGroup(StorageSession session, UUID group, String groupName,
            ConsolePrincipal actor, String requestId, String address) {
        List<Row> rows = session.query("DELETE FROM app.policy_assignment a USING app.policy p"
                + " WHERE a.group_id = ? AND p.organization_id = a.organization_id AND p.id = a.policy_id"
                + " RETURNING p.id, p.name", group);
        List<Row> sorted = new ArrayList<>(rows);
        sorted.sort((x, y) -> x.getString("name").compareToIgnoreCase(y.getString("name")));
        List<String> names = new ArrayList<>();
        for (Row r : sorted) {
            String name = r.getString("name");
            names.add(name);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("groups_added", "0");
            details.put("groups_removed", "1");
            details.put("reason", "group_deleted");
            details.put("group", groupName);
            audit.recordInOrganization(session, new AuditRecord(requestId, ActorKind.USER, actor.actor(),
                    actor.actorName(), address, "policy.assignment_changed", AuditResult.SUCCESS, "policy",
                    r.getUuid("id"), name.length() > 200 ? name.substring(0, 200) : name, details));
        }
        return List.copyOf(names);
    }
}
