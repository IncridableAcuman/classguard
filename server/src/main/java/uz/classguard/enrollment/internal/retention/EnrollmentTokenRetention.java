package uz.classguard.enrollment.internal.retention;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;

/**
 * Deletion of enrollment tokens 30 days after their end (SRS §7.1 EnrollmentToken, FR-ORG-005, DATABASE_ARCHITECTURE
 * §3). Runs only in the retention program, with the retention account; never in the server.
 * <p>
 * <b>End of a token</b> is the moment it stopped being usable: for a used token {@code used_at}, for a cancelled token
 * {@code cancelled_at} or, if it was cancelled after its expiry, {@code expires_at}; for a token that was never used or
 * cancelled {@code expires_at}. In SQL: {@code least(expires_at, coalesce(cancelled_at, used_at, expires_at))}. A token
 * is deleted when its end lies <b>strictly more</b> than {@link #KEEP} before the start of the run (same rule as
 * {@code SignInFailureRetention}); a token whose end is exactly 30 days ago stays until the next run. An open token
 * before its expiry has its end in the future and is never deleted.
 * <p>
 * The run works in the context of one organization after the other (the row rules of the table stay in force; the
 * account cannot see other organizations' rows). For each organization, rows are deleted in batches of
 * {@link #BATCH}; each batch that deletes something writes one audit record of that organization
 * ({@code retention.enrollment_tokens_deleted}, actor "system", with the number and the time limit) in the same
 * transaction: if that record cannot be stored, nothing of the batch is deleted (FR-ORG-005, alternative flow).
 * Audit records are never deleted here. The run ends with one platform record with the totals; if that cannot be
 * stored the run fails, which the program reports with its exit code. Running twice has no further effect
 * (FR-ORG-005/2): a second run finds nothing to delete and writes only its platform record.
 * <p>
 * The value of {@link #KEEP} is the SRS §7.1 time; SRS §7.2 marks all retention times {@code PROPOSED} (OQ-027) until
 * the legal review of D-15 before the pilot.
 */
public final class EnrollmentTokenRetention {

    /** SRS §7.1 EnrollmentToken: "30 days after end". */
    public static final Duration KEEP = Duration.ofDays(30);
    static final int BATCH = 1_000;
    static final int ORGANIZATION_PAGE = 500;
    static final String END = "least(expires_at, coalesce(cancelled_at, used_at, expires_at))";
    static final String DELETE = "DELETE FROM app.enrollment_token WHERE organization_id = ? AND id IN (SELECT id"
            + " FROM app.enrollment_token WHERE organization_id = ? AND " + END + " < ? LIMIT ?)";
    static final String ORGANIZATIONS = "SELECT organization_id FROM lookup.organization_ids(?, ?)";
    static final String ACTION = "retention.enrollment_tokens_deleted";

    /** Totals of one run. */
    public record Outcome(long deleted, int organizations, int organizationsWithDeletions) {
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;

    public EnrollmentTokenRetention(Storage storage, AuditLog audit, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
    }

    /** Deletes every token whose end is more than {@link #KEEP} ago, in every organization, and records the run. */
    public Outcome run() {
        Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS).minus(KEEP);
        long deleted = 0;
        int organizations = 0;
        int withDeletions = 0;
        UUID after = null;
        List<UUID> page;
        do {
            UUID cursor = after;
            page = storage.inPlatform(Access.READ_ONLY, s -> s.query(ORGANIZATIONS, cursor, ORGANIZATION_PAGE))
                    .stream().map(r -> r.getUuid("organization_id")).toList();
            for (UUID id : page) {
                long inOrganization = runOrganization(new OrganizationId(id), before);
                organizations++;
                if (inOrganization > 0) {
                    withDeletions++;
                    deleted += inOrganization;
                }
                after = id;
            }
        } while (page.size() == ORGANIZATION_PAGE);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("deleted", Long.toString(deleted));
        details.put("before", before.toString());
        details.put("organizations", Integer.toString(organizations));
        details.put("organizations_with_deletions", Integer.toString(withDeletions));
        storage.inPlatform(Access.READ_WRITE, s -> audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM,
                null, null, null, ACTION, AuditResult.SUCCESS, null, null, null, details)));
        return new Outcome(deleted, organizations, withDeletions);
    }

    private long runOrganization(OrganizationId organization, Instant before) {
        long deleted = 0;
        int batch;
        do {
            batch = storage.inOrganization(organization, Access.READ_WRITE, s -> {
                int n = s.update(DELETE, organization, organization, before, BATCH);
                if (n > 0) {
                    TreeMap<String, String> details = new TreeMap<>();
                    details.put("deleted", Integer.toString(n));
                    details.put("before", before.toString());
                    audit.recordInOrganization(s, new AuditRecord(null, ActorKind.SYSTEM, null, null, null, ACTION,
                            AuditResult.SUCCESS, null, null, null, details));
                }
                return n;
            });
            deleted += batch;
        } while (batch == BATCH);
        return deleted;
    }
}
