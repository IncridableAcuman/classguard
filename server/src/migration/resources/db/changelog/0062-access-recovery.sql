--liquibase formatted sql

--changeset classguard:0062-access-recovery splitStatements:false
--comment: FR-IAM-006 steps 2 to 6 (map 1.11, D-247). When no owner can help, the Platform Operator checks the identity of an owner through the organization's recovery contact and starts an access recovery for a lost password, a lost second factor or both. A one-time code is shown to the operator once and kept here only as an Argon2id hash. The waiting time (24 hours; 72 hours for an only owner or both credentials) counts from wait_from; the job access_recovery_check moves wait_from forward while the organization is suspended or after the job has not run for more than 1 hour. When it has passed: for a lost password, or both, the code becomes the owner's one-time password (and the factor is removed for both); for a lost factor the recovery is ready and the code is accepted once at the second step after the correct password, for 7 days. Any owner may stop it while it waits. recovery_contact_changed_at: when an owner last changed the contact; a changed contact is used only 7 days later (null: recorded at creation).

ALTER TABLE app.organization ADD COLUMN recovery_contact_changed_at timestamptz;
GRANT UPDATE (recovery_contact_changed_at) ON app.organization TO classguard_app;

CREATE TABLE app.access_recovery (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    lost text NOT NULL CHECK (lost IN ('password', 'factor', 'both')),
    code_hash text CHECK (length(code_hash) <= 500),
    contact text NOT NULL CHECK (length(contact) BETWEEN 1 AND 500),
    contact_note text NOT NULL CHECK (length(contact_note) BETWEEN 1 AND 500),
    started_by uuid NOT NULL,
    started_by_name text CHECK (length(started_by_name) <= 200),
    started_at timestamptz NOT NULL,
    wait_hours integer NOT NULL CHECK (wait_hours IN (24, 72)),
    wait_from timestamptz NOT NULL CHECK (wait_from >= started_at),
    checked_at timestamptz NOT NULL CHECK (checked_at >= started_at),
    state text NOT NULL DEFAULT 'waiting' CHECK (state IN ('waiting', 'ready', 'completed', 'stopped', 'expired')),
    ready_at timestamptz CHECK (ready_at >= started_at),
    finished_at timestamptz CHECK (finished_at >= started_at),
    finished_by_name text CHECK (length(finished_by_name) <= 200),
    CHECK ((state IN ('waiting', 'ready')) = (finished_at IS NULL)),
    CHECK ((state IN ('waiting', 'ready')) = (code_hash IS NOT NULL)),
    CHECK (state <> 'ready' OR (lost = 'factor' AND ready_at IS NOT NULL)),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX access_recovery_one_open ON app.access_recovery (organization_id, user_id)
    WHERE state IN ('waiting', 'ready');
CREATE INDEX access_recovery_open ON app.access_recovery (organization_id, started_at)
    WHERE state IN ('waiting', 'ready');
ALTER TABLE app.access_recovery ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.access_recovery FORCE ROW LEVEL SECURITY;
CREATE POLICY access_recovery_own ON app.access_recovery
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.access_recovery FROM PUBLIC;
GRANT SELECT, INSERT ON app.access_recovery TO classguard_app;
GRANT UPDATE (code_hash, wait_from, checked_at, state, ready_at, finished_at, finished_by_name)
    ON app.access_recovery TO classguard_app;

-- After the code of a ready recovery of a lost factor, the pending sign-in step turns into a registration.
GRANT UPDATE (step) ON app.sign_in_challenge TO classguard_app;

-- The forced row rules also bind the owner: the job row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('access_recovery_check', now());

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 62 WHERE version = 61;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
