--liquibase formatted sql

--changeset classguard:0082-wake-and-screen-lock splitStatements:false
--comment: Map 11 (D-280): three new device task kinds. wake turns on a computer that is off with a Wake-on-LAN packet; the packet cannot cross the internet, so the task is given to another computer that is online on the same network or in the same room, and wake_device_id names the computer to wake (its hardware addresses come from its last inventory, D-273). screen_lock covers the screen with a notice for lock_minutes (1 to 240) with an optional lock_message of at most 200 characters; screen_unlock ends it. Like every task they expire after 15 minutes and are signed (D-256).
ALTER TABLE app.device_task DROP CONSTRAINT device_task_kind_check;
ALTER TABLE app.device_task ADD CONSTRAINT device_task_kind_check
    CHECK (kind IN ('lock', 'restart', 'shutdown', 'sign_out', 'diagnose', 'command', 'inventory', 'install',
        'uninstall', 'file', 'screen', 'wake', 'screen_lock', 'screen_unlock'));
ALTER TABLE app.device_task
    ADD COLUMN wake_device_id uuid,
    ADD COLUMN lock_minutes integer CHECK (lock_minutes BETWEEN 1 AND 240),
    ADD COLUMN lock_message text CHECK (length(lock_message) BETWEEN 1 AND 200
        AND lock_message !~ '[\x01-\x1f\x7f]'),
    ADD CONSTRAINT device_task_wake_device FOREIGN KEY (organization_id, wake_device_id)
        REFERENCES app.device (organization_id, id),
    ADD CONSTRAINT device_task_wake CHECK ((kind = 'wake') = (wake_device_id IS NOT NULL)),
    ADD CONSTRAINT device_task_wake_other CHECK (wake_device_id IS DISTINCT FROM device_id),
    ADD CONSTRAINT device_task_lock CHECK ((kind = 'screen_lock') = (lock_minutes IS NOT NULL)),
    ADD CONSTRAINT device_task_lock_message CHECK (lock_message IS NULL OR kind = 'screen_lock');
CREATE INDEX device_task_wake_device ON app.device_task (organization_id, wake_device_id, created_at DESC, id DESC)
    WHERE wake_device_id IS NOT NULL;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 82 WHERE version = 81;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
