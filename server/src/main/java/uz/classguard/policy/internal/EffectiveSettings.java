package uz.classguard.policy.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * The effective device settings of one device (FR-POL-002/2, FR-POL-003/1, D-152, D-240): the current published
 * versions of the policies that are assigned to a static group the device belongs to (archived policies and
 * policies without a published version give nothing). With several policies the stricter value wins: firewall on, the
 * shortest screen-lock time (AC-12.5). Every policy that gives the winning value is named as a source, sorted by name
 * then identity, with its version (D-152 variant A). A setting no policy manages is absent.
 * <p>
 * The result goes into the signed rules document under {@code settings} ({@link EffectiveRules}), so its checksum,
 * which the heartbeat compares, covers settings, values and the source policy and version of each (FR-POL-003/1).
 */
public final class EffectiveSettings {

    public static final String FIREWALL = Settings.FIREWALL;
    public static final String SCREEN_LOCK = Settings.SCREEN_LOCK;

    /** One policy version that gives a setting its value. */
    public record Source(UUID policyId, String name, int version) {
    }

    /** One managed setting: its winning value and the policies that give it. */
    public record Setting(Object value, List<Source> sources) {
    }

    private EffectiveSettings() {
    }

    /** The managed settings by name (firewall, screenLockMinutes), in the caller's organization transaction. */
    public static Map<String, Setting> of(StorageSession s, UUID device) {
        List<Row> rows = s.query("SELECT DISTINCT p.id, p.name, v.version, v.firewall, v.screen_lock_minutes"
                + " FROM app.device_group_member m"
                + " JOIN app.policy_assignment a ON a.organization_id = m.organization_id AND a.group_id = m.group_id"
                + " JOIN app.policy p ON p.organization_id = a.organization_id AND p.id = a.policy_id"
                + " JOIN app.policy_version v ON v.organization_id = p.organization_id AND v.policy_id = p.id"
                + " AND v.version = p.current_version"
                + " WHERE m.device_id = ? AND p.archived_at IS NULL", device);
        Map<String, Setting> settings = new TreeMap<>();
        List<Source> firewall = new ArrayList<>();
        Integer shortest = null;
        List<Source> lock = new ArrayList<>();
        for (Row r : rows) {
            Source source = new Source(r.getUuid("id"), r.getString("name"), r.getLong("version").intValue());
            if (Boolean.TRUE.equals(r.getBoolean("firewall"))) {
                firewall.add(source);
            }
            Long minutes = r.getLong("screen_lock_minutes");
            if (minutes != null) {
                int m = minutes.intValue();
                if (shortest == null || m < shortest) {
                    shortest = m;
                    lock.clear();
                }
                if (m == shortest) {
                    lock.add(source);
                }
            }
        }
        if (!firewall.isEmpty()) {
            settings.put(FIREWALL, new Setting(true, sorted(firewall)));
        }
        if (shortest != null) {
            settings.put(SCREEN_LOCK, new Setting(shortest, sorted(lock)));
        }
        return settings;
    }

    private static List<Source> sorted(List<Source> sources) {
        return sources.stream().sorted(Comparator.comparing(Source::name).thenComparing(Source::policyId)).toList();
    }

    /** The settings as they go into the canonical, signed document. */
    static Map<String, Object> document(Map<String, Setting> settings) {
        Map<String, Object> out = new TreeMap<>();
        settings.forEach((name, setting) -> {
            Map<String, Object> item = new TreeMap<>();
            item.put("value", setting.value());
            item.put("sources", setting.sources().stream().map(src -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("policyId", src.policyId().toString());
                m.put("name", src.name());
                m.put("version", src.version());
                return (Object) m;
            }).toList());
            out.put(name, item);
        });
        return out;
    }
}
