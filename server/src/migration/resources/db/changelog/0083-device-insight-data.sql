--liquibase formatted sql

--changeset classguard:0083-device-insight-data splitStatements:false
--comment: Map 23 part 2 (D-281, the PO's answer of 2026-12-27, changing D-205 for these parts): new data for the AI insights, sent by the agent with its metrics. Each sample gets the network quality: the connection time and the share of failed attempts to the ClassGuard server and to the local gateway. Each sample lists the busiest programs of the period (at most 8, by program name only, with their share of the processor and their memory), kept 7 days. About once an hour the agent sends the updates installed in the last 30 days (their names) and how many system errors each source wrote, by source and event number, never the message text; error counts are kept 30 days, updates 90 days.
ALTER TABLE app.device_metric
    ADD COLUMN server_ms real CHECK (server_ms BETWEEN 0 AND 60000),
    ADD COLUMN server_loss smallint CHECK (server_loss BETWEEN 0 AND 100),
    ADD COLUMN gateway_ms real CHECK (gateway_ms BETWEEN 0 AND 60000),
    ADD COLUMN gateway_loss smallint CHECK (gateway_loss BETWEEN 0 AND 100);

CREATE TABLE app.device_program_sample (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    received_at timestamptz NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    cpu real NOT NULL CHECK (cpu BETWEEN 0 AND 100),
    memory_bytes bigint NOT NULL CHECK (memory_bytes >= 0),
    PRIMARY KEY (organization_id, device_id, received_at, name),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);

CREATE TABLE app.device_update (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    installed_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id, name),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);

CREATE TABLE app.device_error_count (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    received_at timestamptz NOT NULL,
    span_start timestamptz NOT NULL,
    source text NOT NULL CHECK (length(source) BETWEEN 1 AND 100),
    event_id integer NOT NULL CHECK (event_id >= 0),
    count integer NOT NULL CHECK (count > 0),
    PRIMARY KEY (organization_id, device_id, received_at, source, event_id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    CHECK (span_start <= received_at)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['device_program_sample', 'device_update', 'device_error_count'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)',
            t || '_own', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
        -- Rows are added and, past their keeping time, deleted; never changed.
        EXECUTE format('GRANT SELECT, INSERT, DELETE ON app.%I TO classguard_app', t);
    END LOOP;
END $$;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 83 WHERE version = 82;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
