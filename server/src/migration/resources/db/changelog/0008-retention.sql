--liquibase formatted sql

--changeset classguard:0008-retention splitStatements:false
--comment: M1 part 8 (DATABASE_ARCHITECTURE §3, D-41, D-53, D-121): rights of the retention account for its first task, the deletion of failed sign-ins after 24 hours, with one platform audit record per run. Its other rights (organization data, audit records, sessions, links) come with the parts that need them.
GRANT SELECT ON app.structure_version TO classguard_retention;
GRANT SELECT, DELETE ON app.sign_in_failure TO classguard_retention;
-- The audit tables belong to the partition owner (§3.1, NV-6).
SET LOCAL ROLE classguard_partition_owner;
GRANT SELECT, INSERT ON audit.platform_record TO classguard_retention;
RESET ROLE;
GRANT SELECT ON app.platform_chain TO classguard_retention;
GRANT UPDATE (last_position, last_value) ON app.platform_chain TO classguard_retention;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 8 WHERE version = 7;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
