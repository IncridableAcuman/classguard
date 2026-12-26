package uz.classguard.organization.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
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

/**
 * The settings of the own organization (map item 3.5). Every user of the organization reads its display name,
 * sign-in name, state and creation time; only the Owner ({@code organization.manage}) changes the display name, with
 * the revision. The sign-in name never changes (D-37). The change is stored with the audit record
 * {@code organization.changed} (name before and after).
 */
@Service
public class OrganizationSettings {

    public record Settings(String displayName, String signInName, String state, Instant createdAt, long revision) {
    }

    public sealed interface Result {
        record Done(Settings settings) implements Result {
        }

        record OldRevision() implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;

    public OrganizationSettings(Storage storage, AuditLog audit, AuditStorageState storageState) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
    }

    public Settings read(ConsolePrincipal reader) {
        OrganizationId organization = own(reader);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> settings(s.queryOne(
                "SELECT display_name, sign_in_name, state, created_at, revision FROM app.organization WHERE id = ?",
                organization).orElseThrow()));
    }

    public Result rename(ConsolePrincipal owner, String displayName, Long revision, String requestId, String address) {
        OrganizationId organization = own(owner);
        if (!owner.permissions().contains("organization.manage")) {
            throw new IllegalStateException("organization settings: not an owner");
        }
        String checked = FreeText.check(displayName, 200, "name");
        if (!checked.equals(checked.strip())) {
            throw new InvalidInput("name");
        }
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT display_name, sign_in_name, state, created_at, revision"
                    + " FROM app.organization WHERE id = ? FOR UPDATE", organization);
            Settings before = settings(row.orElseThrow());
            if (before.revision() != revision.longValue()) {
                return new Result.OldRevision();
            }
            if (before.displayName().equals(checked)) {
                return new Result.Done(before);
            }
            long after = revision + 1;
            s.update("UPDATE app.organization SET display_name = ?, revision = ? WHERE id = ?", checked, after,
                    organization);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("name_before", before.displayName());
            details.put("name_after", checked);
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(), owner.actorName(),
                    address, "organization.changed", AuditResult.SUCCESS, "organization", organization.value(),
                    before.signInName(), details));
            return new Result.Done(new Settings(checked, before.signInName(), before.state(), before.createdAt(),
                    after));
        });
    }

    private static Settings settings(Row r) {
        return new Settings(r.getString("display_name"), r.getString("sign_in_name"), r.getString("state"),
                r.getInstant("created_at"), r.getLong("revision"));
    }

    private static OrganizationId own(ConsolePrincipal p) {
        if (p == null || p.organization() == null) {
            throw new IllegalStateException("organization settings: not a user of an organization");
        }
        return p.organization();
    }
}
