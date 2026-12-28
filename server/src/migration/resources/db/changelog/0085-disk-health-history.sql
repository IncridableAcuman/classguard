--liquibase formatted sql

--changeset classguard:0085-disk-health-history splitStatements:false
--comment: History of disk health (map 23.2): the last reading of each disk per day (organization's day of the server, UTC), kept 365 days, so the predictions see how wear and temperature move and the device page draws them. Only what device_disk_health already holds.
CREATE TABLE app.device_disk_day (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    day date NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    status text NOT NULL CHECK (status IN ('ok', 'warning', 'failing', 'unknown')),
    temperature_c smallint CHECK (temperature_c BETWEEN -40 AND 150),
    wear_percent smallint CHECK (wear_percent BETWEEN 0 AND 100),
    power_on_hours integer CHECK (power_on_hours BETWEEN 0 AND 1000000),
    PRIMARY KEY (organization_id, device_id, name, day),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX device_disk_day_day ON app.device_disk_day (organization_id, day);

ALTER TABLE app.device_disk_day ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_disk_day FORCE ROW LEVEL SECURITY;
CREATE POLICY device_disk_day_own ON app.device_disk_day
    USING (current_setting('classguard.context', true) = 'organization'
        AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
        AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_disk_day FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.device_disk_day TO classguard_app;
GRANT UPDATE (status, temperature_c, wear_percent, power_on_hours) ON app.device_disk_day TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 85 WHERE version = 84;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
