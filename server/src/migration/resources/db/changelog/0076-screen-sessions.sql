--liquibase formatted sql

--changeset classguard:0076-screen-sessions splitStatements:false
--comment: Map 11.7 and 11.8 (D-270): screen viewing only with consent. A screen session is asked for by a user with device.manage and a fresh verification; a signed device task of kind screen brings it to the computer, where the person at the computer accepts or refuses it. While it runs a banner is shown and the person can stop it. The pictures are never stored: the server keeps only the latest one in memory. This table records who asked, the answer, and how the session ended, for the audit and the device page.
CREATE TABLE app.screen_session (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    device_id uuid NOT NULL,
    requested_by uuid NOT NULL,
    requested_by_name text NOT NULL CHECK (length(requested_by_name) BETWEEN 1 AND 200),
    state text NOT NULL CHECK (state IN ('requested', 'active', 'refused', 'ended', 'expired')),
    created_at timestamptz NOT NULL,
    answered_at timestamptz,
    ended_at timestamptz,
    end_reason text CHECK (end_reason IN ('viewer', 'user', 'refused', 'no_answer', 'idle', 'time_limit',
        'agent_lost', 'not_supported', 'failed')),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    CHECK ((state IN ('requested', 'active')) = (ended_at IS NULL)),
    CHECK ((ended_at IS NULL) = (end_reason IS NULL)),
    CHECK (state <> 'active' OR answered_at IS NOT NULL),
    CHECK (answered_at IS NULL OR answered_at >= created_at),
    CHECK (ended_at IS NULL OR ended_at >= created_at)
);
-- One open session per computer.
CREATE UNIQUE INDEX screen_session_open ON app.screen_session (organization_id, device_id)
    WHERE state IN ('requested', 'active');
CREATE INDEX screen_session_device ON app.screen_session (organization_id, device_id, created_at DESC);

ALTER TABLE app.screen_session ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.screen_session FORCE ROW LEVEL SECURITY;
CREATE POLICY screen_session_own ON app.screen_session
    USING (current_setting('classguard.context', true) = 'organization'
        AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
        AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.screen_session FROM PUBLIC;
GRANT SELECT, INSERT ON app.screen_session TO classguard_app;
GRANT UPDATE (state, answered_at, ended_at, end_reason) ON app.screen_session TO classguard_app;

ALTER TABLE app.device_task DROP CONSTRAINT device_task_kind_check;
ALTER TABLE app.device_task ADD CONSTRAINT device_task_kind_check
    CHECK (kind IN ('lock', 'restart', 'shutdown', 'sign_out', 'diagnose', 'command', 'inventory', 'install',
        'uninstall', 'file', 'screen'));
ALTER TABLE app.device_task
    ADD COLUMN screen_session_id uuid,
    ADD CONSTRAINT device_task_screen_session FOREIGN KEY (organization_id, screen_session_id)
        REFERENCES app.screen_session (organization_id, id),
    ADD CONSTRAINT device_task_screen CHECK ((kind = 'screen') = (screen_session_id IS NOT NULL));

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 76 WHERE version = 75;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
