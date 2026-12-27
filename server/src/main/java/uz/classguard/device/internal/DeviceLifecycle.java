package uz.classguard.device.internal;

import java.time.Clock;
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
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Administrative changes of a device (SRS §6.3, {@code device.manage}). Every change locks the device row, so that
 * parallel requests see each other's result; the change, its history entry and its audit record are stored in one
 * transaction or not at all.
 * <ul>
 * <li><b>Revoke</b> (FR-DEV-004, "V"): pending or active to revoked; every credential of the device ends at once with
 * the reason {@code revoked}, so a request that arrives later finds no valid key (criterion 1). Revoked or retired:
 * 409. There is no transition back (criterion 2, FR-DEV-005/1). Revoking also works in the storage state
 * (criterion 4). Waiting tasks (criterion 3) do not exist before tasks are built (D-111).</li>
 * <li><b>Retire</b> (FR-DEV-005, "V"): an active device gets "retirement requested", which the agent will carry out;
 * a request that was already made is answered with its existing time and records nothing. A revoked device becomes
 * retired at once, without contact, with "removal not confirmed" (criterion 3). Pending or retired: 409. An ordinary
 * change (503 in the storage state).</li>
 * <li><b>Ownership type</b> (FR-DEV-006): only {@code corporate} is accepted (422 otherwise), with the revision (409
 * on an older one). An ordinary change.</li>
 * </ul>
 * <b>Not built:</b> completion of a requested retirement by the agent and the automatic retirement after 30 days
 * offline (agent: B-11; job: ADR-013).
 */
public class DeviceLifecycle {

    public sealed interface Change {
        record Done(String state, Instant retirementRequestedAt, long revision) implements Change {
        }

        record NotFound() implements Change {
        }

        /** The present state does not allow the change (409); carries it. */
        record StateConflict(String state) implements Change {
        }

        record OldRevision() implements Change {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public DeviceLifecycle(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    public Change revoke(ConsolePrincipal admin, UUID device, String reason, String requestId, String address) {
        OrganizationId organization = manager(admin);
        String checkedReason = DeviceInput.text(reason, 500, "reason");
        // FR-DEV-004/4: no storage-state refusal; the transaction still fails if the record cannot be stored.
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, admin, device);
            if (found.isEmpty()) {
                return new Change.NotFound();
            }
            String state = found.get().getString("state");
            if (!state.equals("pending") && !state.equals("active")) {
                return new Change.StateConflict(state);
            }
            long revision = found.get().getLong("revision") + 1;
            changed(s.update("UPDATE app.device SET state = 'revoked', revoked_at = ?, revision = ? WHERE id = ?",
                    now, revision, device));
            int credentials = s.update("UPDATE app.device_credential SET ended_at = greatest(?, started_at),"
                    + " end_reason = 'revoked' WHERE device_id = ? AND ended_at IS NULL", now, device);
            event(s, organization, device, now, "revoked", "Revoked: " + checkedReason);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("reason", checkedReason);
            details.put("state_before", state);
            details.put("credentials_ended", Integer.toString(credentials));
            record(s, admin, requestId, address, "device.revoked", device, found.get().getString("name"), details);
            return new Change.Done("revoked", found.get().getInstant("retirement_requested_at"), revision);
        });
    }

    public Change retire(ConsolePrincipal admin, UUID device, String reason, String requestId, String address) {
        OrganizationId organization = manager(admin);
        String checkedReason = DeviceInput.text(reason, 500, "reason");
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, admin, device);
            if (found.isEmpty()) {
                return new Change.NotFound();
            }
            Row d = found.get();
            String state = d.getString("state");
            long revision = d.getLong("revision");
            switch (state) {
                case "active" -> {
                    Instant requested = d.getInstant("retirement_requested_at");
                    if (requested != null) {
                        return new Change.Done("active", requested, revision);
                    }
                    changed(s.update("UPDATE app.device SET retirement_requested_at = ?, revision = ? WHERE id = ?",
                            now, revision + 1, device));
                    event(s, organization, device, now, "retirement_requested",
                            "Retirement requested: " + checkedReason);
                    TreeMap<String, String> details = new TreeMap<>();
                    details.put("reason", checkedReason);
                    record(s, admin, requestId, address, "device.retirement_requested", device, d.getString("name"),
                            details);
                    return new Change.Done("active", now, revision + 1);
                }
                case "revoked" -> {
                    changed(s.update("UPDATE app.device SET state = 'retired', retired_at = ?,"
                            + " removal_confirmed = false, revision = ? WHERE id = ?", now, revision + 1, device));
                    s.update("UPDATE app.device_credential SET ended_at = greatest(?, started_at),"
                            + " end_reason = 'retired' WHERE device_id = ? AND ended_at IS NULL", now, device);
                    event(s, organization, device, now, "retired",
                            "Retired without contact; removal not confirmed: " + checkedReason);
                    TreeMap<String, String> details = new TreeMap<>();
                    details.put("reason", checkedReason);
                    details.put("state_before", "revoked");
                    details.put("removal_confirmed", "false");
                    record(s, admin, requestId, address, "device.retired", device, d.getString("name"), details);
                    return new Change.Done("retired", d.getInstant("retirement_requested_at"), revision + 1);
                }
                default -> {
                    return new Change.StateConflict(state);
                }
            }
        });
    }

    public Change changeOwnership(ConsolePrincipal admin, UUID device, String ownership, Long revision,
            String requestId, String address) {
        OrganizationId organization = manager(admin);
        if (!"corporate".equals(ownership)) {
            // FR-DEV-006/1: the data model knows four values, the MVP accepts only corporate.
            throw new InvalidInput("ownership");
        }
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, admin, device);
            if (found.isEmpty()) {
                return new Change.NotFound();
            }
            Row d = found.get();
            if (d.getLong("revision") != revision.longValue()) {
                return new Change.OldRevision();
            }
            if (ownership.equals(d.getString("ownership"))) {
                return new Change.Done(d.getString("state"), d.getInstant("retirement_requested_at"), revision);
            }
            changed(s.update("UPDATE app.device SET ownership = ?, revision = ? WHERE id = ?", ownership,
                    revision + 1, device));
            event(s, organization, device, now, "ownership_changed", "Ownership type: " + ownership);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("ownership_before", d.getString("ownership"));
            details.put("ownership_after", ownership);
            record(s, admin, requestId, address, "device.ownership_changed", device, d.getString("name"), details);
            return new Change.Done(d.getString("state"), d.getInstant("retirement_requested_at"), revision + 1);
        });
    }

    /**
     * Device map 5.16 (D-248): replaces the device's tags. Needs the device's revision; an unchanged list changes
     * nothing. A history entry and the record {@code device.tags_changed}; a retired device is not changed.
     */
    public Change changeTags(ConsolePrincipal admin, UUID device, List<String> tags, Long revision,
            String requestId, String address) {
        OrganizationId organization = manager(admin);
        List<String> wanted = DeviceTags.normalize(tags);
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, admin, device);
            if (found.isEmpty()) {
                return new Change.NotFound();
            }
            Row d = found.get();
            if (d.getLong("revision") != revision.longValue()) {
                return new Change.OldRevision();
            }
            if ("retired".equals(d.getString("state"))) {
                return new Change.StateConflict(d.getString("state"));
            }
            List<String> before = DeviceTags.parse(d.getString("tag_list"));
            if (before.equals(wanted)) {
                return new Change.Done(d.getString("state"), d.getInstant("retirement_requested_at"), revision);
            }
            changed(s.update("UPDATE app.device SET tags = string_to_array(?, '|'), revision = ? WHERE id = ?",
                    DeviceTags.join(wanted), revision + 1, device));
            event(s, organization, device, now, "tags_changed",
                    wanted.isEmpty() ? "Tags removed." : "Tags: " + String.join(", ", wanted));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("tags_before", DeviceTags.join(before));
            details.put("tags_after", DeviceTags.join(wanted));
            record(s, admin, requestId, address, "device.tags_changed", device, d.getString("name"), details);
            return new Change.Done(d.getString("state"), d.getInstant("retirement_requested_at"), revision + 1);
        });
    }

    /** The device locked, or empty when it is unknown or out of the admin's reach (D-186). */
    private static Optional<Row> lock(StorageSession s, ConsolePrincipal admin, UUID device) {
        if (!DeviceScope.reaches(s, admin, device)) {
            return Optional.empty();
        }
        return s.queryOne("SELECT name, state, ownership, retirement_requested_at, revision,"
                + " array_to_string(tags, '|') AS tag_list FROM app.device"
                + " WHERE id = ? FOR UPDATE", device);
    }

    private static void event(StorageSession s, OrganizationId organization, UUID device, Instant now, String type,
            String summary) {
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), device, now, type,
                summary.length() > 500 ? summary.substring(0, 500) : summary);
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID device, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "device", device,
                name != null && name.length() > 200 ? name.substring(0, 200) : name, details));
    }

    private static void changed(int rows) {
        if (rows != 1) {
            throw new IllegalStateException("device change: " + rows + " rows changed");
        }
    }

    private static OrganizationId manager(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("device.manage")) {
            throw new IllegalStateException("device change: not a user with device.manage");
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
