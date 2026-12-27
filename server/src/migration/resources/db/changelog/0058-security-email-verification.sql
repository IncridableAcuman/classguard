--liquibase formatted sql

--changeset classguard:0058-security-email-verification splitStatements:false
--comment: Map 1.16 and 1.17 (D-240, D-241). Security notices are also e-mailed through the organization's own e-mail: a notice of a security kind waits as pending until the job security_notice_mail queues its e-mail (or skips it while e-mail is off); notices written before this change and notices of other kinds are never e-mailed. An account's e-mail address is verified by a 6-digit code sent to it: the code is kept only as a hash, lives 15 minutes and ends after 5 wrong entries; email_verified_at records the verification.

ALTER TABLE app.user_notice ADD COLUMN email_state text NOT NULL DEFAULT 'none'
    CHECK (email_state IN ('none', 'pending', 'queued', 'skipped'));
GRANT UPDATE (email_state) ON app.user_notice TO classguard_app;
CREATE INDEX user_notice_email_pending ON app.user_notice (organization_id, created_at) WHERE email_state = 'pending';

ALTER TABLE app.user_account ADD COLUMN email_verified_at timestamptz;
GRANT UPDATE (email_verified_at) ON app.user_account TO classguard_app;

CREATE TABLE app.email_verification (
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    code_hash text NOT NULL CHECK (code_hash ~ '^[0-9a-f]{64}$'),
    sent_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > sent_at),
    failures integer NOT NULL DEFAULT 0 CHECK (failures BETWEEN 0 AND 5),
    PRIMARY KEY (organization_id, user_id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id) ON DELETE CASCADE
);
ALTER TABLE app.email_verification ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.email_verification FORCE ROW LEVEL SECURITY;
CREATE POLICY email_verification_own ON app.email_verification
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.email_verification FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.email_verification TO classguard_app;
GRANT UPDATE (failures) ON app.email_verification TO classguard_app;

ALTER TABLE app.email_message DROP CONSTRAINT email_message_reason_check;
ALTER TABLE app.email_message ADD CONSTRAINT email_message_reason_check
    CHECK (reason IN ('alert_opened', 'alert_escalated', 'test', 'report', 'security_notice', 'email_verification'));

-- The forced row rules also bind the owner: the job row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('security_notice_mail', now());

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 58 WHERE version = 57;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
