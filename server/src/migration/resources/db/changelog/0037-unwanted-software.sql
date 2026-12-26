--liquibase formatted sql

--changeset classguard:0037-unwanted-software splitStatements:false
--comment: APP-01 (application map 9.3, 9.4, 9.6): the organization's list of unwanted programs. A program installed on a device (app.device_software) whose name contains a pattern (case ignored) is shown as a finding. Detection only: nothing is blocked or removed. Changes are audited (software.unwanted_added, software.unwanted_removed).
CREATE TABLE app.unwanted_software (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    pattern text NOT NULL CHECK (length(pattern) BETWEEN 2 AND 100 AND pattern !~ '[[:cntrl:]]'
        AND pattern = btrim(pattern)),
    note text CHECK (length(note) BETWEEN 1 AND 200 AND note !~ '[[:cntrl:]]'),
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    PRIMARY KEY (organization_id, id)
);
CREATE UNIQUE INDEX unwanted_software_pattern ON app.unwanted_software (organization_id, lower(pattern));

ALTER TABLE app.unwanted_software ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.unwanted_software FORCE ROW LEVEL SECURITY;
CREATE POLICY unwanted_software_own ON app.unwanted_software
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.unwanted_software FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.unwanted_software TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 37 WHERE version = 36;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
