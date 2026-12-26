--liquibase formatted sql

--changeset classguard:0027-identity-completion splitStatements:false
--comment: Identity module completion (D-181 to D-184). (1) Sessions keep the network address and a short browser description, so a user can see and end own sessions. (2) Second factor (D-181, ADR-011): one TOTP factor per account, the secret encrypted by the application (AES-256-GCM, key identifier beside it), the last accepted time step against replay; 10 recovery codes per account as Argon2id hashes, used once. (3) The pending second step of a sign-in (platform context, found by the hash of a random value, at most 5 minutes). (4) Security notices per user (D-182). (5) Networks of successful sign-ins for the unusual sign-in rule (D-183). (6) The time of the last factor reset of a user (FR-IAM-009/4, N-1).
ALTER TABLE app.user_session
    ADD COLUMN network_address text CHECK (length(network_address) BETWEEN 2 AND 45),
    ADD COLUMN browser text CHECK (length(browser) BETWEEN 1 AND 80);
ALTER TABLE app.operator_session
    ADD COLUMN network_address text CHECK (length(network_address) BETWEEN 2 AND 45),
    ADD COLUMN browser text CHECK (length(browser) BETWEEN 1 AND 80);

ALTER TABLE app.user_account ADD COLUMN factor_reset_at timestamptz;
GRANT UPDATE (factor_reset_at) ON app.user_account TO classguard_app;

CREATE TABLE app.user_second_factor (
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    secret_ciphertext text NOT NULL CHECK (length(secret_ciphertext) BETWEEN 16 AND 400 AND secret_ciphertext ~ '^[A-Za-z0-9_-]+$'),
    key_id text NOT NULL CHECK (key_id ~ '^[0-9a-f]{16}$'),
    created_at timestamptz NOT NULL,
    confirmed_at timestamptz CHECK (confirmed_at >= created_at),
    last_used_step bigint CHECK (last_used_step > 0),
    PRIMARY KEY (organization_id, user_id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id)
);
ALTER TABLE app.user_second_factor ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_second_factor FORCE ROW LEVEL SECURITY;
CREATE POLICY user_second_factor_own ON app.user_second_factor
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.user_second_factor FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.user_second_factor TO classguard_app;
GRANT UPDATE (secret_ciphertext, key_id, created_at, confirmed_at, last_used_step) ON app.user_second_factor TO classguard_app;

CREATE TABLE app.operator_second_factor (
    operator_id uuid PRIMARY KEY REFERENCES app.operator_account (id),
    secret_ciphertext text NOT NULL CHECK (length(secret_ciphertext) BETWEEN 16 AND 400 AND secret_ciphertext ~ '^[A-Za-z0-9_-]+$'),
    key_id text NOT NULL CHECK (key_id ~ '^[0-9a-f]{16}$'),
    created_at timestamptz NOT NULL,
    confirmed_at timestamptz CHECK (confirmed_at >= created_at),
    last_used_step bigint CHECK (last_used_step > 0)
);
ALTER TABLE app.operator_second_factor ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.operator_second_factor FORCE ROW LEVEL SECURITY;
CREATE POLICY operator_second_factor_platform ON app.operator_second_factor
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.operator_second_factor FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.operator_second_factor TO classguard_app;
GRANT UPDATE (secret_ciphertext, key_id, created_at, confirmed_at, last_used_step) ON app.operator_second_factor TO classguard_app;

CREATE TABLE app.user_recovery_code (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    code_hash text NOT NULL CHECK (code_hash ~ '^\$argon2id\$'),
    created_at timestamptz NOT NULL,
    used_at timestamptz CHECK (used_at >= created_at),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id)
);
CREATE INDEX user_recovery_code_user ON app.user_recovery_code (organization_id, user_id);
ALTER TABLE app.user_recovery_code ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_recovery_code FORCE ROW LEVEL SECURITY;
CREATE POLICY user_recovery_code_own ON app.user_recovery_code
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.user_recovery_code FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.user_recovery_code TO classguard_app;
GRANT UPDATE (used_at) ON app.user_recovery_code TO classguard_app;

CREATE TABLE app.operator_recovery_code (
    id uuid PRIMARY KEY,
    operator_id uuid NOT NULL REFERENCES app.operator_account (id),
    code_hash text NOT NULL CHECK (code_hash ~ '^\$argon2id\$'),
    created_at timestamptz NOT NULL,
    used_at timestamptz CHECK (used_at >= created_at)
);
CREATE INDEX operator_recovery_code_operator ON app.operator_recovery_code (operator_id);
ALTER TABLE app.operator_recovery_code ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.operator_recovery_code FORCE ROW LEVEL SECURITY;
CREATE POLICY operator_recovery_code_platform ON app.operator_recovery_code
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.operator_recovery_code FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.operator_recovery_code TO classguard_app;
GRANT UPDATE (used_at) ON app.operator_recovery_code TO classguard_app;

-- The second step of a sign-in (D-181 Q3). organization_id is NULL for a Platform Operator. The value of the step is
-- only in the browser's cookie; the server keeps its hash. The canonical names are needed for the known browser that
-- a complete sign-in creates (FR-IAM-003/3).
CREATE TABLE app.sign_in_challenge (
    id uuid PRIMARY KEY,
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    organization_id uuid REFERENCES app.organization (id),
    account_id uuid NOT NULL,
    step text NOT NULL CHECK (step IN ('register', 'verify')),
    canonical_sign_in_name text CHECK (length(canonical_sign_in_name) BETWEEN 1 AND 100),
    canonical_email text NOT NULL CHECK (length(canonical_email) BETWEEN 3 AND 254),
    failure_key_hash text NOT NULL CHECK (failure_key_hash ~ '^[0-9a-f]{64}$'),
    network_address text CHECK (length(network_address) BETWEEN 2 AND 45),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at AND expires_at <= created_at + interval '5 minutes'),
    failures integer NOT NULL DEFAULT 0 CHECK (failures BETWEEN 0 AND 5),
    ended_at timestamptz CHECK (ended_at >= created_at),
    CHECK ((organization_id IS NULL) = (canonical_sign_in_name IS NULL))
);
CREATE INDEX sign_in_challenge_expiry ON app.sign_in_challenge (expires_at);
ALTER TABLE app.sign_in_challenge ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.sign_in_challenge FORCE ROW LEVEL SECURITY;
CREATE POLICY sign_in_challenge_platform ON app.sign_in_challenge
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.sign_in_challenge FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.sign_in_challenge TO classguard_app;
GRANT UPDATE (failures, ended_at) ON app.sign_in_challenge TO classguard_app;

-- Security notices inside the console (D-182). kind and details never hold a secret, a code or a token.
CREATE TABLE app.user_notice (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    kind text NOT NULL CHECK (kind ~ '^[a-z]+(_[a-z]+)*$' AND length(kind) <= 40),
    details jsonb NOT NULL CHECK (jsonb_typeof(details) = 'object' AND length(details::text) <= 1000),
    created_at timestamptz NOT NULL,
    read_at timestamptz CHECK (read_at >= created_at),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id)
);
CREATE INDEX user_notice_user ON app.user_notice (organization_id, user_id, created_at);
ALTER TABLE app.user_notice ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_notice FORCE ROW LEVEL SECURITY;
CREATE POLICY user_notice_own ON app.user_notice
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.user_notice FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.user_notice TO classguard_app;
GRANT UPDATE (read_at) ON app.user_notice TO classguard_app;

-- Networks (IPv4 /24, IPv6 /64) of successful sign-ins of a user (D-183).
CREATE TABLE app.user_sign_in_network (
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    network text NOT NULL CHECK (length(network) BETWEEN 2 AND 49),
    last_seen_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, user_id, network),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id)
);
ALTER TABLE app.user_sign_in_network ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_sign_in_network FORCE ROW LEVEL SECURITY;
CREATE POLICY user_sign_in_network_own ON app.user_sign_in_network
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.user_sign_in_network FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.user_sign_in_network TO classguard_app;
GRANT UPDATE (last_seen_at) ON app.user_sign_in_network TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 27 WHERE version = 26;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
