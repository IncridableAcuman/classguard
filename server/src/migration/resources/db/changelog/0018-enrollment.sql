--liquibase formatted sql

--changeset classguard:0018-enrollment splitStatements:false
--comment: M4-1 enrollment (FR-DEV-002, SRS §6.3 POST /agent/v1/enroll; D-110 option A, D-158, D-159, D-160, PA-11 approved on 2026-12-26, register §1.24). The application account may now create a pending device and its credential, and mark a token used (state, used_at, device_id) — the table checks from 0016 still allow a use only once and only before the end. Two early lookups (DATABASE_ARCHITECTURE §3.4): the organization and identity of a token by the SHA-256 hash of its value (no state: state and end are checked again under a row lock in the organization context), and whether a key fingerprint is already the credential of any device in any organization (AC-05.3; the UNIQUE constraint stays the final guard). No new table, no column.
GRANT INSERT ON app.device TO classguard_app;
GRANT INSERT ON app.device_credential TO classguard_app;
GRANT UPDATE (used_at, device_id) ON app.enrollment_token TO classguard_app;

GRANT SELECT (organization_id, id, token_hash) ON app.enrollment_token TO classguard_lookup_owner;
GRANT SELECT (fingerprint) ON app.device_credential TO classguard_lookup_owner;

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

CREATE FUNCTION lookup.device_fingerprint_taken(fingerprint text)
    RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT EXISTS (SELECT 1 FROM app.device_credential c WHERE c.fingerprint = device_fingerprint_taken.fingerprint)
$$;

REVOKE ALL ON FUNCTION lookup.device_fingerprint_taken(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.device_fingerprint_taken(text) TO classguard_app;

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
