package uz.classguard.organization.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.InvitationToken;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OrganizationKind;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.api.OrganizationCreation;
import uz.classguard.organization.api.Role;
import uz.classguard.organization.api.SignInName;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * FR-ORG-001 inside the server (M1: no route, AT-013). Lock order of DATABASE_ARCHITECTURE §3: data rows, then the
 * chain of the new organization, then the platform chain. A used sign-in name is found by the unique index (23505 on
 * the first statement), because no other organization is visible in the context of the new one; the refusal is then
 * recorded in its own platform transaction.
 */
@Service
class OrganizationCreationService implements OrganizationCreation {

    /** FR-ORG-002: an invitation link is valid for 72 hours. */
    static final Duration INVITATION_VALIDITY = Duration.ofHours(72);

    static final String ACTION = "organization.created";

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;
    private final AuditStorageState storageState;
    /** Map 18.1 (D-268): the language a new organization starts with. */
    private uz.classguard.platform.api.ServiceState settings = uz.classguard.platform.api.ServiceState.NONE;

    @Autowired
    OrganizationCreationService(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.platform.api.ServiceState settings) {
        this(storage, audit, Clock.systemUTC(), storageState);
        this.settings = settings;
    }

    /** For tests that do not concern the storage state. */
    OrganizationCreationService(Storage storage, AuditLog audit) {
        this(storage, audit, Clock.systemUTC(), () -> false);
    }

    OrganizationCreationService(Storage storage, AuditLog audit, Clock clock) {
        this(storage, audit, clock, () -> false);
    }

    OrganizationCreationService(Storage storage, AuditLog audit, Clock clock, AuditStorageState storageState) {
        this.storage = storage;
        this.audit = audit;
        this.clock = clock;
        this.storageState = storageState;
    }

    private record Checked(String displayName, SignInName signInName, EmailAddress ownerEmail,
            String recoveryContact, OrganizationKind kind) {
    }

    /** Result of the creation transaction; a used name is a value, because the transaction is already lost. */
    private sealed interface Attempt {
        record Done(CreationResult.Created created) implements Attempt {
        }

        record NameUsed() implements Attempt {
        }
    }

    @Override
    public CreationResult create(NewOrganization input, OperatorActor actor) {
        // FR-AUD-004/12: in the storage state an ordinary change gets 503 and is not performed.
        storageState.refuseOrdinaryChange();
        Checked checked;
        try {
            checked = check(input);
        } catch (InvalidInput e) {
            recordRefusal(actor, null, e.field(), "invalid_value");
            return new CreationResult.Refused(CreationResult.Reason.INVALID_VALUE, e.field());
        }
        OrganizationId organization = new OrganizationId(UUID.randomUUID());
        // Read before the organization's transaction: the platform settings are not readable inside it.
        String language = settings.settings().defaultLanguage();
        Attempt attempt = storage.inOrganization(organization, Access.READ_WRITE,
                session -> createIn(session, organization, checked, actor, language));
        if (attempt instanceof Attempt.Done done) {
            return done.created();
        }
        recordRefusal(actor, checked.signInName(), "signInName", "sign_in_name_used");
        return new CreationResult.Refused(CreationResult.Reason.SIGN_IN_NAME_USED, "signInName");
    }

    private Attempt createIn(StorageSession session, OrganizationId organization, Checked checked,
            OperatorActor actor, String language) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        try {
            session.update("INSERT INTO app.organization (id, sign_in_name, display_name, state, created_at,"
                    + " recovery_contact, language, kind, revision) VALUES (?, ?, ?, 'active', ?, ?, ?, ?, 1)",
                    organization, checked.signInName().value(), checked.displayName(), now, checked.recoveryContact(),
                    language, checked.kind().code());
        } catch (StorageException.Conflict e) {
            if ("23505".equals(e.sqlState())) {
                return new Attempt.NameUsed();
            }
            throw e;
        }
        UUID invitationId = UUID.randomUUID();
        InvitationToken token = InvitationSecrets.newToken();
        Instant expires = now.plus(INVITATION_VALIDITY);
        session.update("INSERT INTO app.invitation (organization_id, id, email, role, first_owner, token_hash,"
                + " created_at, expires_at, state, revision) VALUES (?, ?, ?, ?, true, ?, ?, ?, 'open', 1)",
                organization, invitationId, checked.ownerEmail().value(), Role.OWNER.code(),
                InvitationSecrets.hash(token), now, expires);

        // D-218: every new organization starts with a trial (30 days, 10 computers).
        SubscriptionService.startTrial(session, now, actor.operatorName());
        audit.startOrganizationChain(session);
        TreeMap<String, String> own = new TreeMap<>();
        own.put("display_name", checked.displayName());
        own.put("kind", checked.kind().code());
        own.put("invitation_id", invitationId.toString());
        own.put("invitation_email", checked.ownerEmail().value());
        own.put("invitation_role", Role.OWNER.code());
        own.put("invitation_expires_at", expires.toString());
        own.put("recovery_contact_recorded", checked.recoveryContact() == null ? "no" : "yes");
        audit.recordInOrganization(session, record(actor, AuditResult.SUCCESS, organization.value(),
                checked.signInName().value(), own));

        session.changeToPlatform();
        TreeMap<String, String> platform = new TreeMap<>();
        platform.put("invitation_id", invitationId.toString());
        audit.recordInPlatform(session, record(actor, AuditResult.SUCCESS, organization.value(),
                checked.signInName().value(), platform));
        return new Attempt.Done(new CreationResult.Created(organization, invitationId, token, expires));
    }

    /** D-65: a refused creation only in the platform log; a wrong form without the typed text. */
    private void recordRefusal(OperatorActor actor, SignInName knownName, String field, String reason) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("reason", reason);
        details.put("field", field);
        storage.inPlatform(Access.READ_WRITE, session -> audit.recordInPlatform(session,
                record(actor, AuditResult.REFUSED, null, knownName == null ? null : knownName.value(), details)));
    }

    private static AuditRecord record(OperatorActor actor, AuditResult result, UUID target, String targetName,
            TreeMap<String, String> details) {
        return new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(), actor.operatorName(),
                actor.networkAddress(), ACTION, result, "organization", target, targetName, details);
    }

    private static Checked check(NewOrganization input) {
        SignInName signInName = SignInName.parse(input.signInName());
        EmailAddress ownerEmail = EmailAddress.parse(input.ownerEmail(), "ownerEmail");
        String displayName = freeText(input.displayName(), 200, "name");
        String recovery = input.recoveryContact() == null ? null
                : freeText(input.recoveryContact(), 500, "recoveryContact");
        OrganizationKind kind = input.kind() == null ? OrganizationKind.DEFAULT
                : OrganizationKind.of(input.kind()).orElseThrow(() -> new InvalidInput("kind"));
        return new Checked(displayName, signInName, ownerEmail, recovery, kind);
    }

    /** Free text, never converted (SRS §6.1): 1 to {@code max} characters, not blank, no control character. */
    private static String freeText(String value, int max, String field) {
        return FreeText.check(value, max, field);
    }
}
