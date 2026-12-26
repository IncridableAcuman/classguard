package uz.classguard.identity.internal.users;

import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.session.UserGrants;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Work details of a user for the employee directory (map 4.12, D-194): a job title and a work phone, both optional.
 * The user changes the own details in the profile; a holder of {@code user.manage} changes those of a user it covers
 * (D-187), with the last known revision. Each change increments the user's revision and writes one record
 * {@code user.details_changed} with the values before and after; a change to the same values writes nothing. Sessions
 * stay open: the details grant nothing.
 */
public final class WorkDetails {

    static final int MAX_TITLE = 100;
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ()-]{3,30}[0-9]");

    /** The details of one user; {@code null} for an empty field. */
    public record Details(String jobTitle, String workPhone, long revision) {
    }

    public sealed interface Change {
        record Changed(Details details) implements Change {
        }

        record NotFound() implements Change {
        }

        record OldRevision() implements Change {
        }

        /** The user lies beyond the actor's own permissions or scope (D-187): 403. */
        record NotPermitted() implements Change {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;

    public WorkDetails(Storage storage, AuditLog audit, AuditStorageState storageState) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
    }

    /** The reader's own details; empty for a platform operator. */
    public Details own(ConsolePrincipal reader) {
        if (reader == null || reader.organization() == null) {
            return new Details(null, null, 0);
        }
        return storage.inOrganization(reader.organization(), Access.READ_ONLY,
                s -> read(s, reader.actor()).orElse(new Details(null, null, 0)));
    }

    /** The details of a user the actor reaches (user.manage, D-187), or empty for an unknown or unreached user. */
    public Optional<Details> of(ConsolePrincipal actor, UUID user) {
        if (actor == null || actor.organization() == null || !actor.permissions().contains("user.manage")) {
            throw new IllegalStateException("work details: not a user administrator of an organization");
        }
        return storage.inOrganization(actor.organization(), Access.READ_ONLY, s -> {
            Optional<UserGrants.Grant> grant = UserGrants.read(s, user);
            if (grant.isEmpty() || !UserReach.within(actor.scope(), grant.get().organizationWide(),
                    grant.get().branches(), grant.get().rooms())) {
                return Optional.<Details>empty();
            }
            return read(s, user);
        });
    }

    /**
     * Changes the actor's own details.
     *
     * @throws InvalidInput for a wrong job title ({@code jobTitle}) or phone ({@code workPhone})
     */
    public Change changeOwn(ConsolePrincipal actor, String jobTitle, String workPhone, String requestId,
            String networkAddress) {
        String title = jobTitle(jobTitle);
        String phone = workPhone(workPhone);
        if (actor == null || actor.organization() == null) {
            return new Change.NotFound();
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(actor.organization(), Access.READ_WRITE,
                s -> apply(s, actor, actor.actor(), title, phone, null, requestId, networkAddress));
    }

    /**
     * Changes the details of another user (user.manage, D-187).
     *
     * @throws InvalidInput for a wrong job title, phone or revision
     */
    public Change changeOf(ConsolePrincipal actor, UUID user, String jobTitle, String workPhone, Long revision,
            String requestId, String networkAddress) {
        String title = jobTitle(jobTitle);
        String phone = workPhone(workPhone);
        if (revision == null || revision < 1) {
            throw new InvalidInput("revision");
        }
        if (actor == null || actor.organization() == null || !actor.permissions().contains("user.manage")) {
            throw new IllegalStateException("work details: not a user administrator of an organization");
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(actor.organization(), Access.READ_WRITE, s -> {
            Optional<UserGrants.Grant> grant = UserGrants.read(s, user);
            if (grant.isEmpty() || !UserReach.within(actor.scope(), grant.get().organizationWide(),
                    grant.get().branches(), grant.get().rooms())) {
                return new Change.NotFound();
            }
            if (!UserReach.covers(actor, UserReach.actorRole(s, actor), grant.get())) {
                return new Change.NotPermitted();
            }
            return apply(s, actor, user, title, phone, revision, requestId, networkAddress);
        });
    }

    private Change apply(StorageSession s, ConsolePrincipal actor, UUID user, String title, String phone,
            Long revision, String requestId, String networkAddress) {
        Optional<Row> locked = s.queryOne("SELECT email, job_title, work_phone, revision FROM app.user_account WHERE id = ?"
                + " FOR UPDATE", user);
        if (locked.isEmpty()) {
            return new Change.NotFound();
        }
        Row row = locked.get();
        long current = row.getLong("revision");
        if (revision != null && current != revision) {
            return new Change.OldRevision();
        }
        String titleBefore = row.getString("job_title");
        String phoneBefore = row.getString("work_phone");
        if (Objects.equals(titleBefore, title) && Objects.equals(phoneBefore, phone)) {
            return new Change.Changed(new Details(title, phone, current));
        }
        int changed = s.update("UPDATE app.user_account SET job_title = ?, work_phone = ?, revision = revision + 1"
                + " WHERE id = ? AND revision = ?", title, phone, user, current);
        if (changed != 1) {
            throw new IllegalStateException("work details: " + changed + " rows changed");
        }
        TreeMap<String, String> details = new TreeMap<>();
        details.put("job_title_before", Objects.requireNonNullElse(titleBefore, ""));
        details.put("job_title_after", Objects.requireNonNullElse(title, ""));
        details.put("work_phone_before", Objects.requireNonNullElse(phoneBefore, ""));
        details.put("work_phone_after", Objects.requireNonNullElse(phone, ""));
        details.put("own", Boolean.toString(user.equals(actor.actor())));
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(), actor.actorName(),
                networkAddress, "user.details_changed", AuditResult.SUCCESS, "user", user, row.getString("email"),
                details));
        return new Change.Changed(new Details(title, phone, current + 1));
    }

    private static Optional<Details> read(StorageSession s, UUID user) {
        return s.queryOne("SELECT job_title, work_phone, revision FROM app.user_account WHERE id = ?", user)
                .map(r -> new Details(r.getString("job_title"), r.getString("work_phone"), r.getLong("revision")));
    }

    /** A job title: blank means none; else 1 to 100 characters after trimming, no control character. */
    static String jobTitle(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (text.length() > MAX_TITLE || text.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidInput("jobTitle");
        }
        return text;
    }

    /** A work phone: blank means none; else an optional +, digits, spaces, hyphens and brackets, 5 to 32 characters. */
    static String workPhone(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (!PHONE.matcher(text).matches()) {
            throw new InvalidInput("workPhone");
        }
        return text;
    }
}
