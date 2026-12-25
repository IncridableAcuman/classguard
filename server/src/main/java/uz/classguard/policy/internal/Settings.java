package uz.classguard.policy.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The defined settings of the MVP (FR-POL-001 main flow 2, criterion 1: at most three): firewall on, and the
 * screen-lock time from 1 to 60 minutes. A setting that is absent is not managed by this policy. Firewall has only the
 * value "on" ({@code true}): turning a firewall off is not a defined setting.
 */
public record Settings(Boolean firewall, Integer screenLockMinutes) {

    public static final String FIREWALL = "firewall";
    public static final String SCREEN_LOCK = "screenLockMinutes";
    public static final Settings NONE = new Settings(null, null);

    public Settings {
        if (firewall != null && !firewall) {
            throw new PolicyInvalid("settings." + FIREWALL);
        }
        if (screenLockMinutes != null && (screenLockMinutes < 1 || screenLockMinutes > 60)) {
            throw new PolicyInvalid("settings." + SCREEN_LOCK);
        }
    }

    /**
     * Reads the settings object of a request. An unknown setting or a value of the wrong type or range is 422 with
     * the field {@code settings.<name>} (AT-060); {@code null} for a setting means "not managed".
     */
    public static Settings parse(Map<String, Object> values) {
        if (values == null) {
            return NONE;
        }
        Boolean firewall = null;
        Integer lock = null;
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Object value = e.getValue();
            switch (e.getKey()) {
                case FIREWALL -> {
                    if (value != null && !(value instanceof Boolean)) {
                        throw new PolicyInvalid("settings." + FIREWALL);
                    }
                    firewall = (Boolean) value;
                }
                case SCREEN_LOCK -> {
                    if (value != null && !(value instanceof Integer)) {
                        throw new PolicyInvalid("settings." + SCREEN_LOCK);
                    }
                    lock = (Integer) value;
                }
                default -> throw new PolicyInvalid("settings." + e.getKey());
            }
        }
        return new Settings(firewall, lock);
    }

    public boolean isEmpty() {
        return firewall == null && screenLockMinutes == null;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(FIREWALL, firewall);
        map.put(SCREEN_LOCK, screenLockMinutes);
        return map;
    }

    /** One difference between two versions (FR-POL-001/4 "what changed"); {@code null} means "not managed". */
    public record Change(String setting, Object before, Object after) {
    }

    public static List<Change> changes(Settings before, Settings after) {
        Settings from = before == null ? NONE : before;
        List<Change> changes = new ArrayList<>();
        if (!Objects.equals(from.firewall, after.firewall)) {
            changes.add(new Change(FIREWALL, from.firewall, after.firewall));
        }
        if (!Objects.equals(from.screenLockMinutes, after.screenLockMinutes)) {
            changes.add(new Change(SCREEN_LOCK, from.screenLockMinutes, after.screenLockMinutes));
        }
        return List.copyOf(changes);
    }

    /** Short text for audit details, for example {@code firewall=on screenLockMinutes=10}. */
    public String describe() {
        if (isEmpty()) {
            return "none";
        }
        StringBuilder text = new StringBuilder();
        if (firewall != null) {
            text.append("firewall=on");
        }
        if (screenLockMinutes != null) {
            text.append(text.isEmpty() ? "" : " ").append("screenLockMinutes=").append(screenLockMinutes);
        }
        return text.toString();
    }
}
