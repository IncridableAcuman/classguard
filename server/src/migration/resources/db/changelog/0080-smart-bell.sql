--liquibase formatted sql

--changeset classguard:0080-smart-bell splitStatements:false
--comment: AI Smart Classroom, Smart Bell (D-275): the organization's bell setting (on or off, ring at lesson start, at lesson end, a warning some minutes before the end, the sound) and the computers that ring (a teacher's computer, a corridor computer with a speaker). A bell computer gets the ring times of its room's timetable in its signed rules and plays the sound itself. No row = off.
CREATE TABLE app.bell_setting (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    enabled boolean NOT NULL,
    at_start boolean NOT NULL,
    at_end boolean NOT NULL,
    warning_minutes smallint NOT NULL CHECK (warning_minutes BETWEEN 0 AND 15),
    sound text NOT NULL CHECK (sound IN ('chime', 'bell', 'beep')),
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1)
);

CREATE TABLE app.bell_device (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    added_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['bell_setting', 'bell_device'] LOOP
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
GRANT SELECT, INSERT ON app.bell_setting TO classguard_app;
GRANT UPDATE (enabled, at_start, at_end, warning_minutes, sound, changed_at, changed_by_name, revision)
    ON app.bell_setting TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.bell_device TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 80 WHERE version = 79;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
