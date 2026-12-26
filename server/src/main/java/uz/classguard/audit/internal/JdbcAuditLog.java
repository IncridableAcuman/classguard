package uz.classguard.audit.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.StoredAuditRecord;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/**
 * Audit log on the tables of change file 0003: records in {@code audit.*_record} (divided by month, read and add
 * only), chain state in {@code app.*_chain} (locked with FOR UPDATE for each record). The row rules of the tables
 * let only the context's own rows through.
 */
@Component
class JdbcAuditLog implements AuditLog {

    private static final String COLUMNS = "id, stored_at, request_id, actor_kind, actor_id, actor_name,"
            + " network_address, action, result, target_kind, target_id, target_name, details, previous_value,"
            + " chain_value";
    private static final String VALUES = "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?";

    private final Clock clock;

    @Autowired
    JdbcAuditLog() {
        this(Clock.systemUTC());
    }

    JdbcAuditLog(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void startOrganizationChain(StorageSession session) {
        OrganizationId organization = session.organization()
                .orElseThrow(() -> new IllegalStateException("audit: no organization context"));
        if (session.queryOne("SELECT 1 AS one FROM app.organization_chain WHERE organization_id = ?",
                organization).isPresent()) {
            throw new IllegalStateException("audit: the chain of this organization exists already");
        }
        session.update("INSERT INTO app.organization_chain (organization_id, last_position, last_value)"
                + " VALUES (?, 0, ?)", organization, ChainValue.GENESIS);
    }

    @Override
    public StoredAuditRecord recordInOrganization(StorageSession session, AuditRecord record) {
        OrganizationId organization = session.organization()
                .orElseThrow(() -> new IllegalStateException("audit: no organization context"));
        Row chain = session.queryOne("SELECT last_position, last_value FROM app.organization_chain"
                + " WHERE organization_id = ? FOR UPDATE", organization)
                .orElseThrow(() -> new IllegalStateException("audit: the chain of this organization is not started"));
        long position = chain.getLong("last_position") + 1;
        String previous = chain.getString("last_value");
        UUID id = UUID.randomUUID();
        Instant storedAt = ChainValue.storedTime(clock.instant());
        String value = ChainValue.of(previous, "organization:" + organization.value(), position, id, storedAt,
                record);
        session.update("INSERT INTO audit.organization_record (organization_id, position, " + COLUMNS
                + ") VALUES (?, ?, " + VALUES + ")", parameters(organization, position, id, storedAt, record,
                previous, value));
        int changed = session.update("UPDATE app.organization_chain SET last_position = ?, last_value = ?"
                + " WHERE organization_id = ? AND last_position = ?", position, value, organization, position - 1);
        requireOne(changed);
        return new StoredAuditRecord(id, position, storedAt, value);
    }

    @Override
    public StoredAuditRecord recordInPlatform(StorageSession session, AuditRecord record) {
        if (session.organization().isPresent()) {
            throw new IllegalStateException("audit: the platform chain needs the platform context");
        }
        Row chain = session.queryOne("SELECT last_position, last_value FROM app.platform_chain FOR UPDATE")
                .orElseThrow(() -> new IllegalStateException("audit: the platform chain is missing"));
        long position = chain.getLong("last_position") + 1;
        String previous = chain.getString("last_value");
        UUID id = UUID.randomUUID();
        Instant storedAt = ChainValue.storedTime(clock.instant());
        String value = ChainValue.of(previous, "platform", position, id, storedAt, record);
        session.update("INSERT INTO audit.platform_record (position, " + COLUMNS + ") VALUES (?, " + VALUES + ")",
                parameters(null, position, id, storedAt, record, previous, value));
        int changed = session.update("UPDATE app.platform_chain SET last_position = ?, last_value = ?"
                + " WHERE last_position = ?", position, value, position - 1);
        requireOne(changed);
        return new StoredAuditRecord(id, position, storedAt, value);
    }

    private static Object[] parameters(OrganizationId organization, long position, UUID id, Instant storedAt,
            AuditRecord r, String previous, String value) {
        Object[] common = {position, id, storedAt, r.requestId(), r.actorCode(), r.actorId(), r.actorName(),
            r.networkAddress(), r.action(), r.resultCode(), r.targetKind(), r.targetId(), r.targetName(),
            ChainValue.json(r.details()), previous, value};
        if (organization == null) {
            return common;
        }
        Object[] all = new Object[common.length + 1];
        all[0] = organization;
        System.arraycopy(common, 0, all, 1, common.length);
        return all;
    }

    private static void requireOne(int changed) {
        if (changed != 1) {
            throw new IllegalStateException("audit: chain state changed by another transaction");
        }
    }

    /** Actions of failed sign-ins that use the limit of single records. */
    static final String FAILURE_ACTIONS = "starts_with(action, 'signin.') AND action <> 'signin.succeeded'";

    @Override
    public java.util.Optional<StoredAuditRecord> recordFailureWithinLimit(StorageSession session,
            AuditRecord record, int perHour, int perDay) {
        return recordFailureWithinLimit(session, record, uz.classguard.audit.api.FailureFamily.SIGN_IN, perHour,
                perDay);
    }

    @Override
    public java.util.Optional<StoredAuditRecord> recordFailureWithinLimit(StorageSession session,
            AuditRecord record, uz.classguard.audit.api.FailureFamily family, int perHour, int perDay) {
        if (!family.contains(record.action())) {
            throw new IllegalArgumentException("audit: the action does not belong to the failure family");
        }
        String failureActions = family.condition();
        Instant now = ChainValue.storedTime(clock.instant());
        Instant hour = now.truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        Instant day = now.truncatedTo(java.time.temporal.ChronoUnit.DAYS);
        Row counts;
        if (session.organization().isPresent()) {
            OrganizationId organization = session.organization().get();
            session.queryOne("SELECT last_position FROM app.organization_chain WHERE organization_id = ? FOR UPDATE",
                    organization).orElseThrow(() -> new IllegalStateException("audit: the chain is not started"));
            counts = session.queryOne("SELECT count(*) FILTER (WHERE stored_at >= ?) AS in_hour, count(*) AS in_day"
                    + " FROM audit.organization_record WHERE organization_id = ? AND stored_at >= ? AND "
                    + failureActions, hour, organization, day).orElseThrow();
        } else {
            session.queryOne("SELECT last_position FROM app.platform_chain FOR UPDATE")
                    .orElseThrow(() -> new IllegalStateException("audit: the platform chain is missing"));
            counts = session.queryOne("SELECT count(*) FILTER (WHERE stored_at >= ?) AS in_hour, count(*) AS in_day"
                    + " FROM audit.platform_record WHERE stored_at >= ? AND " + failureActions, hour, day)
                    .orElseThrow();
        }
        if (counts.getLong("in_hour") >= perHour || counts.getLong("in_day") >= perDay) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(session.organization().isPresent()
                ? recordInOrganization(session, record) : recordInPlatform(session, record));
    }

    @Override
    public void count(StorageSession session, uz.classguard.audit.api.CountedKind kind,
            java.util.UUID existingAccount) {
        count(session, kind, existingAccount, 1);
    }

    @Override
    public void count(StorageSession session, uz.classguard.audit.api.CountedKind kind,
            java.util.UUID existingAccount, int number) {
        if (number < 1) {
            throw new IllegalArgumentException("number must be at least 1");
        }
        Instant now = ChainValue.storedTime(clock.instant());
        Instant window = Instant.ofEpochSecond(now.getEpochSecond() / 900 * 900);
        String column = kind.name().toLowerCase(java.util.Locale.ROOT);
        // Events beyond the highest value are lost and mark the window overflow (FR-AUD-004/3).
        String add = " DO UPDATE SET " + column + " = LEAST(w." + column + "::bigint + " + number
                + ", 2147483647)::integer, overflow = w.overflow OR w." + column + "::bigint + " + number
                + " > 2147483647, last_at = GREATEST(w.last_at, EXCLUDED.last_at)";
        if (session.organization().isPresent()) {
            OrganizationId organization = session.organization().get();
            session.update("INSERT INTO app.organization_audit_window AS w (organization_id, window_start, " + column
                    + ", first_at, last_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT (organization_id, window_start)" + add,
                    organization, window, number, now, now);
            if (existingAccount != null) {
                session.update("INSERT INTO app.organization_audit_window_account (organization_id, window_start,"
                        + " account_id) VALUES (?, ?, ?) ON CONFLICT DO NOTHING", organization, window,
                        existingAccount);
            }
        } else {
            session.update("INSERT INTO app.platform_audit_window AS w (window_start, " + column
                    + ", first_at, last_at) VALUES (?, ?, ?, ?) ON CONFLICT (window_start)" + add, window, number, now,
                    now);
        }
    }
}
