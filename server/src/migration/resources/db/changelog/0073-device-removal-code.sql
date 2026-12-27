--liquibase formatted sql

--changeset classguard:0073-device-removal-code splitStatements:false
--comment: Map 6.15 (D-267): the one-time removal code of a device. A holder of device.manage creates it on the device page; it is stored only as the SHA-256 of '<device id>:<code>' with its expiry (24 hours), the time and the creator's name, and a new code replaces the earlier one. While it is open the heartbeat answer carries a permit signed with the rules key, and the agent lets itself be removed only with that code.
ALTER TABLE app.device
    ADD COLUMN removal_code_hash text CHECK (removal_code_hash ~ '^[0-9a-f]{64}$'),
    ADD COLUMN removal_code_expires_at timestamptz,
    ADD COLUMN removal_code_created_at timestamptz,
    ADD COLUMN removal_code_created_by text CHECK (length(removal_code_created_by) BETWEEN 1 AND 200),
    ADD CONSTRAINT device_removal_code_whole CHECK (
        (removal_code_hash IS NULL) = (removal_code_expires_at IS NULL)
        AND (removal_code_hash IS NULL) = (removal_code_created_at IS NULL)
        AND (removal_code_hash IS NULL) = (removal_code_created_by IS NULL));
GRANT UPDATE (removal_code_hash, removal_code_expires_at, removal_code_created_at, removal_code_created_by)
    ON app.device TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 73 WHERE version = 72;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
