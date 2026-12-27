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
    /** FR-IAM-006/5: a changed recovery contact is used by a recovery only 7 days later. */
    public static final java.time.Duration CONTACT_DELAY = java.time.Duration.ofDays(7);

    /** The recovery contact as the Owner sees it; {@code usableFrom} null when recorded at creation. */
    public record Contact(String contact, Instant changedAt, Instant usableFrom) {
        @Override
        public String toString() {
            return "Contact[values hidden]";
        }
    }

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

    /**
     * FR-IAM-006 (D-247): the recovery contact, for the Owner only. It is how the Platform Operator checks the identity
     * of an owner who lost access; it is never changed during a recovery, and a change counts only after 7 days.
     */
    public Contact recoveryContact(ConsolePrincipal owner) {
        OrganizationId organization = owned(owner);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> contact(s.queryOne(
                "SELECT recovery_contact, recovery_contact_changed_at FROM app.organization WHERE id = ?",
                organization).orElseThrow()));
    }

    /** Sets or clears (blank) the recovery contact; recorded as {@code organization.recovery_contact_changed}. */
    public Contact changeRecoveryContact(ConsolePrincipal owner, String contact, String requestId, String address) {
        OrganizationId organization = owned(owner);
        String checked = contact == null || contact.isBlank() ? null : FreeText.check(contact.strip(), 500, "contact");
        storageState.refuseOrdinaryChange();
        Instant now = java.time.Clock.systemUTC().instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Row row = s.queryOne("SELECT sign_in_name, recovery_contact, recovery_contact_changed_at"
                    + " FROM app.organization WHERE id = ? FOR UPDATE", organization).orElseThrow();
            if (java.util.Objects.equals(row.getString("recovery_contact"), checked)) {
                return contact(row);
            }
            s.update("UPDATE app.organization SET recovery_contact = ?, recovery_contact_changed_at = ?,"
                    + " revision = revision + 1 WHERE id = ?", checked, now, organization);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("contact_recorded", checked == null ? "no" : "yes");
            details.put("usable_from", now.plus(CONTACT_DELAY).toString());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, owner.actor(), owner.actorName(),
                    address, "organization.recovery_contact_changed", AuditResult.SUCCESS, "organization",
                    organization.value(), row.getString("sign_in_name"), details));
            return new Contact(checked, now, checked == null ? null : now.plus(CONTACT_DELAY));
        });
    }

    private static Contact contact(Row r) {
        Instant changed = r.getInstant("recovery_contact_changed_at");
        String value = r.getString("recovery_contact");
        return new Contact(value, changed, value == null || changed == null ? null : changed.plus(CONTACT_DELAY));
    }

    private static OrganizationId owned(ConsolePrincipal owner) {
        OrganizationId organization = own(owner);
        if (!owner.permissions().contains("organization.manage")) {
            throw new IllegalStateException("recovery contact: not an owner");
        }
        return organization;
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
