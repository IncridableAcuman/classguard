package uz.classguard.audit.internal;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * Reading the state of the chains for the console: the owner sees the present value of the own chain to copy it
 * (FR-AUD-002 main flow 5); the Platform Operator sees the last daily check and the jobs (alternative flow: the
 * warning of the operations view).
 */
@Component
public class AuditChains {

    /** The present end of the chain of an organization. */
    public record Head(long position, String value, Instant lastRecordAt) {
    }

    /** The last daily check, and when the jobs last ran. */
    public record LastCheck(Instant checkedAt, String result, Map<String, String> details, Instant anchorFinishedAt,
            String anchorResult, Instant checkStartedAt) {
    }

    private final Storage storage;

    AuditChains(Storage storage) {
        this.storage = storage;
    }

    public Head head(OrganizationId organization) {
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Row chain = s.queryOne("SELECT last_position, last_value FROM app.organization_chain"
                    + " WHERE organization_id = ?", organization).orElseThrow();
            Instant last = s.queryOne("SELECT stored_at FROM audit.organization_record WHERE organization_id = ?"
                    + " AND position = ?", organization, chain.getLong("last_position"))
                    .map(r -> r.getInstant("stored_at")).orElse(null);
            return new Head(chain.getLong("last_position"), chain.getString("last_value"), last);
        });
    }

    public LastCheck lastCheck() {
        return storage.inPlatform(Access.READ_ONLY, s -> {
            Optional<Row> checked = s.queryOne("SELECT stored_at, result, details::text AS details"
                    + " FROM audit.platform_record WHERE action = ? ORDER BY position DESC LIMIT 1",
                    AuditChainJob.CHECKED_ACTION);
            Optional<Row> anchor = s.queryOne("SELECT last_finished_at, last_result FROM app.job WHERE name = ?",
                    AuditChainJob.ANCHOR_JOB);
            Optional<Row> check = s.queryOne("SELECT last_started_at FROM app.job WHERE name = ?",
                    AuditChainJob.CHECK_JOB);
            Map<String, String> details = new java.util.TreeMap<>();
            checked.ifPresent(r -> {
                try {
                    Map<?, ?> map = tools.jackson.databind.json.JsonMapper.builder().build()
                            .readValue(r.getString("details"), Map.class);
                    map.forEach((k, v) -> details.put(String.valueOf(k), String.valueOf(v)));
                } catch (RuntimeException e) {
                    details.put("unreadable", "true");
                }
            });
            return new LastCheck(checked.map(r -> r.getInstant("stored_at")).orElse(null),
                    checked.map(r -> r.getString("result")).orElse(null), details,
                    anchor.map(r -> r.getInstant("last_finished_at")).orElse(null),
                    anchor.map(r -> r.getString("last_result")).orElse(null),
                    check.map(r -> r.getInstant("last_started_at")).orElse(null));
        });
    }
}
