package uz.classguard.organization.api;

import java.time.Instant;
import java.util.UUID;
import uz.classguard.platform.api.OrganizationId;

/** Outcome of FR-ORG-001: created, or refused with the reason that the route of M2 turns into 409 or 422. */
public sealed interface CreationResult {

    /** The organization, its first owner invitation (open) and both audit records exist. */
    record Created(OrganizationId organization, UUID invitationId, InvitationToken invitationToken,
            Instant invitationExpiresAt) implements CreationResult {
    }

    /** Nothing was created; the refusal is recorded in the platform log (D-65). */
    record Refused(Reason reason, String field) implements CreationResult {
    }

    enum Reason {
        /** 409, only to the operator. */
        SIGN_IN_NAME_USED,
        /** 422 with the field name. */
        INVALID_VALUE
    }
}
