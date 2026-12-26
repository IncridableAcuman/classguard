--liquibase formatted sql

--changeset classguard:0031-device-inventory splitStatements:false
--comment: FR-INV-001 (device map 5.12 to 5.14): the latest hardware and system inventory the agent reports through PUT /agent/v1/inventory (SRS §7.3: device name, manufacturer, model, serial number, processor, memory, disk size and free space, system name, version, build, architecture). Current state only (SRS §7.1 DeviceInventory), one row per device. collected_at is the device's own time (bounded by the server, may be false), received_at the database time of the last full report, confirmed_at of the last report or confirmation "unchanged". A value the agent could not read is NULL and may carry a reason in unknown (an object of field name to text). Changes go to the device history, not the audit log (SRS §7.4).
CREATE TABLE app.device_inventory (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    collected_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    confirmed_at timestamptz NOT NULL CHECK (confirmed_at >= received_at),
    host_name text CHECK (length(host_name) BETWEEN 1 AND 255 AND host_name !~ '[[:cntrl:]]'),
    manufacturer text CHECK (length(manufacturer) BETWEEN 1 AND 200 AND manufacturer !~ '[[:cntrl:]]'),
    model text CHECK (length(model) BETWEEN 1 AND 200 AND model !~ '[[:cntrl:]]'),
    serial_number text CHECK (length(serial_number) BETWEEN 1 AND 200 AND serial_number !~ '[[:cntrl:]]'),
    processor text CHECK (length(processor) BETWEEN 1 AND 200 AND processor !~ '[[:cntrl:]]'),
    processor_cores integer CHECK (processor_cores BETWEEN 1 AND 4096),
    memory_bytes bigint CHECK (memory_bytes > 0),
    disk_bytes bigint CHECK (disk_bytes > 0),
    disk_free_bytes bigint CHECK (disk_free_bytes >= 0 AND disk_free_bytes <= disk_bytes),
    system_name text CHECK (length(system_name) BETWEEN 1 AND 200 AND system_name !~ '[[:cntrl:]]'),
    system_version text CHECK (length(system_version) BETWEEN 1 AND 100 AND system_version !~ '[[:cntrl:]]'),
    system_build text CHECK (length(system_build) BETWEEN 1 AND 100 AND system_build !~ '[[:cntrl:]]'),
    architecture text CHECK (length(architecture) BETWEEN 1 AND 40 AND architecture !~ '[[:cntrl:]]'),
    unknown jsonb NOT NULL CHECK (jsonb_typeof(unknown) = 'object' AND length(unknown::text) <= 8000),
    PRIMARY KEY (organization_id, device_id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);

ALTER TABLE app.device_inventory ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_inventory FORCE ROW LEVEL SECURITY;
CREATE POLICY device_inventory_own ON app.device_inventory
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_inventory FROM PUBLIC;
GRANT SELECT, INSERT ON app.device_inventory TO classguard_app;
GRANT UPDATE (collected_at, received_at, confirmed_at, host_name, manufacturer, model, serial_number, processor,
    processor_cores, memory_bytes, disk_bytes, disk_free_bytes, system_name, system_version, system_build,
    architecture, unknown) ON app.device_inventory TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 31 WHERE version = 30;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
