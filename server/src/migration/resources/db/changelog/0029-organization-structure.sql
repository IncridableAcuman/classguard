--liquibase formatted sql

--changeset classguard:0029-organization-structure splitStatements:false
--comment: Map section 3 (D-189, D-190): buildings of a branch and floors of a building, both optional for a room; departments with their rooms and users. A room names at most one building of its own branch and at most one floor of that building (composite keys keep the chain consistent). A building with floors or rooms, or a floor with rooms, cannot be deleted (the keys refuse it). A room and a user are in at most one department; deleting a department, room or user removes its department rows. Rules stay per branch and room (D-191).
CREATE TABLE app.building (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    branch_id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    created_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id),
    UNIQUE (organization_id, id, branch_id),
    FOREIGN KEY (organization_id, branch_id) REFERENCES app.branch (organization_id, id)
);
CREATE UNIQUE INDEX building_name ON app.building (organization_id, branch_id, lower(name));

CREATE TABLE app.floor (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    building_id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    level integer NOT NULL CHECK (level BETWEEN -10 AND 200),
    created_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id),
    UNIQUE (organization_id, id, building_id),
    FOREIGN KEY (organization_id, building_id) REFERENCES app.building (organization_id, id)
);
CREATE UNIQUE INDEX floor_name ON app.floor (organization_id, building_id, lower(name));

ALTER TABLE app.room ADD COLUMN building_id uuid;
ALTER TABLE app.room ADD COLUMN floor_id uuid;
ALTER TABLE app.room ADD CONSTRAINT room_floor_needs_building CHECK (floor_id IS NULL OR building_id IS NOT NULL);
ALTER TABLE app.room ADD CONSTRAINT room_building_of_branch
    FOREIGN KEY (organization_id, building_id, branch_id) REFERENCES app.building (organization_id, id, branch_id);
ALTER TABLE app.room ADD CONSTRAINT room_floor_of_building
    FOREIGN KEY (organization_id, floor_id, building_id) REFERENCES app.floor (organization_id, id, building_id);
CREATE INDEX room_building ON app.room (organization_id, building_id) WHERE building_id IS NOT NULL;
CREATE INDEX room_floor ON app.room (organization_id, floor_id) WHERE floor_id IS NOT NULL;

CREATE TABLE app.department (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    description text NOT NULL DEFAULT '' CHECK (length(description) <= 500 AND description !~ '[\x01-\x08\x0b-\x1f\x7f]'),
    created_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id)
);
CREATE UNIQUE INDEX department_name ON app.department (organization_id, lower(name));

CREATE TABLE app.department_room (
    organization_id uuid NOT NULL,
    room_id uuid NOT NULL,
    department_id uuid NOT NULL,
    PRIMARY KEY (organization_id, room_id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, department_id) REFERENCES app.department (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX department_room_department ON app.department_room (organization_id, department_id);

CREATE TABLE app.department_member (
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    department_id uuid NOT NULL,
    PRIMARY KEY (organization_id, user_id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, department_id) REFERENCES app.department (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX department_member_department ON app.department_member (organization_id, department_id);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['building', 'floor', 'department', 'department_room', 'department_member'] LOOP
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
GRANT SELECT, INSERT, DELETE ON app.building TO classguard_app;
GRANT UPDATE (name, revision) ON app.building TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.floor TO classguard_app;
GRANT UPDATE (name, level, revision) ON app.floor TO classguard_app;
GRANT UPDATE (building_id, floor_id) ON app.room TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.department TO classguard_app;
GRANT UPDATE (name, description, revision) ON app.department TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.department_room TO classguard_app;
GRANT UPDATE (department_id) ON app.department_room TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.department_member TO classguard_app;
GRANT UPDATE (department_id) ON app.department_member TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 29 WHERE version = 28;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
