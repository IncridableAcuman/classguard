--liquibase formatted sql

--changeset classguard:0081-room-sensors splitStatements:false
--comment: AI Smart Classroom, room-device API (D-277, privacy line D-276): cameras, counters and sensors of a room send only results with their own key (cgr_..., only the SHA-256 stored, shown once): people now, entries and exits, temperature, humidity, CO2, light, and a safety event as a kind and a time. No column can hold a picture, video, face or name. lookup.room_sensor finds an active key by its hash before the organization is known.
CREATE TABLE app.room_sensor (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    room_id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    kind text NOT NULL CHECK (kind IN ('people_counter', 'environment', 'camera', 'gateway')),
    prefix text NOT NULL CHECK (prefix ~ '^cgr_[A-Za-z0-9_-]{6}$'),
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    last_seen_at timestamptz CHECK (last_seen_at >= created_at),
    revoked_at timestamptz CHECK (revoked_at >= created_at),
    revoked_by_name text CHECK (length(revoked_by_name) BETWEEN 1 AND 200),
    CHECK ((revoked_at IS NULL) = (revoked_by_name IS NULL)),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX room_sensor_room ON app.room_sensor (organization_id, room_id);

-- The latest values of a room and its capacity (set by an administrator, for the occupancy share).
CREATE TABLE app.room_condition (
    organization_id uuid NOT NULL,
    room_id uuid NOT NULL,
    capacity integer CHECK (capacity BETWEEN 1 AND 2000),
    people integer CHECK (people BETWEEN 0 AND 2000),
    people_at timestamptz,
    temperature numeric(4, 1) CHECK (temperature BETWEEN -40 AND 80),
    temperature_at timestamptz,
    humidity numeric(4, 1) CHECK (humidity BETWEEN 0 AND 100),
    humidity_at timestamptz,
    co2 integer CHECK (co2 BETWEEN 0 AND 10000),
    co2_at timestamptz,
    light integer CHECK (light BETWEEN 0 AND 200000),
    light_at timestamptz,
    PRIMARY KEY (organization_id, room_id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE
);

-- Entries and exits per room and day of the organization's time zone; kept 400 days.
CREATE TABLE app.room_count_day (
    organization_id uuid NOT NULL,
    room_id uuid NOT NULL,
    day date NOT NULL,
    entries integer NOT NULL CHECK (entries >= 0),
    exits integer NOT NULL CHECK (exits >= 0),
    PRIMARY KEY (organization_id, room_id, day),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE
);

-- Safety events as a camera reports them: a kind and a time, nothing else; kept 90 days.
CREATE TABLE app.room_event (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    room_id uuid NOT NULL,
    sensor_id uuid NOT NULL,
    kind text NOT NULL CHECK (kind IN ('fall', 'unusual')),
    occurred_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, sensor_id) REFERENCES app.room_sensor (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX room_event_time ON app.room_event (organization_id, room_id, occurred_at DESC);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['room_sensor', 'room_condition', 'room_count_day', 'room_event'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)',
            t || '_own', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
    END LOOP;
END $$;
GRANT SELECT, INSERT ON app.room_sensor TO classguard_app;
GRANT UPDATE (last_seen_at, revoked_at, revoked_by_name) ON app.room_sensor TO classguard_app;
GRANT SELECT, INSERT ON app.room_condition TO classguard_app;
GRANT UPDATE (capacity, people, people_at, temperature, temperature_at, humidity, humidity_at, co2, co2_at, light,
    light_at) ON app.room_condition TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.room_count_day TO classguard_app;
GRANT UPDATE (entries, exits) ON app.room_count_day TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.room_event TO classguard_app;

-- Each reading: the organization and sensor of an active key, found by the hash of the value.
GRANT SELECT (organization_id, id, token_hash, revoked_at) ON app.room_sensor TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.room_sensor(token_hash text)
    RETURNS TABLE (organization_id uuid, sensor_id uuid)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT t.organization_id, t.id
      FROM app.room_sensor t
     WHERE t.token_hash = room_sensor.token_hash AND t.revoked_at IS NULL
$$;

REVOKE ALL ON FUNCTION lookup.room_sensor(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.room_sensor(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 81 WHERE version = 80;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
