package uz.classguard.audit.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * The daily check of FR-AUD-002 (main flow 3) for one chain. It reads the records in the order of their positions,
 * computes each value again from the stored columns ({@link ChainValue}), and checks that
 * <ul>
 * <li>positions go on without gap or repetition, also over the boundary of two month parts;</li>
 * <li>each record names the value of the record before it, and its own value is the computed one;</li>
 * <li>the first remaining record starts the chain ({@link ChainValue#GENESIS}) or follows the last position that
 * retention removed ({@link #REMOVED_ACTION} with {@code last_removed_position} and {@code last_removed_value});</li>
 * <li>the last record is the state of the chain;</li>
 * <li>every value saved outside whose record still exists equals the record, and none is newer than the chain.</li>
 * </ul>
 * Records newer than the last outside value are not protected against a recomputed chain (FR-AUD-002 security). The
 * check reads in short read-only transactions of {@value #BATCH} records and stops at the state it read first, so
 * new records do not disturb it.
 */
public final class ChainCheck {

    /** The record retention writes when it removes the oldest records of a chain (FR-ORG-005, FR-AUD-002/4). */
    public static final String REMOVED_ACTION = "audit.records_removed";
    static final int BATCH = 2_000;
    /** Findings named per chain; more are only counted. */
    static final int NAMED = 20;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** One finding: the scope, the position and what is wrong. */
    public record Problem(String scope, long position, String kind) {
    }

    /** The result of one chain. */
    public record Result(String scope, long records, int outsideCompared, int problemCount, List<Problem> problems) {
    }

    private final Storage storage;

    public ChainCheck(Storage storage) {
        this.storage = storage;
    }

    /**
     * @param organization the chain of this organization, or {@code null} for the platform chain
     * @param outside the values saved outside for this chain (any order)
     */
    public Result verify(OrganizationId organization, List<ChainAnchors.Anchor> outside) {
        String scope = organization == null ? "platform" : "organization:" + organization.value();
        String table = organization == null ? "audit.platform_record" : "audit.organization_record";
        Row head = read(organization, s -> organization == null
                ? s.queryOne("SELECT last_position, last_value FROM app.platform_chain").orElseThrow()
                : s.queryOne("SELECT last_position, last_value FROM app.organization_chain WHERE organization_id = ?",
                        organization).orElseThrow());
        long headPosition = head.getLong("last_position");
        String headValue = head.getString("last_value");
        Map<Long, String> wanted = new HashMap<>();
        for (ChainAnchors.Anchor a : outside) {
            wanted.merge(a.position(), a.value(), (x, y) -> x.equals(y) ? x : "conflict");
        }
        Map<Long, String> found = new HashMap<>();
        Findings findings = new Findings(scope);
        long records = 0;
        Long first = null;
        long expected = 0;
        String previous = null;
        long after = 0;
        while (after < headPosition) {
            long from = after;
            List<Row> page = read(organization, s -> s.query("SELECT id, position, stored_at, request_id, actor_kind,"
                    + " actor_id, actor_name, network_address, action, result, target_kind, target_id, target_name,"
                    + " details::text AS details, previous_value, chain_value FROM " + table
                    + " WHERE position > ? AND position <= ? ORDER BY position, stored_at LIMIT ?", from, headPosition,
                    BATCH));
            if (page.isEmpty()) {
                break;
            }
            for (Row r : page) {
                long position = r.getLong("position");
                records++;
                if (first == null) {
                    first = position;
                    previous = start(organization, table, position, findings);
                    expected = position;
                }
                if (position != expected) {
                    findings.add(expected, position < expected ? "position_repeated" : "position_missing");
                }
                if (previous != null && !previous.equals(r.getString("previous_value"))) {
                    findings.add(position, "link_broken");
                }
                String value = computed(scope, r);
                if (!value.equals(r.getString("chain_value"))) {
                    findings.add(position, "value_changed");
                }
                if (wanted.containsKey(position)) {
                    found.put(position, r.getString("chain_value"));
                }
                previous = r.getString("chain_value");
                expected = position + 1;
                after = position;
            }
            if (page.size() < BATCH) {
                break;
            }
        }
        long last = expected - 1;
        if (headPosition > 0 && first == null) {
            findings.add(headPosition, "records_missing");
        } else if (headPosition > 0 && (last != headPosition || !headValue.equals(previous))) {
            findings.add(headPosition, last < headPosition ? "records_missing" : "state_changed");
        }
        int compared = 0;
        for (Map.Entry<Long, String> w : new TreeMap<>(wanted).entrySet()) {
            long position = w.getKey();
            if (first != null && position < first) {
                continue; // removed by retention: no record to compare (FR-AUD-002 main flow 3)
            }
            compared++;
            if (position > headPosition || (first == null && headPosition > 0) || !found.containsKey(position)) {
                findings.add(position, "outside_record_missing");
            } else if (!found.get(position).equals(w.getValue())) {
                findings.add(position, "outside_value_differs");
            }
        }
        return new Result(scope, records, compared, findings.count, List.copyOf(findings.named));
    }

    /** The value before the first remaining record. */
    private String start(OrganizationId organization, String table, long firstPosition, Findings findings) {
        if (firstPosition == 1) {
            return ChainValue.GENESIS;
        }
        Row removed = read(organization, s -> s.queryOne("SELECT details ->> 'last_removed_position' AS p,"
                + " details ->> 'last_removed_value' AS v FROM " + table + " WHERE action = ? ORDER BY position DESC"
                + " LIMIT 1", REMOVED_ACTION).orElse(null));
        if (removed == null || !Long.toString(firstPosition - 1).equals(removed.getString("p"))) {
            findings.add(firstPosition, "start_unknown");
            return null;
        }
        return removed.getString("v");
    }

    static String computed(String scope, Row r) {
        TreeMap<String, String> details = new TreeMap<>();
        String text = r.getString("details");
        boolean plain = true;
        try {
            Map<?, ?> map = JSON.readValue(text, Map.class);
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!(e.getValue() instanceof String v)) {
                    plain = false;
                    break;
                }
                details.put((String) e.getKey(), v);
            }
        } catch (RuntimeException e) {
            plain = false;
        }
        if (!plain) {
            return "not-a-chain-value"; // the application stores only text details
        }
        return ChainValue.of(r.getString("previous_value"), scope, r.getLong("position"), r.getUuid("id"),
                r.getInstant("stored_at"), r.getString("request_id"), r.getString("actor_kind"),
                text(r.getUuid("actor_id")), r.getString("actor_name"), r.getString("network_address"),
                r.getString("action"), r.getString("result"), r.getString("target_kind"), text(r.getUuid("target_id")),
                r.getString("target_name"), ChainValue.json(details));
    }

    private static String text(java.util.UUID id) {
        return id == null ? null : id.toString();
    }

    private <T> T read(OrganizationId organization, uz.classguard.platform.api.Work<T> work) {
        return organization == null ? storage.inPlatform(Access.READ_ONLY, work)
                : storage.inOrganization(organization, Access.READ_ONLY, work);
    }

    private static final class Findings {
        private final String scope;
        private final List<Problem> named = new ArrayList<>();
        private int count;

        Findings(String scope) {
            this.scope = scope;
        }

        void add(long position, String kind) {
            count++;
            if (named.size() < NAMED) {
                named.add(new Problem(scope, position, kind));
            }
        }
    }
}
