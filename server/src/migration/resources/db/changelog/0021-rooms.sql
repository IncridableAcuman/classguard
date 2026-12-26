--liquibase formatted sql

--changeset classguard:0021-rooms splitStatements:false
--comment: Classroom track C-1 (D-165, docs/product/CLASSROOM_TRACK.md): branches and their rooms. A device is in at most one room (primary key of room_device on the device). Names are unique regardless of capital letters: branches in the organization, rooms in their branch. A branch with rooms cannot be deleted (the key refuses it); deleting a room removes its device rows, so its devices are in no room. Rules per room follow in C-2.
CREATE TABLE app.branch (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    created_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id)
);
CREATE UNIQUE INDEX branch_name ON app.branch (organization_id, lower(name));

CREATE TABLE app.room (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    branch_id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    created_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, branch_id) REFERENCES app.branch (organization_id, id)
);
CREATE UNIQUE INDEX room_name ON app.room (organization_id, branch_id, lower(name));

CREATE TABLE app.room_device (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    room_id uuid NOT NULL,
    added_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);
CREATE INDEX room_device_room ON app.room_device (organization_id, room_id);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['branch', 'room', 'room_device'] LOOP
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
GRANT SELECT, INSERT, DELETE ON app.branch TO classguard_app;
GRANT UPDATE (name, revision) ON app.branch TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.room TO classguard_app;
GRANT UPDATE (name, revision) ON app.room TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.room_device TO classguard_app;
GRANT UPDATE (room_id, added_at) ON app.room_device TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 21 WHERE version = 20;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
