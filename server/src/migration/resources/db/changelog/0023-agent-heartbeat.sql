--liquibase formatted sql

--changeset classguard:0023-agent-heartbeat splitStatements:false
--comment: Classroom track C-5a (D-157 heartbeat every 30 s, D-169, D-173, D-174): POST /agent/v1/heartbeat (SRS §6.3, FR-MON-001, FR-DEV-002 step 4). One early lookup of DATABASE_ARCHITECTURE §3.4: the organization and device of a not ended credential by the fingerprint of the device key proven in the TLS connection (state and lifetime are read again under a row lock in the organization context). The application account may write the server time of the last heartbeat, activate a pending device, mark the first use of a credential, and keep the account signed in now with its administrator flag (only the latest value, no history; D-174). The account name is at most 256 characters without control characters.
ALTER TABLE app.device
    ADD COLUMN session_account text CHECK (length(session_account) BETWEEN 1 AND 256
        AND session_account !~ '[[:cntrl:]]'),
    ADD COLUMN session_account_admin boolean,
    ADD CONSTRAINT device_session_admin_with_account
        CHECK ((session_account IS NULL) = (session_account_admin IS NULL));

GRANT UPDATE (last_seen_at, activated_at, agent_version, os_version, session_account, session_account_admin)
    ON app.device TO classguard_app;
GRANT UPDATE (first_used_at) ON app.device_credential TO classguard_app;

GRANT SELECT (organization_id, device_id, fingerprint, ended_at) ON app.device_credential TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.device_credential(fingerprint text)
    RETURNS TABLE (organization_id uuid, device_id uuid)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT c.organization_id, c.device_id
      FROM app.device_credential c
     WHERE c.fingerprint = device_credential.fingerprint
       AND c.ended_at IS NULL
$$;

REVOKE ALL ON FUNCTION lookup.device_credential(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.device_credential(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 23 WHERE version = 22;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
