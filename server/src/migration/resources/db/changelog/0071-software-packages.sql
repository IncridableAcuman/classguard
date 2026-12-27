--liquibase formatted sql

--changeset classguard:0071-software-packages splitStatements:false
--comment: Map 9.7 to 9.12 (D-258): software deployment. software_package is a program installer of the organization (a Windows Installer file or a program file with fixed silent arguments), uploaded in parts of at most 512 KiB (software_package_part, at most 256 parts, 128 MiB), with its SHA-256 once complete, and optionally the name it has in the Windows list of installed programs, for removal. Device tasks get two kinds: install (a ready package) and uninstall (a program by its name in that list). Both live 7 days instead of 15 minutes, so a computer that is off gets them later; a deployment to a room, branch or the organization is a batch of such tasks.
CREATE TABLE app.software_package (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name = btrim(name) AND name !~ '[[:cntrl:]]'),
    version text NOT NULL CHECK (length(version) BETWEEN 1 AND 50 AND version = btrim(version) AND version !~ '[[:cntrl:]]'),
    file_type text NOT NULL CHECK (file_type IN ('msi', 'exe')),
    silent text NOT NULL CHECK (silent IN ('msi', 'nsis', 'inno', 'quiet')),
    program_name text CHECK (length(program_name) BETWEEN 1 AND 200 AND program_name = btrim(program_name)
        AND program_name !~ '[[:cntrl:]]'),
    size bigint NOT NULL CHECK (size BETWEEN 1 AND 134217728),
    sha256 text CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    state text NOT NULL CHECK (state IN ('uploading', 'ready')),
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    ready_at timestamptz,
    archived_at timestamptz,
    PRIMARY KEY (organization_id, id),
    CHECK ((state = 'ready') = (sha256 IS NOT NULL AND ready_at IS NOT NULL)),
    CHECK ((file_type = 'msi') = (silent = 'msi'))
);
CREATE UNIQUE INDEX software_package_name ON app.software_package (organization_id, lower(name), lower(version))
    WHERE archived_at IS NULL;

CREATE TABLE app.software_package_part (
    organization_id uuid NOT NULL,
    package_id uuid NOT NULL,
    part integer NOT NULL CHECK (part BETWEEN 0 AND 255),
    data bytea NOT NULL CHECK (length(data) BETWEEN 1 AND 524288),
    PRIMARY KEY (organization_id, package_id, part),
    FOREIGN KEY (organization_id, package_id) REFERENCES app.software_package (organization_id, id) ON DELETE CASCADE
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['software_package', 'software_package_part'] LOOP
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
GRANT SELECT, INSERT, DELETE ON app.software_package TO classguard_app;
GRANT UPDATE (sha256, state, ready_at, archived_at) ON app.software_package TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.software_package_part TO classguard_app;
GRANT UPDATE (data) ON app.software_package_part TO classguard_app;

ALTER TABLE app.device_task DROP CONSTRAINT device_task_kind_check;
ALTER TABLE app.device_task ADD CONSTRAINT device_task_kind_check
    CHECK (kind IN ('lock', 'restart', 'shutdown', 'sign_out', 'diagnose', 'command', 'inventory', 'install',
        'uninstall'));
ALTER TABLE app.device_task
    ADD COLUMN package_id uuid,
    ADD COLUMN program_name text CHECK (length(program_name) BETWEEN 1 AND 200 AND program_name !~ '[[:cntrl:]]'),
    ADD CONSTRAINT device_task_package FOREIGN KEY (organization_id, package_id)
        REFERENCES app.software_package (organization_id, id),
    ADD CONSTRAINT device_task_install_package CHECK ((kind = 'install') = (package_id IS NOT NULL)),
    ADD CONSTRAINT device_task_uninstall_name CHECK ((kind = 'uninstall') = (program_name IS NOT NULL)),
    DROP CONSTRAINT device_task_check3,
    ADD CONSTRAINT device_task_lifetime CHECK (expires_at = created_at
        + CASE WHEN kind IN ('install', 'uninstall') THEN interval '168 hours' ELSE interval '15 minutes' END);
CREATE INDEX device_task_package_batch ON app.device_task (organization_id, package_id, batch_id)
    WHERE package_id IS NOT NULL;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 71 WHERE version = 70;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
