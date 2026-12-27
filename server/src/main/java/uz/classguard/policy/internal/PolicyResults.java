package uz.classguard.policy.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * Results of one policy on the devices it reaches (FR-POL-004, SRS §6.3 {@code GET /api/v1/policies/{id}/results},
 * D-240, D-153): every active device that is not a suspected copy in a group the policy is assigned to ("eligible"),
 * with each setting the current published version manages and the device's latest result for it as the agent reported
 * it (applied, failed, not supported, pending); no result yet is {@code pending}. The version is the one the result
 * names, so an older version shows that the device has not reported the current one yet.
 */
public class PolicyResults {

    public static final Set<String> RESULTS = Set.of("applied", "failed", "not_supported", "pending");
    static final int PAGE = 100;

    /** One row: a device, a setting and its result. */
    public record Item(UUID deviceId, String deviceName, String setting, String result, String reason,
            Integer version, Instant time) {
    }

    public record Page(int currentVersion, List<Item> items, String nextCursor) {
    }

    private final Storage storage;

    public PolicyResults(Storage storage) {
        this.storage = storage;
    }

    /**
     * Empty for an unknown or archived policy; a policy without a published version has no rows.
     *
     * @throws PolicyInvalid for a wrong {@code result} or {@code cursor}
     */
    public Optional<Page> list(ConsolePrincipal reader, UUID policy, String result, String cursor) {
        if (result != null && !RESULTS.contains(result)) {
            throw new PolicyInvalid("result");
        }
        int offset;
        try {
            offset = cursor == null ? 0 : Integer.parseInt(cursor);
        } catch (NumberFormatException e) {
            throw new PolicyInvalid("cursor");
        }
        if (offset < 0 || offset > 1_000_000) {
            throw new PolicyInvalid("cursor");
        }
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> {
            Optional<Row> p = s.queryOne("SELECT p.current_version, v.firewall, v.screen_lock_minutes FROM app.policy p"
                    + " LEFT JOIN app.policy_version v ON v.organization_id = p.organization_id AND v.policy_id = p.id"
                    + " AND v.version = p.current_version WHERE p.id = ? AND p.archived_at IS NULL", policy);
            if (p.isEmpty()) {
                return Optional.<Page>empty();
            }
            Long current = p.get().getLong("current_version");
            List<String> settings = new ArrayList<>();
            if (Boolean.TRUE.equals(p.get().getBoolean("firewall"))) {
                settings.add(Settings.FIREWALL);
            }
            if (p.get().getLong("screen_lock_minutes") != null) {
                settings.add(Settings.SCREEN_LOCK);
            }
            if (current == null || settings.isEmpty()) {
                return Optional.of(new Page(current == null ? 0 : current.intValue(), List.of(), null));
            }
            String filter = result == null ? "" : "pending".equals(result) ? " AND coalesce(r.result, 'pending') = ?"
                    : " AND r.result = ?";
            List<Object> values = new ArrayList<>();
            values.add("{" + String.join(",", settings) + "}");
            values.add(policy);
            if (result != null) {
                values.add(result);
            }
            values.add(PAGE + 1);
            values.add(offset);
            List<Row> rows = s.query("SELECT d.id, d.name, x.setting, coalesce(r.result, 'pending') AS result,"
                    + " r.reason, r.policy_version, r.reported_at FROM app.device d"
                    + " CROSS JOIN unnest(CAST(? AS text[])) AS x(setting)"
                    + " LEFT JOIN app.device_setting_result r ON r.organization_id = d.organization_id"
                    + " AND r.device_id = d.id AND r.setting = x.setting"
                    + " WHERE d.state = 'active' AND NOT d.suspected_copy AND EXISTS (SELECT 1"
                    + " FROM app.device_group_member m JOIN app.policy_assignment a ON a.organization_id ="
                    + " m.organization_id AND a.group_id = m.group_id WHERE m.organization_id = d.organization_id"
                    + " AND m.device_id = d.id AND a.policy_id = ?)" + filter
                    + " ORDER BY lower(d.name), d.id, x.setting LIMIT ? OFFSET ?", values.toArray());
            List<Item> items = new ArrayList<>();
            for (Row r : rows.subList(0, Math.min(PAGE, rows.size()))) {
                Long version = r.getLong("policy_version");
                items.add(new Item(r.getUuid("id"), r.getString("name"), r.getString("setting"),
                        r.getString("result"), r.getString("reason"), version == null ? null : version.intValue(),
                        r.getInstant("reported_at")));
            }
            String next = rows.size() > PAGE ? Integer.toString(offset + PAGE) : null;
            return Optional.of(new Page(current.intValue(), List.copyOf(items), next));
        });
    }
}
