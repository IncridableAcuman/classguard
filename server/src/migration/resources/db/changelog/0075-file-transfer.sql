--liquibase formatted sql

--changeset classguard:0075-file-transfer splitStatements:false
--comment: Map section 11, item 8 (D-269): files from the server to computers. A software package may now be a plain file (file_type file): its name is the file name the agent writes into the fixed ClassGuard folder of the computer, without version, silent switches or program name. A device task of kind file names such a package; like install and uninstall it lives 7 days.
ALTER TABLE app.software_package
    ALTER COLUMN version DROP NOT NULL,
    ALTER COLUMN silent DROP NOT NULL,
    DROP CONSTRAINT software_package_file_type_check,
    ADD CONSTRAINT software_package_file_type_check CHECK (file_type IN ('msi', 'exe', 'file')),
    ADD CONSTRAINT software_package_file_fields CHECK ((file_type = 'file') = (version IS NULL)
        AND (file_type = 'file') = (silent IS NULL) AND (file_type <> 'file' OR program_name IS NULL)),
    ADD CONSTRAINT software_package_file_name CHECK (file_type <> 'file' OR (name !~ '[\\/:*?"<>|]'
        AND name !~ '[. ]$' AND name !~ '^\.'));
CREATE UNIQUE INDEX software_package_file ON app.software_package (organization_id, lower(name))
    WHERE archived_at IS NULL AND file_type = 'file';

ALTER TABLE app.device_task DROP CONSTRAINT device_task_kind_check;
ALTER TABLE app.device_task ADD CONSTRAINT device_task_kind_check
    CHECK (kind IN ('lock', 'restart', 'shutdown', 'sign_out', 'diagnose', 'command', 'inventory', 'install',
        'uninstall', 'file'));
ALTER TABLE app.device_task
    DROP CONSTRAINT device_task_install_package,
    ADD CONSTRAINT device_task_install_package CHECK ((kind IN ('install', 'file')) = (package_id IS NOT NULL)),
    DROP CONSTRAINT device_task_lifetime,
    ADD CONSTRAINT device_task_lifetime CHECK (expires_at = created_at
        + CASE WHEN kind IN ('install', 'uninstall', 'file') THEN interval '168 hours'
            ELSE interval '15 minutes' END);

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 75 WHERE version = 74;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
