--liquibase formatted sql

--changeset classguard:0030-device-applied-rules splitStatements:false
--comment: Classroom track C-6 (live status): the checksum of the signed rules the agent reports as applied in its heartbeat, and the database time when that value last changed. Latest value only; the agent's own events (browsers stopped, rules refused, policies failed) go to app.device_event.
ALTER TABLE app.device
    ADD COLUMN applied_rules_checksum text CHECK (applied_rules_checksum ~ '^[0-9a-f]{64}$'),
    ADD COLUMN applied_rules_at timestamptz,
    ADD CONSTRAINT device_applied_rules_both CHECK ((applied_rules_checksum IS NULL) = (applied_rules_at IS NULL));
GRANT UPDATE (applied_rules_checksum, applied_rules_at) ON app.device TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 30 WHERE version = 29;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
