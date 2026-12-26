package uz.classguard.audit.internal.retention;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Removal of audit records after one year (SRS §7.1 AuditEvent, D-60/4; device map 13.10; FR-ORG-005). Runs only in
 * the retention program, with the retention account; the server never deletes an audit record (FR-AUD-002/1).
 * <p>
 * For each chain (every organization, then the platform) the run takes the oldest records whose time lies strictly
 * more than {@link #KEEP} before the start of the run, at most {@value #BATCH} per transaction. In that transaction it
 * first writes the record {@value #ACTION} in the same chain, with the last removed position, its chain value and the
 * number, and then deletes the records up to that position. The daily check starts the remaining chain at that value
 * ({@code ChainCheck}); a failed record deletes nothing. Positions only grow with time, so the removed records are
 * always the beginning of the chain. Running twice has no further effect (FR-ORG-005/2). Empty month parts stay (the
 * removal of parts waits for K-19).
 */
public final class AuditRetention {

    /** SRS §7.1 AuditEvent: 1 year, a temporary technical rule until D-15 is answered. */
    public static final Duration KEEP = Duration.ofDays(365);
    /** The same action as {@code ChainCheck.REMOVED_ACTION}. */
    public static final String ACTION = "audit.records_removed";
    static final int BATCH = 10_000;
    static final int ORGANIZATION_PAGE = 500;

    /** Totals of one run. */
    public record Outcome(long removed, int chainsWithRemovals) {
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;

    public AuditRetention(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    public Outcome run() {
        Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS).minus(KEEP);
        long removed = 0;
        int chains = 0;
        UUID after = null;
        List<UUID> page;
        do {
            UUID cursor = after;
            page = storage.inPlatform(Access.READ_ONLY, s -> s.query("SELECT organization_id FROM"
                    + " lookup.organization_ids(?, ?)", cursor, ORGANIZATION_PAGE)).stream()
                    .map(r -> r.getUuid("organization_id")).toList();
            for (UUID id : page) {
                OrganizationId organization = new OrganizationId(id);
                long n = chain(before, work -> storage.inOrganization(organization, Access.READ_WRITE, work),
                        "audit.organization_record", true);
                removed += n;
                chains += n > 0 ? 1 : 0;
                after = id;
            }
        } while (page.size() == ORGANIZATION_PAGE);
        long platform = chain(before, work -> storage.inPlatform(Access.READ_WRITE, work), "audit.platform_record",
                false);
        removed += platform;
        chains += platform > 0 ? 1 : 0;
        return new Outcome(removed, chains);
    }

    private interface Transaction {
        int run(uz.classguard.platform.api.Work<Integer> work);
    }

    private long chain(Instant before, Transaction transaction, String table, boolean organization) {
        long removed = 0;
        int batch;
        do {
            batch = transaction.run(s -> removeBatch(s, table, organization, before));
            removed += batch;
        } while (batch == BATCH);
        return removed;
    }

    private int removeBatch(StorageSession s, String table, boolean organization, Instant before) {
        String own = organization ? " organization_id = ? AND" : "";
        Object[] owner = organization ? new Object[] {s.organization().orElseThrow()} : new Object[0];
        Optional<Row> first = s.queryOne("SELECT position FROM " + table + " WHERE" + own + " stored_at < ?"
                + " ORDER BY position LIMIT 1", with(owner, before));
        if (first.isEmpty()) {
            return 0;
        }
        long upTo = first.get().getLong("position") + BATCH - 1;
        Row last = s.queryOne("SELECT position, chain_value FROM " + table + " WHERE" + own + " stored_at < ?"
                + " AND position <= ? ORDER BY position DESC LIMIT 1", with(owner, before, upTo)).orElseThrow();
        long position = last.getLong("position");
        int count = s.queryOne("SELECT count(*) AS n FROM " + table + " WHERE" + own + " position <= ?",
                with(owner, position)).map(r -> r.getLong("n")).orElse(0L).intValue();
        TreeMap<String, String> details = new TreeMap<>();
        details.put("last_removed_position", Long.toString(position));
        details.put("last_removed_value", last.getString("chain_value"));
        details.put("removed", Integer.toString(count));
        details.put("before", before.toString());
        AuditRecord record = new AuditRecord(null, ActorKind.SYSTEM, null, null, null, ACTION, AuditResult.SUCCESS,
                "audit_log", null, null, details);
        if (organization) {
            audit.recordInOrganization(s, record);
        } else {
            audit.recordInPlatform(s, record);
        }
        int deleted = s.update("DELETE FROM " + table + " WHERE" + own + " position <= ?", with(owner, position));
        if (deleted != count) {
            throw new IllegalStateException("audit retention: removed " + deleted + ", counted " + count);
        }
        return deleted;
    }

    private static Object[] with(Object[] first, Object... more) {
        Object[] all = java.util.Arrays.copyOf(first, first.length + more.length);
        System.arraycopy(more, 0, all, first.length, more.length);
        return all;
    }
}
