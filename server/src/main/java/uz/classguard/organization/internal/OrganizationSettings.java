package uz.classguard.organization.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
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
 *
 * <p>D-236 (map 20.16): the organization's language ({@code uz}, {@code ru}, {@code en}) for the texts the server
 * writes (e-mails, report titles and columns, CSV files). Only the Owner changes it, with the same revision; the
 * audit record then holds the language before and after.
 */
@Service
public class OrganizationSettings {

    public static final Set<String> LANGUAGES = Set.of("uz", "ru", "en");

    public record Settings(String displayName, String signInName, String state, Instant createdAt, long revision,
            String language) {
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
                "SELECT display_name, sign_in_name, state, created_at, revision, language FROM app.organization"
                        + " WHERE id = ?",
                organization).orElseThrow()));
    }

    /** Changes the display name, the language or both; a value left null stays as it is. */
    public Result change(ConsolePrincipal owner, String displayName, String language, Long revision, String requestId,
            String address) {
        OrganizationId organization = own(owner);
        if (!owner.permissions().contains("organization.manage")) {
            throw new IllegalStateException("organization settings: not an owner");
        }
        if (displayName == null && language == null) {
            throw new InvalidInput("name");
        }
        String checked = displayName == null ? null : FreeText.check(displayName, 200, "name");
        if (checked != null && !checked.equals(checked.strip())) {
            throw new InvalidInput("name");
        }
        if (language != null && !LANGUAGES.contains(language)) {
            throw new InvalidInput("language");
        }
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT display_name, sign_in_name, state, created_at, revision, language"
                    + " FROM app.organization WHERE id = ? FOR UPDATE", organization);
            Settings before = settings(row.orElseThrow());
            if (before.revision() != revision.longValue()) {
                return new Result.OldRevision();
            }
            String name = checked == null ? before.displayName() : checked;
            String lang = language == null ? before.language() : language;
            if (before.displayName().equals(name) && before.language().equals(lang)) {
                return new Result.Done(before);
            }
            long after = revision + 1;
            s.update("UPDATE app.organization SET display_name = ?, language = ?, revision = ? WHERE id = ?", name,
                    lang, after, organization);
            TreeMap<String, String> details = new TreeMap<>();
            if (!before.displayName().equals(name)) {
                details.put("name_before", before.displayName());
                details.put("name_after", name);
            }
            if (!before.language().equals(lang)) {
                details.put("language_before", before.language());
                details.put("language_after", lang);
            }
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(), owner.actorName(),
                    address, "organization.changed", AuditResult.SUCCESS, "organization", organization.value(),
                    before.signInName(), details));
            return new Result.Done(new Settings(name, before.signInName(), before.state(), before.createdAt(), after,
                    lang));
        });
    }

    private static Settings settings(Row r) {
        return new Settings(r.getString("display_name"), r.getString("sign_in_name"), r.getString("state"),
                r.getInstant("created_at"), r.getLong("revision"), r.getString("language"));
    }

    private static OrganizationId own(ConsolePrincipal p) {
        if (p == null || p.organization() == null) {
            throw new IllegalStateException("organization settings: not a user of an organization");
        }
        return p.organization();
    }
}
