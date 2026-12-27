--liquibase formatted sql

--changeset classguard:0061-delayed-reset splitStatements:false
--comment: FR-IAM-009 criterion 4 (map 1.11). When the password and the second factor of one account are reset within 7 days, the second reset waits 24 hours: it is kept in pending_reset (a password reset with the hash of its one-time password) and applied by the job pending_reset_apply; the user and every owner are told and may stop it. password_reset_at records when an administrator last reset the password, like factor_reset_at for the factor. At most one reset waits per account; the hash is removed when the reset is applied or stopped.

ALTER TABLE app.user_account ADD COLUMN password_reset_at timestamptz;
GRANT UPDATE (password_reset_at) ON app.user_account TO classguard_app;

CREATE TABLE app.pending_reset (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    kind text NOT NULL CHECK (kind IN ('password', 'factor')),
    password_hash text CHECK (length(password_hash) <= 500),
    requested_by uuid NOT NULL,
    requested_by_name text CHECK (length(requested_by_name) <= 200),
    reason text CHECK (length(reason) <= 500),
    requested_at timestamptz NOT NULL,
    effective_at timestamptz NOT NULL CHECK (effective_at > requested_at),
    state text NOT NULL DEFAULT 'waiting' CHECK (state IN ('waiting', 'applied', 'stopped')),
    finished_at timestamptz CHECK (finished_at >= requested_at),
    finished_by_name text CHECK (length(finished_by_name) <= 200),
    CHECK ((state = 'waiting') = (finished_at IS NULL)),
    CHECK (kind = 'password' OR password_hash IS NULL),
    CHECK (state <> 'waiting' OR kind = 'factor' OR password_hash IS NOT NULL),
    CHECK (state = 'waiting' OR password_hash IS NULL),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX pending_reset_one_waiting ON app.pending_reset (organization_id, user_id) WHERE state = 'waiting';
CREATE INDEX pending_reset_due ON app.pending_reset (organization_id, effective_at) WHERE state = 'waiting';
ALTER TABLE app.pending_reset ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.pending_reset FORCE ROW LEVEL SECURITY;
CREATE POLICY pending_reset_own ON app.pending_reset
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.pending_reset FROM PUBLIC;
GRANT SELECT, INSERT ON app.pending_reset TO classguard_app;
GRANT UPDATE (state, finished_at, finished_by_name, password_hash) ON app.pending_reset TO classguard_app;

-- The forced row rules also bind the owner: the job row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('pending_reset_apply', now());

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 61 WHERE version = 60;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
