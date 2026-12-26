--liquibase formatted sql

--changeset classguard:0038-copy-detection splitStatements:false
--comment: FR-DEV-003 (AC-05.6, D-27; device map 5.19, 5.20): the agent sends a rising counter, kept on its disk across restarts, and an identifier of its current start with every heartbeat. The server keeps the highest counter and the latest start identifier; a counter that does not rise marks the device as a suspected copy (a copied system or a restored snapshot), which then gets no new rules and no tasks until an administrator revokes it. The application account may write both values and the mark.
ALTER TABLE app.device
    ADD COLUMN heartbeat_counter bigint CHECK (heartbeat_counter > 0),
    ADD COLUMN heartbeat_start_id text CHECK (heartbeat_start_id ~ '^[A-Za-z0-9-]{1,64}$');
GRANT UPDATE (heartbeat_counter, heartbeat_start_id, suspected_copy) ON app.device TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 38 WHERE version = 37;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
