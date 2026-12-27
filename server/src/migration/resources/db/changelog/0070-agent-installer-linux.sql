--liquibase formatted sql

--changeset classguard:0070-agent-installer-linux splitStatements:false
--comment: Map 6.4 (D-264): besides the Windows MSI, the Platform Operator uploads the Linux Debian package (build-deb.sh, amd64) and organization users download it next to their room code. agent_installer gets the column system (windows or linux, existing rows windows); one ready installer per system instead of one in all.
ALTER TABLE app.agent_installer ADD COLUMN system text NOT NULL DEFAULT 'windows' CHECK (system IN ('windows', 'linux'));
DROP INDEX app.agent_installer_one_ready;
CREATE UNIQUE INDEX agent_installer_one_ready ON app.agent_installer (system) WHERE state = 'ready';

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 70 WHERE version = 69;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
