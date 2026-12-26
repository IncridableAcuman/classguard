--liquibase formatted sql

--changeset classguard:0046-alert-email-escalation splitStatements:false
--comment: Map 12.7 and 12.10 (D-218, D-219). E-mail: an organization's SMTP server (email_setting: TLS only, the password encrypted by the server with AES-256-GCM, never readable back) and the e-mails of alerts (email_message: queued, sent or failed, at most five attempts, kept 30 days). A user turns e-mail on for their own account (user_alert_preference.email). Escalation: an open alert nobody acknowledged for escalate_after_minutes (0 = off, else 5 to 1440, 30 by default) is marked escalated once; the owners are told.
ALTER TABLE app.alert_setting ADD COLUMN escalate_after_minutes integer NOT NULL DEFAULT 30
    CHECK (escalate_after_minutes = 0 OR escalate_after_minutes BETWEEN 5 AND 1440);
ALTER TABLE app.device_alert ADD COLUMN escalated_at timestamptz CHECK (escalated_at >= opened_at);
ALTER TABLE app.user_alert_preference ADD COLUMN email boolean NOT NULL DEFAULT false;
GRANT UPDATE (escalate_after_minutes) ON app.alert_setting TO classguard_app;
GRANT UPDATE (escalated_at) ON app.device_alert TO classguard_app;
GRANT UPDATE (email) ON app.user_alert_preference TO classguard_app;

CREATE TABLE app.email_setting (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    enabled boolean NOT NULL,
    host text NOT NULL CHECK (length(host) BETWEEN 1 AND 253 AND host ~ '^[A-Za-z0-9.:-]+$'),
    port integer NOT NULL CHECK (port IN (25, 465, 587, 2525)),
    security text NOT NULL CHECK (security IN ('starttls', 'tls')),
    username text CHECK (length(username) BETWEEN 1 AND 200),
    password_sealed text CHECK (length(password_sealed) BETWEEN 1 AND 600),
    password_key_id text CHECK (password_key_id ~ '^[0-9a-f]{16}$'),
    from_address text NOT NULL CHECK (length(from_address) BETWEEN 3 AND 254
        AND from_address !~ '[[:space:][:cntrl:]<>]' AND from_address ~ '^[^@]+@[^@]+$'),
    changed_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision >= 1),
    CHECK ((password_sealed IS NULL) = (password_key_id IS NULL))
);

CREATE TABLE app.email_message (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    reason text NOT NULL CHECK (reason IN ('alert_opened', 'alert_escalated', 'test')),
    recipient text NOT NULL CHECK (length(recipient) BETWEEN 3 AND 254 AND recipient !~ '[[:space:][:cntrl:]<>]'),
    subject text NOT NULL CHECK (length(subject) BETWEEN 1 AND 200),
    body text NOT NULL CHECK (length(body) BETWEEN 1 AND 8000),
    created_at timestamptz NOT NULL,
    state text NOT NULL CHECK (state IN ('queued', 'sent', 'failed')),
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5),
    next_attempt_at timestamptz NOT NULL,
    finished_at timestamptz CHECK (finished_at >= created_at),
    failure text CHECK (failure ~ '^[a-z_]{1,40}$'),
    CHECK ((state = 'queued') = (finished_at IS NULL)),
    PRIMARY KEY (organization_id, id)
);
CREATE INDEX email_message_due ON app.email_message (organization_id, next_attempt_at) WHERE state = 'queued';
CREATE INDEX email_message_time ON app.email_message (organization_id, created_at DESC, id);

ALTER TABLE app.email_setting ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.email_setting FORCE ROW LEVEL SECURITY;
CREATE POLICY email_setting_own ON app.email_setting
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
ALTER TABLE app.email_message ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.email_message FORCE ROW LEVEL SECURITY;
CREATE POLICY email_message_own ON app.email_message
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

REVOKE ALL ON app.email_setting, app.email_message FROM PUBLIC;
GRANT SELECT, INSERT ON app.email_setting TO classguard_app;
GRANT UPDATE (enabled, host, port, security, username, password_sealed, password_key_id, from_address, changed_at,
    revision) ON app.email_setting TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.email_message TO classguard_app;
GRANT UPDATE (state, attempts, next_attempt_at, finished_at, failure) ON app.email_message TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 46 WHERE version = 45;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
