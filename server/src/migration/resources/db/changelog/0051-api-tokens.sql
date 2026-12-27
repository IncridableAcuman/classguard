--liquibase formatted sql

--changeset classguard:0051-api-tokens splitStatements:false
--comment: Map 19.1 to 19.3 and 19.9 (D-227): API tokens of an organization for other programs (reports in Power BI or Excel, scripts, monitoring). A token reads only (GET), holds a chosen set of reading permissions, reaches the whole organization, ends at its expiry (at most one year) or when it is revoked. Only the SHA-256 of the value is stored; the value is shown once. lookup.api_token finds an active token by that hash before the organization is known.
CREATE TABLE app.api_token (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    prefix text NOT NULL CHECK (prefix ~ '^cg_[A-Za-z0-9_-]{6}$'),
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    permissions text[] NOT NULL CHECK (cardinality(permissions) BETWEEN 1 AND 4
        AND permissions <@ ARRAY['device.read', 'policy.read', 'audit.read', 'data.export']::text[]),
    created_by uuid NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at AND expires_at <= created_at + interval '366 days'),
    last_used_at timestamptz CHECK (last_used_at >= created_at),
    revoked_at timestamptz CHECK (revoked_at >= created_at),
    revoked_by_name text CHECK (length(revoked_by_name) BETWEEN 1 AND 200),
    CHECK ((revoked_at IS NULL) = (revoked_by_name IS NULL)),
    PRIMARY KEY (organization_id, id)
);
CREATE INDEX api_token_time ON app.api_token (organization_id, created_at DESC, id);

ALTER TABLE app.api_token ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.api_token FORCE ROW LEVEL SECURITY;
CREATE POLICY api_token_own ON app.api_token
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

REVOKE ALL ON app.api_token FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.api_token TO classguard_app;
GRANT UPDATE (last_used_at, revoked_at, revoked_by_name) ON app.api_token TO classguard_app;

-- Each request with a token: its organization and identifier, found by the hash of the value (active ones only).
GRANT SELECT (organization_id, id, token_hash, revoked_at, expires_at) ON app.api_token TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.api_token(token_hash text)
    RETURNS TABLE (organization_id uuid, token_id uuid)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT t.organization_id, t.id
      FROM app.api_token t
     WHERE t.token_hash = api_token.token_hash AND t.revoked_at IS NULL AND t.expires_at > now()
$$;

REVOKE ALL ON FUNCTION lookup.api_token(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.api_token(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 51 WHERE version = 50;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
