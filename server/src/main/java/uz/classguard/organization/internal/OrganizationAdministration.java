package uz.classguard.organization.internal;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * FR-ORG-001 for the Platform Operator, besides creation: the list of organizations and suspension or reactivation.
 * <ul>
 * <li>The list uses the early lookup {@code lookup.organization_list} (DATABASE_ARCHITECTURE §3.4): only identity,
 * display name, sign-in name and state, never a user, device or policy of an organization (FR-IAM-007/3).</li>
 * <li>A state change opens the context of exactly the organization named in the route (way 7 of
 * DATABASE_ARCHITECTURE §3), locks its row, changes the state and writes one record in the organization's log and
 * one in the platform log, in the same transaction (SRS §7.4; same pattern as creation, §7.5). If a record cannot be
 * stored, nothing changes. Suspension deletes nothing and changes no setting (FR-ORG-001 security): users can no
 * longer sign in and open sessions end at their next request; reactivation restores access.</li>
 * <li>An unknown identifier gives "not found"; the same state again gives "already in this state" and writes no
 * record.</li>
 * </ul>
 */
@Service
public class OrganizationAdministration {

    /** SRS §6.1: 50 items by default, at most 200. */
    static final int DEFAULT_PAGE = 50;
    static final int MAX_PAGE = 200;

    /** One organization of the list (SRS §6.2). */
    /** {@code deviceCount}: devices of the organization that are not retired (map 20, organizations page). */
    public record Listed(UUID id, String name, String signInName, String state, long deviceCount) {

        public Listed(UUID id, String name, String signInName, String state) {
            this(id, name, signInName, state, 0);
        }
    }

    /** One page of the list; {@code nextCursor} is the last identity of the page, or {@code null} at the end. */
    public record Page(List<Listed> items, UUID nextCursor) {
    }

    /** Outcome of a state change. */
    public sealed interface StateChange {
        record Changed(UUID id, String state) implements StateChange {
        }

        record NotFound() implements StateChange {
        }

        record AlreadyInState() implements StateChange {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;
    private final AuditStorageState storageState;

    @Autowired
    OrganizationAdministration(Storage storage, AuditLog audit, AuditStorageState storageState) {
        this(storage, audit, Clock.systemUTC(), storageState);
    }

    OrganizationAdministration(Storage storage, AuditLog audit, Clock clock, AuditStorageState storageState) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
        this.storageState = storageState;
    }

    /**
     * @param after the cursor of the previous page, or {@code null}
     * @param limit wanted size, or {@code null} for the default
     * @throws InvalidInput for a size outside 1 to 200 (field {@code limit})
     */
    public Page list(UUID after, Integer limit) {
        int size = pageSize(limit);
        List<Row> rows = storage.inPlatform(Access.READ_ONLY,
                s -> s.query("SELECT * FROM lookup.organization_list(?, ?)", after, size + 1));
        List<Listed> items = new ArrayList<>();
        for (Row row : rows.subList(0, Math.min(size, rows.size()))) {
            UUID id = row.getUuid("organization_id");
            // Device rows are visible only in their organization's context (row rules), so each is counted there,
            // as the operations view does (D-222). At most one page of organizations (MAX_PAGE) at a time.
            long devices = storage.inOrganization(new OrganizationId(id), Access.READ_ONLY, s -> s.queryOne(
                    "SELECT count(*) AS devices FROM app.device WHERE state <> 'retired'").orElseThrow())
                    .getLong("devices");
            items.add(new Listed(id, row.getString("display_name"), row.getString("sign_in_name"),
                    row.getString("state"), devices));
        }
        UUID next = rows.size() > size ? items.get(items.size() - 1).id() : null;
        return new Page(List.copyOf(items), next);
    }

    static int pageSize(Integer limit) {
        if (limit == null) {
            return DEFAULT_PAGE;
        }
        if (limit < 1 || limit > MAX_PAGE) {
            throw new InvalidInput("limit");
        }
        return limit;
    }

    /**
     * @param state {@code active} or {@code suspended}
     * @param reason free text of the operator, 1 to 500 characters
     * @throws InvalidInput for a wrong state (field {@code state}) or reason (field {@code reason})
     */
    public StateChange changeState(UUID id, String state, String reason, OperatorActor actor) {
        if (!"active".equals(state) && !"suspended".equals(state)) {
            throw new InvalidInput("state");
        }
        String checkedReason = FreeText.check(reason, 500, "reason");
        // FR-AUD-004/12: suspension and reactivation are ordinary changes (503 in the storage state).
        storageState.refuseOrdinaryChange();
        OrganizationId organization = new OrganizationId(id);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT sign_in_name, state FROM app.organization WHERE id = ? FOR UPDATE",
                    organization);
            if (row.isEmpty()) {
                return new StateChange.NotFound();
            }
            if (state.equals(row.get().getString("state"))) {
                return new StateChange.AlreadyInState();
            }
            int changed = s.update("UPDATE app.organization SET state = ?, revision = revision + 1 WHERE id = ?",
                    state, organization);
            if (changed != 1) {
                throw new IllegalStateException("organization state: " + changed + " rows changed");
            }
            String action = "suspended".equals(state) ? "organization.suspended" : "organization.reactivated";
            String signInName = row.get().getString("sign_in_name");
            TreeMap<String, String> details = new TreeMap<>();
            details.put("reason", checkedReason);
            details.put("changed_at", clock.instant().toString());
            audit.recordInOrganization(s, record(actor, action, id, signInName, details));
            s.changeToPlatform();
            audit.recordInPlatform(s, record(actor, action, id, signInName, details));
            return new StateChange.Changed(id, state);
        });
    }

    private static AuditRecord record(OperatorActor actor, String action, UUID target, String signInName,
            TreeMap<String, String> details) {
        return new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(), actor.operatorName(),
                actor.networkAddress(), action, AuditResult.SUCCESS, "organization", target, signInName, details);
    }
}
