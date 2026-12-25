--liquibase formatted sql

--changeset classguard:0010-sign-in-serial splitStatements:false
--comment: M1 part 8 (FR-AUD-004/7, FR-IAM-003, AT-006): one row whose lock serializes the short first transaction (T1, D-132) of every password step, so that parallel attempts cannot pass a reached limit. The password calculation runs outside it; at most as many T1 wait as the password gate allows in parallel.
CREATE TABLE app.sign_in_serial (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton)
);
INSERT INTO app.sign_in_serial (singleton) VALUES (true);
ALTER TABLE app.sign_in_serial ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.sign_in_serial FORCE ROW LEVEL SECURITY;
CREATE POLICY sign_in_serial_platform ON app.sign_in_serial
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.sign_in_serial FROM PUBLIC;
-- SELECT ... FOR UPDATE needs an UPDATE right; the only column cannot change (CHECK).
GRANT SELECT ON app.sign_in_serial TO classguard_app;
GRANT UPDATE (singleton) ON app.sign_in_serial TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 10 WHERE version = 9;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
