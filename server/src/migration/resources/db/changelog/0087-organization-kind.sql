--liquibase formatted sql

--changeset classguard:0087-organization-kind splitStatements:false
--comment: D-288. Guardix serves any organization: each one has a kind (school, college, company, government, other) that chooses the words the console uses. Existing organizations are schools. The Platform Operator sets it at creation; only the Owner changes it, with the revision.

ALTER TABLE app.organization ADD COLUMN kind text NOT NULL DEFAULT 'school'
    CHECK (kind IN ('school', 'college', 'company', 'government', 'other'));
GRANT UPDATE (kind) ON app.organization TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 87 WHERE version = 86;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
