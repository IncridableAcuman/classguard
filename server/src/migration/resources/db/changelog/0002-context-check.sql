--liquibase formatted sql

--changeset classguard:0002-context-check splitStatements:false
--comment: Change file 2 (D-95): check table of the organization and platform context, with forced row rules. A row with an organization is visible only in the context of that organization; a row without one only in the platform context; without a context nothing is visible. Owner: migration. Application: read, add, remove.
CREATE TABLE app.context_check (
    organization_id uuid,
    id bigint NOT NULL,
    note text NOT NULL,
    CONSTRAINT context_check_key UNIQUE NULLS NOT DISTINCT (organization_id, id)
);
ALTER TABLE app.context_check ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.context_check FORCE ROW LEVEL SECURITY;
CREATE POLICY context_check_organization ON app.context_check
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
CREATE POLICY context_check_platform ON app.context_check
    USING (current_setting('classguard.context', true) = 'platform' AND organization_id IS NULL)
    WITH CHECK (current_setting('classguard.context', true) = 'platform' AND organization_id IS NULL);
REVOKE ALL ON app.context_check FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.context_check TO classguard_app;
-- Data change with a row count check (D-95): exactly the one row of version 1 becomes version 2.
DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 2 WHERE version = 1;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
