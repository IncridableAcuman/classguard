--liquibase formatted sql

--changeset classguard:0016-enrollment-token splitStatements:false
--comment: M4-0 enrollment tokens (FR-DEV-001, AC-05.1, AT-022; SRS §6.3 /api/v1/enrollment-tokens, §7.1 EnrollmentToken; D-155 conditionally approved for M4-0 only). A token is stored only as the SHA-256 hex of its value; it ends 24 hours after creation (checked by the table), on cancellation, or after one use. Use (state 'used' with the device) is defined so that it can only happen once and only before the end, but the application account has no right to write used_at or device_id: redemption and device creation are not authorized (D-110, D-155). Expired is not stored: an open token whose end has passed.
CREATE TABLE app.enrollment_token (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    label text CHECK (length(label) BETWEEN 1 AND 100 AND label = btrim(label) AND label !~ '[[:cntrl:]]'),
    state text NOT NULL CHECK (state IN ('open', 'used', 'cancelled')),
    created_at timestamptz NOT NULL,
    created_by uuid NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    expires_at timestamptz NOT NULL,
    cancelled_at timestamptz CHECK (cancelled_at >= created_at),
    cancelled_by_name text CHECK (length(cancelled_by_name) BETWEEN 1 AND 200),
    used_at timestamptz CHECK (used_at >= created_at AND used_at < expires_at),
    device_id uuid,
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, created_by) REFERENCES app.user_account (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    CHECK (expires_at = created_at + interval '24 hours'),
    CHECK ((state = 'cancelled') = (cancelled_at IS NOT NULL)),
    CHECK ((cancelled_at IS NULL) = (cancelled_by_name IS NULL)),
    CHECK ((state = 'used') = (used_at IS NOT NULL)),
    CHECK ((used_at IS NULL) = (device_id IS NULL))
);
CREATE INDEX enrollment_token_created ON app.enrollment_token (organization_id, created_at DESC, id DESC);
CREATE INDEX enrollment_token_open ON app.enrollment_token (organization_id, expires_at) WHERE state = 'open';
ALTER TABLE app.enrollment_token ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.enrollment_token FORCE ROW LEVEL SECURITY;
CREATE POLICY enrollment_token_own ON app.enrollment_token
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.enrollment_token FROM PUBLIC;
-- No DELETE (retention after 30 days is later work); no right on used_at or device_id (no redemption, D-110).
GRANT SELECT, INSERT ON app.enrollment_token TO classguard_app;
GRANT UPDATE (state, cancelled_at, cancelled_by_name) ON app.enrollment_token TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 16 WHERE version = 15;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
