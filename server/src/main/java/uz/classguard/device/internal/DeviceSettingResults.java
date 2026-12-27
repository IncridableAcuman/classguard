package uz.classguard.device.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Results of the managed device settings (FR-POL-004, FR-POL-005, D-240; SRS §6.3 {@code POST /agent/v1/policy-results}).
 * <ul>
 * <li><b>Agent</b>: the device comes only from the key of the TLS connection. An active device that is not a
 * suspected copy reports up to {@value #MAX_RESULTS} results at once, each for one setting of the signed document
 * whose checksum it names: {@code applied} (only after the state was read again), {@code failed} with a reason,
 * {@code not_supported}, {@code pending}, or {@code released} when management ended and the original value is back
 * (the stored result is then removed). The latest result per setting is kept; a result whose device time is older
 * than the stored one changes nothing. A change of result, reason or version writes one history entry (not the
 * audit log, SRS §7.4).</li>
 * <li><b>Console</b> ({@code device.read} and room reach): the stored results of a device.</li>
 * </ul>
 */
public class DeviceSettingResults {

    public static final Set<String> SETTINGS = Set.of("firewall", "screenLockMinutes");
    public static final Set<String> RESULTS = Set.of("applied", "failed", "not_supported", "pending", "released");
    static final int MAX_RESULTS = 10;
    static final int MAX_REASON = 500;
    /** A device clock may run ahead a little; more is refused. */
    static final Duration CLOCK_AHEAD = Duration.ofMinutes(10);
    private static final Pattern CHECKSUM = Pattern.compile("[0-9a-f]{64}");
    private static final Map<String, String> LABEL = Map.of("firewall", "Firewall", "screenLockMinutes",
            "Screen lock");

    /** One reported result; {@code policyId} and {@code policyVersion} name the first source policy, or both null. */
    public record Reported(String setting, String result, String reason, UUID policyId, Integer policyVersion,
            Instant time) {
    }

    /** One stored result as the console shows it. */
    public record Stored(String setting, String result, String reason, String rulesChecksum, UUID policyId,
            Integer policyVersion, Instant reportedAt, Instant receivedAt) {
    }

    public sealed interface Outcome {
        record Saved(int changed) implements Outcome {
        }

        /** 409 {@code device_not_active}. */
        record NotActive() implements Outcome {
        }

        /** 401 {@code credential_refused}. */
        record Refused() implements Outcome {
        }

        /** 403 {@code organization_suspended}. */
        record Suspended() implements Outcome {
        }

        /** 422 {@code invalid_value} with the field. */
        record Invalid(String field) implements Outcome {
        }
    }

    private final Storage storage;
    private final AgentIdentity identity;

    public DeviceSettingResults(Storage storage, AgentIdentity identity) {
        this.storage = storage;
        this.identity = identity;
    }

    /** Checks the reported values; empty when acceptable, otherwise the first wrong field. */
    static Optional<String> check(String checksum, List<Reported> results) {
        if (checksum == null || !CHECKSUM.matcher(checksum).matches()) {
            return Optional.of("policyChecksum");
        }
        if (results == null || results.isEmpty() || results.size() > MAX_RESULTS) {
            return Optional.of("results");
        }
        Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < results.size(); i++) {
            Reported r = results.get(i);
            String at = "results[" + (i + 1) + "]";
            if (r == null) {
                return Optional.of(at);
            }
            if (r.setting() == null || !SETTINGS.contains(r.setting()) || !seen.add(r.setting())) {
                return Optional.of(at + ".setting");
            }
            if (r.result() == null || !RESULTS.contains(r.result())) {
                return Optional.of(at + ".result");
            }
            if (r.reason() != null && (r.reason().isBlank() || r.reason().length() > MAX_REASON
                    || r.reason().chars().anyMatch(Character::isISOControl))) {
                return Optional.of(at + ".reason");
            }
            if ("failed".equals(r.result()) && r.reason() == null) {
                return Optional.of(at + ".reason");
            }
            if ((r.policyId() == null) != (r.policyVersion() == null)
                    || (r.policyVersion() != null && r.policyVersion() < 1)) {
                return Optional.of(at + ".policyVersion");
            }
            if (r.time() == null) {
                return Optional.of(at + ".time");
            }
        }
        return Optional.empty();
    }

    public Outcome report(Object connectionCertificates, String checksum, List<Reported> results) {
        Optional<String> wrong = check(checksum, results);
        if (wrong.isPresent()) {
            return new Outcome.Invalid(wrong.get());
        }
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Outcome.Refused();
        }
        OrganizationId organization = claim.get().organization();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            switch (identity.check(s, claim.get(), false)) {
                case AgentIdentity.Check.Refused r -> {
                    return new Outcome.Refused();
                }
                case AgentIdentity.Check.Suspended x -> {
                    return new Outcome.Suspended();
                }
                case AgentIdentity.Check.Valid v -> {
                    boolean copy = s.queryOne("SELECT suspected_copy FROM app.device WHERE id = ?", v.device())
                            .map(x -> Boolean.TRUE.equals(x.getBoolean("suspected_copy"))).orElse(true);
                    if (!"active".equals(v.state()) || copy) {
                        return new Outcome.NotActive();
                    }
                    Instant now = s.queryOne("SELECT now() AS now").map(x -> x.getInstant("now"))
                            .orElseThrow(() -> new IllegalStateException("setting results: no database time"));
                    for (int i = 0; i < results.size(); i++) {
                        if (results.get(i).time().isAfter(now.plus(CLOCK_AHEAD))) {
                            return new Outcome.Invalid("results[" + (i + 1) + "].time");
                        }
                    }
                    int changed = 0;
                    for (Reported r : results) {
                        changed += store(s, organization, v.device(), checksum, r, now) ? 1 : 0;
                    }
                    return new Outcome.Saved(changed);
                }
            }
        });
    }

    private static boolean store(StorageSession s, OrganizationId organization, UUID device, String checksum,
            Reported r, Instant now) {
        Instant time = r.time().isAfter(now) ? now : r.time();
        Optional<Row> before = s.queryOne("SELECT result, reason, policy_id, policy_version, reported_at"
                + " FROM app.device_setting_result WHERE device_id = ? AND setting = ? FOR UPDATE", device,
                r.setting());
        if (before.isPresent() && before.get().getInstant("reported_at").isAfter(time)) {
            return false;
        }
        String label = LABEL.get(r.setting());
        if ("released".equals(r.result())) {
            if (before.isEmpty()) {
                return false;
            }
            s.update("DELETE FROM app.device_setting_result WHERE device_id = ? AND setting = ?", device,
                    r.setting());
            history(s, organization, device, now, label + " is no longer managed; the original value is back.");
            return true;
        }
        String reason = r.reason() == null ? null : r.reason().strip();
        if (before.isEmpty()) {
            s.update("INSERT INTO app.device_setting_result (organization_id, device_id, setting, result, reason,"
                    + " rules_checksum, policy_id, policy_version, reported_at, received_at)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", organization, device, r.setting(), r.result(), reason,
                    checksum, r.policyId(), r.policyVersion(), time, now);
        } else {
            s.update("UPDATE app.device_setting_result SET result = ?, reason = ?, rules_checksum = ?, policy_id = ?,"
                    + " policy_version = ?, reported_at = ?, received_at = ? WHERE device_id = ? AND setting = ?",
                    r.result(), reason, checksum, r.policyId(), r.policyVersion(), time, now, device, r.setting());
            Row b = before.get();
            Long version = b.getLong("policy_version");
            if (b.getString("result").equals(r.result()) && Objects.equals(b.getString("reason"), reason)
                    && Objects.equals(b.getUuid("policy_id"), r.policyId())
                    && Objects.equals(version == null ? null : version.intValue(), r.policyVersion())) {
                return false;
            }
        }
        history(s, organization, device, now, summary(label, r.result(), reason, r.policyVersion()));
        return true;
    }

    static String summary(String label, String result, String reason, Integer version) {
        String text = label + ": " + result.replace('_', ' ') + (version == null ? "" : " (policy version " + version
                + ")") + (reason == null ? "" : " — " + reason);
        return text.length() > 500 ? text.substring(0, 499) + "…" : text + ".";
    }

    private static void history(StorageSession s, OrganizationId organization, UUID device, Instant now,
            String summary) {
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, 'setting_result', ?)", organization, UUID.randomUUID(), device, now, summary);
    }

    /** The stored results of a device the reader reaches; empty for a foreign or unreached device. */
    public Optional<List<Stored>> read(ConsolePrincipal reader, UUID device) {
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> {
            if (s.queryOne("SELECT id FROM app.device WHERE id = ?", device).isEmpty()
                    || !DeviceScope.reaches(s, reader, device)) {
                return Optional.<List<Stored>>empty();
            }
            List<Stored> items = new ArrayList<>();
            for (Row r : s.query("SELECT setting, result, reason, rules_checksum, policy_id, policy_version,"
                    + " reported_at, received_at FROM app.device_setting_result WHERE device_id = ? ORDER BY setting",
                    device)) {
                Long version = r.getLong("policy_version");
                items.add(new Stored(r.getString("setting"), r.getString("result"), r.getString("reason"),
                        r.getString("rules_checksum"), r.getUuid("policy_id"),
                        version == null ? null : version.intValue(), r.getInstant("reported_at"),
                        r.getInstant("received_at")));
            }
            return Optional.of(List.copyOf(items));
        });
    }

    /** The answer fields of one stored result. */
    public static Map<String, Object> answer(Stored r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("setting", r.setting());
        m.put("result", r.result());
        m.put("reason", r.reason());
        m.put("checksum", r.rulesChecksum());
        m.put("policyId", r.policyId() == null ? null : r.policyId().toString());
        m.put("policyVersion", r.policyVersion());
        m.put("time", r.reportedAt().toString());
        m.put("receivedAt", r.receivedAt().toString());
        return m;
    }
}
