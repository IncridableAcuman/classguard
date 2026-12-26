--liquibase formatted sql

--changeset classguard:0048-temporary-password splitStatements:false
--comment: PO decision 2026-12-26: accounts are created by the organization's administrator (or, for an organization's first owner, by the Platform Operator) with a one-time password that the server generates and shows once; there is no sign-up and no invitation link. Until the user has set an own password, password_change_required is true and the session reaches only the own account, the password change and the sign-out. An administrator's password reset sets it again.
ALTER TABLE app.user_account ADD COLUMN password_change_required boolean NOT NULL DEFAULT false;
GRANT UPDATE (password_change_required) ON app.user_account TO classguard_app;

DO $$
DECLARE
    changed integer;
BEGIN
    UPDATE app.structure_version SET version = 48 WHERE version = 47;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
