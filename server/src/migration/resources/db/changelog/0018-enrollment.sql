--liquibase formatted sql

--changeset classguard:0018-enrollment splitStatements:false
--comment: M4-1 enrollment (FR-DEV-002, SRS §6.5 POST /agent/v1/enroll; D-110 A, D-156, D-158 A, D-159, D-160 approved 2026-12-26). The application account may now create a pending device and its credential and mark a token as used (once, before its end: checks of 0016). Two early lookups (DATABASE_ARCHITECTURE §3.4): by the hash of an enrollment token (organization, token, state, end) and by the fingerprint of a device key (organization, device, state, end of the credential), each returning only these values. A credential ends 90 days after its start (FR-AGENT-004). Refused enrollments get their own counter in the 15-minute windows (FR-AUD-004/2, D-160), apart from sign-in failures.

-- Credentials: the end after 90 days is stored. No credential exists before this change (the application account had
-- no INSERT right); rows written by hand in a test database get their end from their start.
ALTER TABLE app.device_credential ADD COLUMN expires_at timestamptz;
UPDATE app.device_credential SET expires_at = started_at + interval '90 days';
ALTER TABLE app.device_credential ALTER COLUMN expires_at SET NOT NULL;
ALTER TABLE app.device_credential ADD CONSTRAINT device_credential_lifetime
    CHECK (expires_at = started_at + interval '90 days');
ALTER TABLE app.device_credential ADD CONSTRAINT device_credential_key_protection
    CHECK (key_protection IS NULL OR key_protection ~ '^[a-z_]{1,40}$');

-- D-110 A: enrollment creates the device (pending) and its credential, and uses the token, in one transaction.
GRANT INSERT ON app.device TO classguard_app;
GRANT INSERT ON app.device_credential TO classguard_app;
GRANT UPDATE (used_at, device_id) ON app.enrollment_token TO classguard_app;

-- D-160: refused enrollments above the limit of single records are counted per log and window.
ALTER TABLE app.organization_audit_window ADD COLUMN enrollment_refused integer NOT NULL DEFAULT 0
    CHECK (enrollment_refused >= 0);
ALTER TABLE app.platform_audit_window ADD COLUMN enrollment_refused integer NOT NULL DEFAULT 0
    CHECK (enrollment_refused >= 0);
GRANT UPDATE (enrollment_refused) ON app.organization_audit_window TO classguard_app;
GRANT UPDATE (enrollment_refused) ON app.platform_audit_window TO classguard_app;

-- Early lookups (§3.4): only these columns.
GRANT SELECT (organization_id, id, token_hash, state, expires_at) ON app.enrollment_token TO classguard_lookup_owner;
GRANT SELECT (organization_id, id, device_id, fingerprint, ended_at, expires_at) ON app.device_credential
    TO classguard_lookup_owner;
GRANT SELECT (organization_id, id, state) ON app.device TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

-- Enrollment: organization, token, state and end of a token, found by the SHA-256 hash of its value. The enrollment
-- then works only in the context of that organization and checks everything again under a row lock.
CREATE FUNCTION lookup.enrollment_token(token_hash text)
    RETURNS TABLE (organization_id uuid, token_id uuid, state text, expires_at timestamptz)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT t.organization_id, t.id, t.state, t.expires_at
      FROM app.enrollment_token t
     WHERE t.token_hash = enrollment_token.token_hash
$$;

-- A device key (SHA-256 of its SubjectPublicKeyInfo, unique on the platform, AC-05.3): organization, device and its
-- state, and the end of the credential. Used by enrollment to refuse a key that is already a credential.
CREATE FUNCTION lookup.device_credential(fingerprint text)
    RETURNS TABLE (organization_id uuid, device_id uuid, credential_id uuid, device_state text,
                   ended_at timestamptz, expires_at timestamptz)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT c.organization_id, c.device_id, c.id, d.state, c.ended_at, c.expires_at
      FROM app.device_credential c
      JOIN app.device d ON d.organization_id = c.organization_id AND d.id = c.device_id
     WHERE c.fingerprint = device_credential.fingerprint
$$;

REVOKE ALL ON FUNCTION lookup.enrollment_token(text), lookup.device_credential(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.enrollment_token(text), lookup.device_credential(text) TO classguard_app;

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
