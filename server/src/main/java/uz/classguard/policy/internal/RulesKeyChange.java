package uz.classguard.policy.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Key change of the rules signing key (map 7.17, D-249). The server administrator sets the next key beside the current
 * one: the current key goes on signing and every document announces the next key, which the agents keep. Each agent
 * names the keys it trusts with every rules request; this class keeps the last list per device and counts, for the
 * Platform Operator, how many computers seen in the last 7 days already trust the next key. When all do, the
 * administrator makes the next key the current one; the agents switch at their next document.
 */
@Service
public class RulesKeyChange {

    static final Duration SEEN = Duration.ofDays(7);
    static final Duration REWRITE = Duration.ofHours(1);
    private static final Pattern ID = Pattern.compile("[0-9a-f]{16}");

    /** What the operator sees; {@code nextKeyId} is null outside a key change. */
    public record Status(boolean signing, String keyId, String nextKeyId, long computers, long trustCurrent,
            long trustNext, long notReporting) {
    }

    private final Storage storage;
    private final RulesSigningKey key;
    private final Clock clock;

    public RulesKeyChange(Storage storage, RulesSigningKey key) {
        this.storage = storage;
        this.key = key;
        this.clock = Clock.systemUTC();
    }

    /**
     * Keeps the trusted key ids of a device from the agent's header, in the caller's transaction; rewritten only when
     * the list changes or after an hour. A missing or malformed header (older agents) keeps nothing.
     */
    static void record(StorageSession s, OrganizationId organization, UUID device, String header, Instant now) {
        if (header == null || header.length() > 100) {
            return;
        }
        List<String> ids = Arrays.stream(header.split(",")).map(String::strip).map(v -> v.toLowerCase(java.util.Locale.ROOT))
                .filter(v -> !v.isEmpty()).distinct().toList();
        if (ids.isEmpty() || ids.size() > 4 || !ids.stream().allMatch(v -> ID.matcher(v).matches())) {
            return;
        }
        s.update("INSERT INTO app.device_rules_key (organization_id, device_id, key_ids, reported_at)"
                + " VALUES (?, ?, ?, ?) ON CONFLICT (organization_id, device_id) DO UPDATE SET"
                + " key_ids = excluded.key_ids, reported_at = excluded.reported_at"
                + " WHERE app.device_rules_key.key_ids IS DISTINCT FROM excluded.key_ids"
                + " OR app.device_rules_key.reported_at < excluded.reported_at - interval '1 hour'",
                organization, device, String.join(",", ids), now);
    }

    /** Counts over every organization: computers that fetched rules in the last 7 days and which keys they trust. */
    public Status status() {
        if (!key.available()) {
            return new Status(false, null, null, 0, 0, 0, 0);
        }
        String current = key.keyId();
        String next = key.nextKeyId();
        Instant since = clock.instant().minus(SEEN);
        long computers = 0;
        long trustCurrent = 0;
        long trustNext = 0;
        long silent = 0;
        UUID after = null;
        while (true) {
            UUID from = after;
            List<Row> page = storage.inPlatform(Access.READ_ONLY,
                    s -> s.query("SELECT organization_id FROM lookup.organization_list(?, ?)", from, 200));
            for (Row r : page) {
                long[] counts = storage.inOrganization(new OrganizationId(r.getUuid("organization_id")),
                        Access.READ_ONLY, s -> {
                            Row c = s.queryOne("SELECT count(*) AS seen,"
                                    + " count(*) FILTER (WHERE (',' || key_ids || ',') LIKE ?) AS trust_current,"
                                    + " count(*) FILTER (WHERE (',' || key_ids || ',') LIKE ?) AS trust_next"
                                    + " FROM app.device_rules_key WHERE reported_at > ?", "%," + current + ",%",
                                    "%," + (next == null ? "-" : next) + ",%", since).orElseThrow();
                            // Active computers that never named their keys run an agent from before the key change.
                            Row d = s.queryOne("SELECT count(*) AS silent FROM app.device d WHERE d.state = 'active'"
                                    + " AND NOT EXISTS (SELECT 1 FROM app.device_rules_key k WHERE k.device_id = d.id"
                                    + " AND k.reported_at > ?)", since).orElseThrow();
                            return new long[] {c.getLong("seen"), c.getLong("trust_current"), c.getLong("trust_next"),
                                    d.getLong("silent")};
                        });
                computers += counts[0];
                trustCurrent += counts[1];
                trustNext += counts[2];
                silent += counts[3];
            }
            if (page.size() < 200) {
                break;
            }
            after = page.get(page.size() - 1).getUuid("organization_id");
        }
        return new Status(true, current, next, computers, trustCurrent, trustNext, silent);
    }
}
