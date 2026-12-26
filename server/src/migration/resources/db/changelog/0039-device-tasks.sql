--liquibase formatted sql

--changeset classguard:0039-device-tasks splitStatements:false
--comment: Map section 11 (D-200, D-201; FR-AGENT-006): typed device tasks. A task has one kind (lock, restart, shutdown, sign_out, diagnose, command), for command one name of the fixed catalog (never free text), an expiry 15 minutes after its creation and one final result. States: waiting (not fetched yet), delivered (fetched by the agent of the device key), succeeded, failed, cancelled (by an operator while waiting). A task still waiting or delivered after its expiry is shown as expired. Output is the agent's text of a diagnosis or catalog command, at most 16000 characters. Tasks of one room request share a batch identity.
CREATE TABLE app.device_task (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    device_id uuid NOT NULL,
    batch_id uuid,
    kind text NOT NULL CHECK (kind IN ('lock', 'restart', 'shutdown', 'sign_out', 'diagnose', 'command')),
    command text CHECK (command ~ '^[a-z][a-z_]{1,39}$'),
    state text NOT NULL CHECK (state IN ('waiting', 'delivered', 'succeeded', 'failed', 'cancelled')),
    created_at timestamptz NOT NULL,
    created_by uuid NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    expires_at timestamptz NOT NULL,
    delivered_at timestamptz CHECK (delivered_at >= created_at),
    finished_at timestamptz CHECK (finished_at >= created_at),
    result_message text CHECK (length(result_message) <= 500 AND result_message !~ '[\x01-\x08\x0b-\x1f\x7f]'),
    output text CHECK (length(output) <= 16000 AND output !~ '[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]'),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    FOREIGN KEY (organization_id, created_by) REFERENCES app.user_account (organization_id, id),
    CHECK ((kind = 'command') = (command IS NOT NULL)),
    CHECK (expires_at = created_at + interval '15 minutes'),
    CHECK ((state IN ('succeeded', 'failed', 'cancelled')) = (finished_at IS NOT NULL)),
    CHECK (state = 'waiting' OR state = 'cancelled' OR delivered_at IS NOT NULL),
    CHECK (output IS NULL OR state IN ('succeeded', 'failed'))
);
CREATE INDEX device_task_device ON app.device_task (organization_id, device_id, created_at DESC, id DESC);
CREATE INDEX device_task_open ON app.device_task (organization_id, device_id, created_at)
    WHERE state IN ('waiting', 'delivered');

ALTER TABLE app.device_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_task FORCE ROW LEVEL SECURITY;
CREATE POLICY device_task_own ON app.device_task
    USING (current_setting('classguard.context', true) = 'organization'
        AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
        AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_task FROM PUBLIC;
GRANT SELECT, INSERT ON app.device_task TO classguard_app;
GRANT UPDATE (state, delivered_at, finished_at, result_message, output) ON app.device_task TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 39 WHERE version = 38;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
