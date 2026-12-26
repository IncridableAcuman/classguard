--liquibase formatted sql

--changeset classguard:0026-lesson-timetables splitStatements:false
--comment: Classroom track C-3 (D-168, docs/product/CLASSROOM_TRACK.md): lesson timetables. A room has a weekly timetable of lessons (ISO weekday 1 = Monday to 7, start and end as local times of the organization's time zone, the website rule set during the lesson); outside lessons the rule set assigned to the room (0022) applies. Lessons of one room do not overlap (checked by the application under the timetable row lock). The organization's time zone is one row; when it is absent the application uses Asia/Tashkent. Deleting a room removes its timetable.
CREATE TABLE app.timetable_setting (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    time_zone text NOT NULL CHECK (length(time_zone) BETWEEN 1 AND 64 AND time_zone ~ '^[A-Za-z][A-Za-z0-9_+-]*(/[A-Za-z0-9_+-]+){0,2}$'),
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1)
);

CREATE TABLE app.room_timetable (
    organization_id uuid NOT NULL,
    room_id uuid NOT NULL,
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1),
    PRIMARY KEY (organization_id, room_id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE
);

CREATE TABLE app.room_lesson (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    room_id uuid NOT NULL,
    weekday smallint NOT NULL CHECK (weekday BETWEEN 1 AND 7),
    starts_at time NOT NULL CHECK (date_trunc('minute', starts_at) = starts_at),
    ends_at time NOT NULL CHECK (date_trunc('minute', ends_at) = ends_at),
    rule_set_id uuid NOT NULL,
    PRIMARY KEY (organization_id, id),
    CHECK (starts_at < ends_at),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room_timetable (organization_id, room_id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id)
);
CREATE INDEX room_lesson_room ON app.room_lesson (organization_id, room_id, weekday, starts_at);
CREATE INDEX room_lesson_set ON app.room_lesson (organization_id, rule_set_id);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['timetable_setting', 'room_timetable', 'room_lesson'] LOOP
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
GRANT SELECT, INSERT ON app.timetable_setting TO classguard_app;
GRANT UPDATE (time_zone, changed_at, changed_by_name, revision) ON app.timetable_setting TO classguard_app;
GRANT SELECT, INSERT ON app.room_timetable TO classguard_app;
GRANT UPDATE (changed_at, changed_by_name, revision) ON app.room_timetable TO classguard_app;
-- Lessons are replaced as a whole: deleted and inserted, never changed in place.
GRANT SELECT, INSERT, DELETE ON app.room_lesson TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 26 WHERE version = 25;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
