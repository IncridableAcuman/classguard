--liquibase formatted sql

--changeset classguard:0064-device-tags splitStatements:false
--comment: Device map 5.16 (D-248): free tags on a device, set by a holder of device.manage within its scope. At most 10 tags per device, each 1 to 30 characters of letters, digits, space, '-', '_' and '.', no tag twice on one device regardless of capital letters (the server checks the characters and duplicates; the database keeps the count and total length). Tags filter the device list and its export; they give no access and no rules.
ALTER TABLE app.device
    ADD COLUMN tags text[] NOT NULL DEFAULT '{}'
        CHECK (cardinality(tags) <= 10 AND length(array_to_string(tags, '')) <= 300
            AND array_position(tags, NULL) IS NULL);
GRANT UPDATE (tags) ON app.device TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 64 WHERE version = 63;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
