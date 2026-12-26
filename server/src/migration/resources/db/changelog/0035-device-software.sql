--liquibase formatted sql

--changeset classguard:0035-device-software splitStatements:false
--comment: FR-INV-001 AC-07.2 (application map 9.1, 9.5): the installed programs the agent reports with its inventory (PUT /agent/v1/inventory, field software): name, version and publisher from the system's program or package list. Current state only, replaced by every full report that carries the list; a program without a version has version ''. device_inventory.software_count is NULL while no list was received. Installs, removals and version changes go to the device history (SRS §7.4), not to the audit log.
CREATE TABLE app.device_software (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 200 AND name !~ '[[:cntrl:]]'),
    version text NOT NULL CHECK (length(version) <= 100 AND version !~ '[[:cntrl:]]'),
    publisher text CHECK (length(publisher) BETWEEN 1 AND 200 AND publisher !~ '[[:cntrl:]]'),
    PRIMARY KEY (organization_id, device_id, name, version),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device_inventory (organization_id, device_id)
);
CREATE INDEX device_software_name ON app.device_software (organization_id, lower(name));

ALTER TABLE app.device_software ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_software FORCE ROW LEVEL SECURITY;
CREATE POLICY device_software_own ON app.device_software
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_software FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.device_software TO classguard_app;

ALTER TABLE app.device_inventory ADD COLUMN software_count integer CHECK (software_count BETWEEN 0 AND 3000);
GRANT UPDATE (software_count) ON app.device_inventory TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 35 WHERE version = 34;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
