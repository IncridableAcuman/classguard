--liquibase formatted sql

--changeset classguard:0060-operator-setup splitStatements:false
--comment: The operator setup command (D-64 as changed by the PO on 2026-12-27, D-246): a server command, never a network route, creates a Platform Operator account with a one-time password that it shows once, and gives a new one-time password to an account that has not yet set its own. Until the operator has set an own password, password_change_required is true and the session reaches only the own account, the first password change and the sign-out (the same rule as for users, PO decision 2026-12-26). The command has its own account classguard_operator_setup (database/setup/roles.sql), which follows the row rules; restrictive row rules let it change only accounts that still have the one-time password, so even a faulty command cannot take over an operator account in use.
ALTER TABLE app.operator_account ADD COLUMN password_change_required boolean NOT NULL DEFAULT false;
GRANT UPDATE (password_change_required) ON app.operator_account TO classguard_app;

GRANT SELECT ON app.structure_version TO classguard_operator_setup;
GRANT SELECT, INSERT ON app.operator_account TO classguard_operator_setup;
GRANT UPDATE (password_hash, revision) ON app.operator_account TO classguard_operator_setup;
CREATE POLICY operator_account_setup_insert ON app.operator_account AS RESTRICTIVE FOR INSERT
    TO classguard_operator_setup
    WITH CHECK (password_change_required AND state = 'active');
CREATE POLICY operator_account_setup_update ON app.operator_account AS RESTRICTIVE FOR UPDATE
    TO classguard_operator_setup
    USING (password_change_required)
    WITH CHECK (password_change_required);

-- A new one-time password ends what the earlier one opened: sessions, known browsers and an unfinished second factor.
GRANT SELECT ON app.operator_session, app.operator_known_browser TO classguard_operator_setup;
GRANT UPDATE (ended_at, end_reason) ON app.operator_session, app.operator_known_browser TO classguard_operator_setup;
GRANT SELECT, DELETE ON app.operator_second_factor, app.operator_recovery_code TO classguard_operator_setup;
CREATE POLICY operator_session_setup ON app.operator_session AS RESTRICTIVE FOR UPDATE
    TO classguard_operator_setup
    USING (EXISTS (SELECT 1 FROM app.operator_account a WHERE a.id = operator_id AND a.password_change_required));
CREATE POLICY operator_known_browser_setup ON app.operator_known_browser AS RESTRICTIVE FOR UPDATE
    TO classguard_operator_setup
    USING (EXISTS (SELECT 1 FROM app.operator_account a WHERE a.id = operator_id AND a.password_change_required));
CREATE POLICY operator_second_factor_setup ON app.operator_second_factor AS RESTRICTIVE FOR DELETE
    TO classguard_operator_setup
    USING (EXISTS (SELECT 1 FROM app.operator_account a WHERE a.id = operator_id AND a.password_change_required));
CREATE POLICY operator_recovery_code_setup ON app.operator_recovery_code AS RESTRICTIVE FOR DELETE
    TO classguard_operator_setup
    USING (EXISTS (SELECT 1 FROM app.operator_account a WHERE a.id = operator_id AND a.password_change_required));

-- Each use is recorded in the platform log (D-64). The audit tables belong to the partition owner (§3.1, NV-6).
SET LOCAL ROLE classguard_partition_owner;
GRANT SELECT, INSERT ON audit.platform_record TO classguard_operator_setup;
RESET ROLE;
GRANT SELECT ON app.platform_chain TO classguard_operator_setup;
GRANT UPDATE (last_position, last_value) ON app.platform_chain TO classguard_operator_setup;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 60 WHERE version = 59;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
