--liquibase formatted sql

--changeset classguard:0077-device-health splitStatements:false
--comment: Map 10.9 (D-271, changes D-207): disk and battery health as the computer's system reports it, sent by the agent with its metrics about once an hour. Per device the latest reading only: the battery's charge, its full capacity against the design capacity and its cycles, and per physical disk (at most 16) the disk's own verdict (ok, warning, failing, unknown), temperature, wear and power-on hours. A new reading replaces the earlier one. Two new alert kinds follow from it: disk_health and battery_worn.
CREATE TABLE app.device_health (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    read_at timestamptz NOT NULL,
    battery_charge smallint CHECK (battery_charge BETWEEN 0 AND 100),
    battery_health smallint CHECK (battery_health BETWEEN 0 AND 100),
    battery_cycles integer CHECK (battery_cycles BETWEEN 1 AND 100000),
    battery_on_power boolean,
    PRIMARY KEY (organization_id, device_id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);

CREATE TABLE app.device_disk_health (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    position smallint NOT NULL CHECK (position BETWEEN 0 AND 15),
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    model text CHECK (length(model) BETWEEN 1 AND 100),
    status text NOT NULL CHECK (status IN ('ok', 'warning', 'failing', 'unknown')),
    temperature_c smallint CHECK (temperature_c BETWEEN -40 AND 150),
    wear_percent smallint CHECK (wear_percent BETWEEN 0 AND 100),
    power_on_hours integer CHECK (power_on_hours BETWEEN 0 AND 1000000),
    PRIMARY KEY (organization_id, device_id, position),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device_health (organization_id, device_id)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['device_health', 'device_disk_health'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)',
            t || '_own', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
        -- A reading is replaced by deleting the earlier one, never changed.
        EXECUTE format('GRANT SELECT, INSERT, DELETE ON app.%I TO classguard_app', t);
    END LOOP;
END $$;

ALTER TABLE app.device_alert DROP CONSTRAINT device_alert_kind_check,
    ADD CONSTRAINT device_alert_kind_check CHECK (kind IN ('offline_long', 'metrics_missing', 'agent_restarts',
        'rules_failing', 'disk_low', 'cpu_high', 'memory_high', 'suspected_copy', 'disk_health', 'battery_worn'));

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 77 WHERE version = 76;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
