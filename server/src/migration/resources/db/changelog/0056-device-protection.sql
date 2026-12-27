--liquibase formatted sql

--changeset classguard:0056-device-protection splitStatements:false
--comment: Map section 20 (D-239). FR-INV-002 and FR-INV-004 (SRS §7.3 "disk encryption, firewall, screen lock" and "number of missing updates and time of check"): the protection state of the latest inventory report that carried one, on or off per part; NULL is unknown, with a reason in protection_unknown (an object of part name to text). protection_at is the database time of the last report with a protection part, NULL before the first. updates_checked_at is the device's time of its update search (may be false, bounded by the server). FR-INV-001 "on request" and FR-AGENT-006: a device task of the new kind inventory asks the agent for a report at once.
ALTER TABLE app.device_inventory
    ADD COLUMN disk_encryption text CHECK (disk_encryption IN ('on', 'off')),
    ADD COLUMN firewall text CHECK (firewall IN ('on', 'off')),
    ADD COLUMN screen_lock text CHECK (screen_lock IN ('on', 'off')),
    ADD COLUMN updates_missing integer CHECK (updates_missing BETWEEN 0 AND 100000),
    ADD COLUMN updates_checked_at timestamptz,
    ADD COLUMN protection_unknown jsonb NOT NULL DEFAULT '{}'::jsonb
        CHECK (jsonb_typeof(protection_unknown) = 'object' AND length(protection_unknown::text) <= 2000),
    ADD COLUMN protection_at timestamptz,
    ADD CONSTRAINT device_inventory_updates_checked CHECK ((updates_missing IS NULL) OR (updates_checked_at IS NOT NULL));
GRANT UPDATE (disk_encryption, firewall, screen_lock, updates_missing, updates_checked_at, protection_unknown,
    protection_at) ON app.device_inventory TO classguard_app;

ALTER TABLE app.device_task DROP CONSTRAINT device_task_kind_check;
ALTER TABLE app.device_task ADD CONSTRAINT device_task_kind_check
    CHECK (kind IN ('lock', 'restart', 'shutdown', 'sign_out', 'diagnose', 'command', 'inventory'));

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 56 WHERE version = 55;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
