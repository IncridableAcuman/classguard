--liquibase formatted sql

--changeset classguard:0003-audit-records splitStatements:false
--comment: M1 part 7 (D-72, D-92, DATABASE_ARCHITECTURE §3.1, §5.1): audit records of organizations and of the platform, divided by calendar month (UTC) of the server time of storing; no default part. Owned by the partition owner (the migration account switches to it, NV-6 1a). The application may only read and add. Function 1 creates the parts; function 2 (removing a part) waits for K-19.
SET LOCAL ROLE classguard_partition_owner;

CREATE TABLE audit.organization_record (
    organization_id uuid NOT NULL,
    position bigint NOT NULL CHECK (position > 0),
    id uuid NOT NULL,
    stored_at timestamptz NOT NULL,
    request_id text CHECK (length(request_id) <= 64),
    actor_kind text NOT NULL CHECK (actor_kind IN ('operator', 'user', 'device', 'system')),
    actor_id uuid,
    actor_name text CHECK (length(actor_name) <= 200),
    network_address text CHECK (length(network_address) <= 45),
    action text NOT NULL CHECK (action ~ '^[a-z]+(\.[a-z_]+)+$' AND length(action) <= 64),
    result text NOT NULL CHECK (result IN ('success', 'refused', 'failed')),
    target_kind text CHECK (length(target_kind) <= 40),
    target_id uuid,
    target_name text CHECK (length(target_name) <= 200),
    details jsonb NOT NULL CHECK (jsonb_typeof(details) = 'object'),
    previous_value text NOT NULL CHECK (previous_value ~ '^[0-9a-f]{64}$'),
    chain_value text NOT NULL CHECK (chain_value ~ '^[0-9a-f]{64}$'),
    PRIMARY KEY (organization_id, position, stored_at),
    UNIQUE (id, stored_at)
) PARTITION BY RANGE (stored_at);
CREATE INDEX organization_record_time ON audit.organization_record (organization_id, stored_at);
ALTER TABLE audit.organization_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit.organization_record FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_record_own ON audit.organization_record
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

CREATE TABLE audit.platform_record (
    position bigint NOT NULL CHECK (position > 0),
    id uuid NOT NULL,
    stored_at timestamptz NOT NULL,
    request_id text CHECK (length(request_id) <= 64),
    actor_kind text NOT NULL CHECK (actor_kind IN ('operator', 'user', 'device', 'system')),
    actor_id uuid,
    actor_name text CHECK (length(actor_name) <= 200),
    network_address text CHECK (length(network_address) <= 45),
    action text NOT NULL CHECK (action ~ '^[a-z]+(\.[a-z_]+)+$' AND length(action) <= 64),
    result text NOT NULL CHECK (result IN ('success', 'refused', 'failed')),
    target_kind text CHECK (length(target_kind) <= 40),
    target_id uuid,
    target_name text CHECK (length(target_name) <= 200),
    details jsonb NOT NULL CHECK (jsonb_typeof(details) = 'object'),
    previous_value text NOT NULL CHECK (previous_value ~ '^[0-9a-f]{64}$'),
    chain_value text NOT NULL CHECK (chain_value ~ '^[0-9a-f]{64}$'),
    PRIMARY KEY (position, stored_at),
    UNIQUE (id, stored_at)
) PARTITION BY RANGE (stored_at);
CREATE INDEX platform_record_time ON audit.platform_record (stored_at);
ALTER TABLE audit.platform_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit.platform_record FORCE ROW LEVEL SECURITY;
CREATE POLICY platform_record_platform ON audit.platform_record
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');

REVOKE ALL ON audit.organization_record, audit.platform_record FROM PUBLIC;
GRANT SELECT, INSERT ON audit.organization_record, audit.platform_record TO classguard_app;

-- Function 1 (§3.1): creates the missing parts of both tables from the present month (UTC) up to months_ahead
-- months later (at most 3). Names and bounds come from the date only, never from the input. Method: new table,
-- CHECK equal to the bounds, row rules on and forced (nobody but the owner has a right on a part), then ATTACH
-- PARTITION (SHARE UPDATE EXCLUSIVE on the parent, so audit writes go on). Returns the number of parts created.
CREATE FUNCTION audit.create_parts(months_ahead integer) RETURNS integer
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path = pg_catalog, audit, pg_temp
    SET lock_timeout = '2s'
AS $$
DECLARE
    first_month date := date_trunc('month', now() AT TIME ZONE 'UTC')::date;
    month_start date;
    month_end date;
    parent text;
    part text;
    created integer := 0;
BEGIN
    IF months_ahead IS NULL OR months_ahead < 0 OR months_ahead > 3 THEN
        RAISE EXCEPTION 'months_ahead must be between 0 and 3' USING ERRCODE = '22023';
    END IF;
    FOR i IN 0 .. months_ahead LOOP
        month_start := (first_month + make_interval(months => i))::date;
        month_end := (month_start + interval '1 month')::date;
        FOREACH parent IN ARRAY ARRAY['organization_record', 'platform_record'] LOOP
            part := parent || '_' || to_char(month_start, 'YYYY_MM');
            CONTINUE WHEN to_regclass('audit.' || part) IS NOT NULL;
            EXECUTE format('CREATE TABLE audit.%I (LIKE audit.%I INCLUDING DEFAULTS INCLUDING CONSTRAINTS)',
                           part, parent);
            EXECUTE format('ALTER TABLE audit.%I ADD CONSTRAINT %I CHECK (stored_at >= %L AND stored_at < %L)',
                           part, part || '_bounds', month_start::text || ' 00:00:00+00',
                           month_end::text || ' 00:00:00+00');
            EXECUTE format('ALTER TABLE audit.%I ENABLE ROW LEVEL SECURITY', part);
            EXECUTE format('ALTER TABLE audit.%I FORCE ROW LEVEL SECURITY', part);
            EXECUTE format('REVOKE ALL ON audit.%I FROM PUBLIC', part);
            EXECUTE format('ALTER TABLE audit.%I ATTACH PARTITION audit.%I FOR VALUES FROM (%L) TO (%L)',
                           parent, part, month_start::text || ' 00:00:00+00', month_end::text || ' 00:00:00+00');
            created := created + 1;
        END LOOP;
    END LOOP;
    RETURN created;
END
$$;
REVOKE ALL ON FUNCTION audit.create_parts(integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION audit.create_parts(integer) TO classguard_partition_maintenance;

-- The present month and the next two always exist (§5.1); the daily run of partition maintenance keeps it so.
SELECT audit.create_parts(2);
RESET ROLE;

--changeset classguard:0003-audit-chains splitStatements:false
--comment: M1 part 7 (FR-AUD-002): state of each chain (last position and value), locked for every new record. Owner: migration. Application: organization chain read, add, change; platform chain read, change. The platform chain starts with its one row.
CREATE TABLE app.organization_chain (
    organization_id uuid PRIMARY KEY,
    last_position bigint NOT NULL CHECK (last_position >= 0),
    last_value text NOT NULL CHECK (last_value ~ '^[0-9a-f]{64}$')
);
ALTER TABLE app.organization_chain ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.organization_chain FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_chain_own ON app.organization_chain
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.organization_chain FROM PUBLIC;
GRANT SELECT, INSERT, UPDATE ON app.organization_chain TO classguard_app;

CREATE TABLE app.platform_chain (
    singleton boolean NOT NULL DEFAULT true PRIMARY KEY CHECK (singleton),
    last_position bigint NOT NULL CHECK (last_position >= 0),
    last_value text NOT NULL CHECK (last_value ~ '^[0-9a-f]{64}$')
);
ALTER TABLE app.platform_chain ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.platform_chain FORCE ROW LEVEL SECURITY;
CREATE POLICY platform_chain_platform ON app.platform_chain
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.platform_chain FROM PUBLIC;
GRANT SELECT, UPDATE ON app.platform_chain TO classguard_app;

-- The forced row rules also bind the owner (part 4, O-4): the one row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.platform_chain (last_position, last_value) VALUES (0, repeat('0', 64));

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 3 WHERE version = 2;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
