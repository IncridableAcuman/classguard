--liquibase formatted sql

--changeset classguard-test:0003-failing splitStatements:false
CREATE TABLE app.should_not_exist (a int);
INSERT INTO app.should_not_exist VALUES (1);
UPDATE app.structure_version SET version = 3;
DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.context_check SET note = 'x' WHERE id = -1;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'test: % rows changed, expected 1', changed;
    END IF;
END $$;
