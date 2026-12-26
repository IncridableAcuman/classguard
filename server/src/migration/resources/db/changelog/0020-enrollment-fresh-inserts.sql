--liquibase formatted sql

--changeset classguard:0020-enrollment-fresh-inserts splitStatements:false
--comment: Audit of 2026-12-26: the restrictive insert policies of 0018 did not bound the start time, so the application account could insert an already expired credential (started more than 90 days ago) or a backdated device. Both now must start within 5 minutes of the database time. Minutes, not days: independent of the session time zone (0019). Only the two policies change; no row and no right changes.

DROP POLICY device_insert_pending ON app.device;
CREATE POLICY device_insert_pending ON app.device AS RESTRICTIVE FOR INSERT TO classguard_app
    WITH CHECK (state = 'pending' AND suspected_copy = false AND activated_at IS NULL AND revoked_at IS NULL
                AND retirement_requested_at IS NULL AND retired_at IS NULL AND removal_confirmed IS NULL
                AND last_seen_at IS NULL AND earlier_device_id IS NULL AND revision = 1
                AND created_at BETWEEN now() - interval '5 minutes' AND now() + interval '5 minutes');

DROP POLICY device_credential_insert_new ON app.device_credential;
CREATE POLICY device_credential_insert_new ON app.device_credential AS RESTRICTIVE FOR INSERT TO classguard_app
    WITH CHECK (ended_at IS NULL AND end_reason IS NULL AND first_used_at IS NULL
                AND started_at BETWEEN now() - interval '5 minutes' AND now() + interval '5 minutes');

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 20 WHERE version = 19;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
