--liquibase formatted sql

--changeset classguard:0013-password-reset splitStatements:false
--comment: FR-IAM-009 (SRS §6.2 POST /api/v1/users/{id}/password-reset and POST /api/v1/password-resets/complete, §7.1 PasswordReset "hash, reason, start, expiry, state", DATABASE_ARCHITECTURE §3 way 3): a reset started by an owner for another user of the same organization. Only the SHA-256 hash of the link is stored. At most one open reset per user (a newer reset replaces the older one, criterion 1). The early lookup gives organization, identity, state and end of a reset by the hash of its link; the completion then works only in that organization's context and checks state and end again under a row lock. Retention (30 days after the end) is a later part.
CREATE TABLE app.password_reset (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    started_by uuid NOT NULL,
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    reason text NOT NULL CHECK (length(reason) BETWEEN 1 AND 500),
    started_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > started_at),
    state text NOT NULL CHECK (state IN ('open', 'completed', 'replaced')),
    ended_at timestamptz CHECK (ended_at >= started_at),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id),
    FOREIGN KEY (organization_id, started_by) REFERENCES app.user_account (organization_id, id),
    CHECK (started_by <> user_id),
    CHECK ((state = 'open') = (ended_at IS NULL))
);
CREATE UNIQUE INDEX password_reset_one_open ON app.password_reset (organization_id, user_id) WHERE state = 'open';
ALTER TABLE app.password_reset ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.password_reset FORCE ROW LEVEL SECURITY;
CREATE POLICY password_reset_own ON app.password_reset
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.password_reset FROM PUBLIC;
GRANT SELECT, INSERT ON app.password_reset TO classguard_app;
GRANT UPDATE (state, ended_at) ON app.password_reset TO classguard_app;

GRANT SELECT (organization_id, id, token_hash, state, expires_at) ON app.password_reset TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.password_reset(token_hash text)
    RETURNS TABLE (organization_id uuid, reset_id uuid, state text, expires_at timestamptz)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT r.organization_id, r.id, r.state, r.expires_at
      FROM app.password_reset r
     WHERE r.token_hash = password_reset.token_hash
$$;

REVOKE ALL ON FUNCTION lookup.password_reset(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.password_reset(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 13 WHERE version = 12;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
