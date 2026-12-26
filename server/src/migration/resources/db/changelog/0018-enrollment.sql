--liquibase formatted sql

--changeset classguard:0018-enrollment splitStatements:false
--comment: M4-1 enrollment (FR-DEV-002, SRS §6.3 POST /agent/v1/enroll; D-110 option A, D-158, D-159, D-160, PA-11; plan M4_1_IMPLEMENTATION_PLAN §5). The application account may create a pending device and its credential, and mark a token used (state, used_at, device_id); the table checks from 0016 still allow a use only once and only before the end. Restrictive insert rules keep a new device pending with no lifecycle time and a new credential not ended and never used, whatever the application sends. One early lookup (DATABASE_ARCHITECTURE §3.4): the organization and identity of a token by the SHA-256 hash of its value (state and end are read again under a row lock in the organization context). No lookup of credentials across organizations: the UNIQUE fingerprint is the only guard (AC-05.3). Refused enrollments above the limit of single records get their own counter in both audit window tables (D-160), apart from sign-in.
GRANT INSERT ON app.device TO classguard_app;
GRANT INSERT ON app.device_credential TO classguard_app;
GRANT UPDATE (used_at, device_id) ON app.enrollment_token TO classguard_app;

-- A new device is pending, not a suspected copy, with no lifecycle time; a new credential has not ended and was never
-- used. Restrictive: they hold in addition to the organization rules of 0014.
CREATE POLICY device_insert_pending ON app.device AS RESTRICTIVE FOR INSERT TO classguard_app
    WITH CHECK (state = 'pending' AND suspected_copy = false AND activated_at IS NULL AND revoked_at IS NULL
                AND retirement_requested_at IS NULL AND retired_at IS NULL AND removal_confirmed IS NULL
                AND last_seen_at IS NULL AND earlier_device_id IS NULL AND revision = 1);
CREATE POLICY device_credential_insert_new ON app.device_credential AS RESTRICTIVE FOR INSERT TO classguard_app
    WITH CHECK (ended_at IS NULL AND end_reason IS NULL AND first_used_at IS NULL);

-- D-160: refused enrollments above the limit of single records, counted per log and window.
ALTER TABLE app.organization_audit_window ADD COLUMN enrollment_refused integer NOT NULL DEFAULT 0
    CHECK (enrollment_refused >= 0);
ALTER TABLE app.platform_audit_window ADD COLUMN enrollment_refused integer NOT NULL DEFAULT 0
    CHECK (enrollment_refused >= 0);
GRANT UPDATE (enrollment_refused) ON app.organization_audit_window TO classguard_app;
GRANT UPDATE (enrollment_refused) ON app.platform_audit_window TO classguard_app;

GRANT SELECT (organization_id, id, token_hash) ON app.enrollment_token TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.enrollment_token(token_hash text)
    RETURNS TABLE (organization_id uuid, token_id uuid)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT t.organization_id, t.id
      FROM app.enrollment_token t
     WHERE t.token_hash = enrollment_token.token_hash
$$;

REVOKE ALL ON FUNCTION lookup.enrollment_token(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.enrollment_token(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 18 WHERE version = 17;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
