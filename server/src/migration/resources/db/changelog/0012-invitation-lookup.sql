--liquibase formatted sql

--changeset classguard:0012-invitation-lookup splitStatements:false
--comment: Slice step 2 (FR-ORG-002, SRS §6.2 POST /api/v1/invitations/accept, DATABASE_ARCHITECTURE §3 way 3 and §3.4 "Hash of an invitation link"): early lookup of the organization and identity of an invitation by the SHA-256 hash of its link, with state and end. The acceptance then works only in the context of that organization and checks state and end again under a row lock.
GRANT SELECT (organization_id, id, token_hash, state, expires_at) ON app.invitation TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.invitation(token_hash text)
    RETURNS TABLE (organization_id uuid, invitation_id uuid, state text, expires_at timestamptz)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT i.organization_id, i.id, i.state, i.expires_at
      FROM app.invitation i
     WHERE i.token_hash = invitation.token_hash
$$;

REVOKE ALL ON FUNCTION lookup.invitation(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.invitation(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 12 WHERE version = 11;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
