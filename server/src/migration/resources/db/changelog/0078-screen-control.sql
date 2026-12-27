--liquibase formatted sql

--changeset classguard:0078-screen-control splitStatements:false
--comment: Map 11.9 (D-272): remote control with consent. A screen session may also ask to control the mouse and keyboard; the person at the computer sees that in the question and in the banner. The input itself is never stored: the session records only that control was asked and how many inputs were sent.
ALTER TABLE app.screen_session
    ADD COLUMN control boolean NOT NULL DEFAULT false,
    ADD COLUMN inputs integer NOT NULL DEFAULT 0 CHECK (inputs >= 0),
    ADD CONSTRAINT screen_session_inputs_control CHECK (control OR inputs = 0);
GRANT UPDATE (inputs) ON app.screen_session TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 78 WHERE version = 77;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
