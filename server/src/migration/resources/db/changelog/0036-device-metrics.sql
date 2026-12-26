--liquibase formatted sql

--changeset classguard:0036-device-metrics splitStatements:false
--comment: Map section 10 (D-200 to D-203): technical metrics of a device, sent by the agent every 5 minutes: processor use (average and highest of the period), memory used and total, system disk used and total, network bytes sent and received in the period, system uptime, agent uptime, whether applying the website rules fails. No process, site, file or account. The server time of receipt is the time of a sample. Samples are kept 7 days; each sample also adds to the hour it falls in (sums, counts, highest), and hours are kept 90 days. The server removes a device's older rows when the device reports.
CREATE TABLE app.device_metric (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    received_at timestamptz NOT NULL,
    period_seconds integer NOT NULL CHECK (period_seconds BETWEEN 30 AND 3600),
    cpu_avg double precision CHECK (cpu_avg BETWEEN 0 AND 100),
    cpu_max double precision CHECK (cpu_max BETWEEN 0 AND 100),
    memory_used_bytes bigint CHECK (memory_used_bytes >= 0),
    memory_total_bytes bigint CHECK (memory_total_bytes > 0),
    disk_used_bytes bigint CHECK (disk_used_bytes >= 0),
    disk_total_bytes bigint CHECK (disk_total_bytes > 0),
    net_sent_bytes bigint CHECK (net_sent_bytes >= 0),
    net_received_bytes bigint CHECK (net_received_bytes >= 0),
    uptime_seconds bigint CHECK (uptime_seconds >= 0),
    agent_uptime_seconds bigint CHECK (agent_uptime_seconds >= 0),
    rules_failing boolean,
    PRIMARY KEY (organization_id, device_id, received_at),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    CHECK (cpu_max IS NULL OR cpu_avg IS NULL OR cpu_max >= cpu_avg),
    CHECK (memory_used_bytes IS NULL OR memory_total_bytes IS NULL OR memory_used_bytes <= memory_total_bytes),
    CHECK (disk_used_bytes IS NULL OR disk_total_bytes IS NULL OR disk_used_bytes <= disk_total_bytes)
);

CREATE TABLE app.device_metric_hour (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    hour_start timestamptz NOT NULL CHECK (hour_start = date_trunc('hour', hour_start)),
    samples integer NOT NULL CHECK (samples >= 1),
    cpu_sum double precision NOT NULL DEFAULT 0 CHECK (cpu_sum >= 0),
    cpu_count integer NOT NULL DEFAULT 0 CHECK (cpu_count >= 0),
    cpu_max double precision CHECK (cpu_max BETWEEN 0 AND 100),
    memory_used_sum numeric NOT NULL DEFAULT 0 CHECK (memory_used_sum >= 0),
    memory_count integer NOT NULL DEFAULT 0 CHECK (memory_count >= 0),
    memory_used_max bigint CHECK (memory_used_max >= 0),
    memory_total_bytes bigint CHECK (memory_total_bytes > 0),
    disk_used_max bigint CHECK (disk_used_max >= 0),
    disk_total_bytes bigint CHECK (disk_total_bytes > 0),
    net_sent_bytes bigint NOT NULL DEFAULT 0 CHECK (net_sent_bytes >= 0),
    net_received_bytes bigint NOT NULL DEFAULT 0 CHECK (net_received_bytes >= 0),
    PRIMARY KEY (organization_id, device_id, hour_start),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['device_metric', 'device_metric_hour'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)',
            t || '_own', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
        EXECUTE format('GRANT SELECT, INSERT, DELETE ON app.%I TO classguard_app', t);
    END LOOP;
END $$;
-- A sample is never changed; an hour only grows.
GRANT UPDATE (samples, cpu_sum, cpu_count, cpu_max, memory_used_sum, memory_count, memory_used_max, memory_total_bytes,
    disk_used_max, disk_total_bytes, net_sent_bytes, net_received_bytes) ON app.device_metric_hour TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 36 WHERE version = 35;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
