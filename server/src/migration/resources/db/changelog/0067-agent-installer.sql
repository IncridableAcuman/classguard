--liquibase formatted sql

--changeset classguard:0067-agent-installer splitStatements:false
--comment: Map 6.4 (D-177): the Windows installer (MSI) of this server, which the Platform Operator builds with build-msi.sh and uploads once; organization users who may enroll computers (device.enroll) download it with the room code. Platform tables: agent_installer is one uploaded package (uploading, then ready; only one is ready, a new one replaces it), agent_installer_part its file in parts of at most 512 KiB. Agent release parts become 512 KiB too, so a part fits the 1 MB limit of a console request as base64; a release keeps up to 128 parts (64 MiB).

ALTER TABLE app.agent_release_part DROP CONSTRAINT agent_release_part_part_check;
ALTER TABLE app.agent_release_part ADD CONSTRAINT agent_release_part_part_check CHECK (part BETWEEN 0 AND 127);

CREATE TABLE app.agent_installer (
    id uuid PRIMARY KEY,
    version text NOT NULL CHECK (version ~ '^(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,4})$'),
    size bigint NOT NULL CHECK (size BETWEEN 1 AND 67108864),
    sha256 text CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    notes text CHECK (length(notes) BETWEEN 1 AND 500),
    state text NOT NULL CHECK (state IN ('uploading', 'ready')),
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    ready_at timestamptz,
    CHECK ((state = 'ready') = (sha256 IS NOT NULL AND ready_at IS NOT NULL))
);
CREATE UNIQUE INDEX agent_installer_one_ready ON app.agent_installer ((true)) WHERE state = 'ready';

CREATE TABLE app.agent_installer_part (
    installer_id uuid NOT NULL REFERENCES app.agent_installer (id) ON DELETE CASCADE,
    part integer NOT NULL CHECK (part BETWEEN 0 AND 127),
    data bytea NOT NULL CHECK (length(data) BETWEEN 1 AND 524288),
    PRIMARY KEY (installer_id, part)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['agent_installer', 'agent_installer_part'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''platform'')'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''platform'')', t || '_platform', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
    END LOOP;
END $$;
GRANT SELECT, INSERT, DELETE ON app.agent_installer TO classguard_app;
GRANT UPDATE (sha256, state, ready_at) ON app.agent_installer TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.agent_installer_part TO classguard_app;
GRANT UPDATE (data) ON app.agent_installer_part TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 67 WHERE version = 66;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
