--liquibase formatted sql

--changeset classguard:0009-telemetry splitStatements:false
--comment: M1 part 8 (NFR-OBS-004, D-70, D-76, D-135): hourly records of requests refused with 503, apart from audit log and server log. Not audit evidence; no account, no typed text, no hash. The server keeps at most 2,160 rows per kind (provisional quota, D-135) and none older than 90 days.
CREATE TABLE app.telemetry_hour (
    kind text NOT NULL CHECK (kind IN ('overloaded', 'storage', 'table_full')),
    hour_start timestamptz NOT NULL CHECK (hour_start = date_trunc('hour', hour_start)),
    hour_end timestamptz NOT NULL,
    count bigint NOT NULL CHECK (count > 0),
    PRIMARY KEY (kind, hour_start),
    CHECK (hour_end = hour_start + interval '1 hour')
);
ALTER TABLE app.telemetry_hour ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.telemetry_hour FORCE ROW LEVEL SECURITY;
CREATE POLICY telemetry_hour_platform ON app.telemetry_hour
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.telemetry_hour FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.telemetry_hour TO classguard_app;
GRANT UPDATE (count) ON app.telemetry_hour TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 9 WHERE version = 8;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
