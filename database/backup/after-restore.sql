-- ClassGuard: closing step after a restore (D-217, D-31; BACKUP_RESTORE_SECURITY_REVIEW §3).
--
-- Run once, as the database administrator, on the restored database before the server starts again:
--   psql -v ON_ERROR_STOP=1 -1 -f database/backup/after-restore.sql "<administrator connection>"
-- The restore brings back the newest archived state. Everything after the last archived change is lost, and so is
-- an ending of access done in that time. So every session, open invitation, enrollment token, room enrollment code,
-- password reset, setup link and known browser ends here: people sign in again and new codes are made. Devices keep
-- their keys. A revocation or key change archived before the failure is in the restored state. One made after it
-- is not, and must be done again (the runbook lists them from the audit log).
-- The administrator is not bound by the row rules, so every organization and the platform are covered.

\set ON_ERROR_STOP on

UPDATE app.user_session SET ended_at = greatest(now(), started_at), end_reason = 'restore'
 WHERE ended_at IS NULL;
UPDATE app.user_known_browser SET ended_at = greatest(now(), started_at), end_reason = 'restore'
 WHERE ended_at IS NULL;
UPDATE app.operator_session SET ended_at = greatest(now(), started_at), end_reason = 'restore'
 WHERE ended_at IS NULL;
UPDATE app.operator_known_browser SET ended_at = greatest(now(), started_at), end_reason = 'restore'
 WHERE ended_at IS NULL;
UPDATE app.invitation SET state = 'cancelled', revision = revision + 1 WHERE state = 'open';
UPDATE app.enrollment_token SET state = 'cancelled', cancelled_at = greatest(now(), created_at),
       cancelled_by_name = 'Restore' WHERE state = 'open';
UPDATE app.room_enrollment_code SET state = 'cancelled', cancelled_at = greatest(now(), created_at),
       cancelled_by_name = 'Restore' WHERE state = 'open';
UPDATE app.password_reset SET state = 'replaced', ended_at = greatest(now(), started_at) WHERE state = 'open';
UPDATE app.operator_setup_link SET state = 'expired' WHERE state = 'open';
