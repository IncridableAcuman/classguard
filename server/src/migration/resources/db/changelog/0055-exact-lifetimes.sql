--liquibase formatted sql

--changeset classguard:0055-exact-lifetimes splitStatements:false
--comment: The lifetime checks of API tokens (0051, at most 366 days) and room enrollment codes (0032, exactly 7 days) used calendar intervals; across a daylight saving change in the session's time zone "+ 7 days" is not 7 × 24 hours, while the server writes exact durations, so a valid row could be refused. Both are written in hours now, like the known-browser lifetimes.
ALTER TABLE app.api_token DROP CONSTRAINT api_token_check;
ALTER TABLE app.api_token ADD CONSTRAINT api_token_lifetime
    CHECK (expires_at > created_at AND expires_at <= created_at + interval '8784 hours');

ALTER TABLE app.room_enrollment_code DROP CONSTRAINT room_enrollment_code_check3;
ALTER TABLE app.room_enrollment_code ADD CONSTRAINT room_enrollment_code_lifetime
    CHECK (expires_at = created_at + interval '168 hours');

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 55 WHERE version = 54;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
