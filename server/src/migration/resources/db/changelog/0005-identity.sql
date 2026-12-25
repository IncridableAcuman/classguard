--liquibase formatted sql

--changeset classguard:0005-identity splitStatements:false
--comment: M1 part 7 (SRS §7.1, DATABASE_ARCHITECTURE §2–§4): accounts, sessions and known browsers of users (organization tables, forced row rules, references contain the organization) and of operators (own platform tables), operator setup links, failed sign-ins and jobs (platform). Tokens, links, sessions and browser values only as SHA-256 hashes; passwords only as Argon2id. Rights as in the table of §3. Not built here: the operator command account (D-64, its rights are a proposal), the size limit of failed sign-ins (D-68 OPEN), the marks of summary windows (D-74, D-60 extensions not final).

-- Users of an organization. "user" is a reserved word, hence user_account.
CREATE TABLE app.user_account (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    email text NOT NULL CHECK (length(email) BETWEEN 3 AND 254 AND email !~ '[A-Z[:space:][:cntrl:]]' AND email ~ '^[^@]+@[^@]+$'),
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 200),
    role text NOT NULL CHECK (role IN ('owner', 'it_administrator', 'read_only')),
    state text NOT NULL CHECK (state IN ('active', 'disabled')),
    password_hash text NOT NULL CHECK (password_hash ~ '^\$argon2id\$'),
    created_at timestamptz NOT NULL,
    disabled_at timestamptz,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id),
    UNIQUE (organization_id, email),
    CHECK ((state = 'disabled') = (disabled_at IS NOT NULL))
);
ALTER TABLE app.user_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_account FORCE ROW LEVEL SECURITY;
CREATE POLICY user_account_own ON app.user_account
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.user_account FROM PUBLIC;
GRANT SELECT, INSERT ON app.user_account TO classguard_app;
GRANT UPDATE (name, role, state, password_hash, disabled_at, revision) ON app.user_account TO classguard_app;

CREATE TABLE app.user_session (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    started_at timestamptz NOT NULL,
    last_activity_at timestamptz NOT NULL CHECK (last_activity_at >= started_at),
    last_verified_at timestamptz CHECK (last_verified_at >= started_at),
    ended_at timestamptz CHECK (ended_at >= started_at),
    end_reason text CHECK (end_reason ~ '^[a-z_]{1,40}$'),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id),
    CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE INDEX user_session_user ON app.user_session (organization_id, user_id);
ALTER TABLE app.user_session ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_session FORCE ROW LEVEL SECURITY;
CREATE POLICY user_session_own ON app.user_session
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.user_session FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.user_session TO classguard_app;
GRANT UPDATE (last_activity_at, last_verified_at, ended_at, end_reason) ON app.user_session TO classguard_app;

CREATE TABLE app.user_known_browser (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    value_hash text NOT NULL UNIQUE CHECK (value_hash ~ '^[0-9a-f]{64}$'),
    started_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > started_at AND expires_at <= started_at + interval '90 days'),
    ended_at timestamptz CHECK (ended_at >= started_at),
    end_reason text CHECK (end_reason ~ '^[a-z_]{1,40}$'),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id),
    CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE INDEX user_known_browser_user ON app.user_known_browser (organization_id, user_id);
ALTER TABLE app.user_known_browser ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_known_browser FORCE ROW LEVEL SECURITY;
CREATE POLICY user_known_browser_own ON app.user_known_browser
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.user_known_browser FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.user_known_browser TO classguard_app;
GRANT UPDATE (ended_at, end_reason) ON app.user_known_browser TO classguard_app;

-- Operators: own tables, only in the platform context (§2). The application cannot add an operator account or a
-- setup link; only the operator command can (D-64; its account comes with the command).
CREATE TABLE app.operator_account (
    id uuid PRIMARY KEY,
    email text NOT NULL UNIQUE CHECK (length(email) BETWEEN 3 AND 254 AND email !~ '[A-Z[:space:][:cntrl:]]' AND email ~ '^[^@]+@[^@]+$'),
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 200),
    state text NOT NULL CHECK (state IN ('not_completed', 'active', 'disabled')),
    password_hash text CHECK (password_hash ~ '^\$argon2id\$'),
    created_at timestamptz NOT NULL,
    completed_at timestamptz CHECK (completed_at >= created_at),
    revision bigint NOT NULL CHECK (revision > 0),
    CHECK (state = 'not_completed' OR (password_hash IS NOT NULL AND completed_at IS NOT NULL))
);
ALTER TABLE app.operator_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.operator_account FORCE ROW LEVEL SECURITY;
CREATE POLICY operator_account_platform ON app.operator_account
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.operator_account FROM PUBLIC;
GRANT SELECT ON app.operator_account TO classguard_app;
GRANT UPDATE (name, state, password_hash, completed_at, revision) ON app.operator_account TO classguard_app;

CREATE TABLE app.operator_setup_link (
    id uuid PRIMARY KEY,
    operator_id uuid NOT NULL REFERENCES app.operator_account (id),
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at AND expires_at <= created_at + interval '1 hour'),
    state text NOT NULL CHECK (state IN ('open', 'used', 'replaced', 'expired'))
);
CREATE UNIQUE INDEX operator_setup_link_one_open ON app.operator_setup_link (operator_id) WHERE state = 'open';
ALTER TABLE app.operator_setup_link ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.operator_setup_link FORCE ROW LEVEL SECURITY;
CREATE POLICY operator_setup_link_platform ON app.operator_setup_link
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.operator_setup_link FROM PUBLIC;
GRANT SELECT ON app.operator_setup_link TO classguard_app;
GRANT UPDATE (state) ON app.operator_setup_link TO classguard_app;

CREATE TABLE app.operator_session (
    id uuid PRIMARY KEY,
    operator_id uuid NOT NULL REFERENCES app.operator_account (id),
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    started_at timestamptz NOT NULL,
    last_activity_at timestamptz NOT NULL CHECK (last_activity_at >= started_at),
    last_verified_at timestamptz CHECK (last_verified_at >= started_at),
    ended_at timestamptz CHECK (ended_at >= started_at),
    end_reason text CHECK (end_reason ~ '^[a-z_]{1,40}$'),
    CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE INDEX operator_session_operator ON app.operator_session (operator_id);
ALTER TABLE app.operator_session ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.operator_session FORCE ROW LEVEL SECURITY;
CREATE POLICY operator_session_platform ON app.operator_session
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.operator_session FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.operator_session TO classguard_app;
GRANT UPDATE (last_activity_at, last_verified_at, ended_at, end_reason) ON app.operator_session TO classguard_app;

CREATE TABLE app.operator_known_browser (
    id uuid PRIMARY KEY,
    operator_id uuid NOT NULL REFERENCES app.operator_account (id),
    value_hash text NOT NULL UNIQUE CHECK (value_hash ~ '^[0-9a-f]{64}$'),
    started_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > started_at AND expires_at <= started_at + interval '90 days'),
    ended_at timestamptz CHECK (ended_at >= started_at),
    end_reason text CHECK (end_reason ~ '^[a-z_]{1,40}$'),
    CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE INDEX operator_known_browser_operator ON app.operator_known_browser (operator_id);
ALTER TABLE app.operator_known_browser ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.operator_known_browser FORCE ROW LEVEL SECURITY;
CREATE POLICY operator_known_browser_platform ON app.operator_known_browser
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.operator_known_browser FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.operator_known_browser TO classguard_app;
GRANT UPDATE (ended_at, end_reason) ON app.operator_known_browser TO classguard_app;

-- Failed sign-ins (FR-IAM-003, D-61): refers to no account. key_hash is made with a key outside the database from the
-- canonical sign-in name and address (§4); network is the address, or its /64 network for IPv6. Read and add only;
-- the retention program deletes after 24 hours (D-41, D-53). Size limit: D-68 OPEN.
CREATE TABLE app.sign_in_failure (
    id uuid PRIMARY KEY,
    key_hash text NOT NULL CHECK (key_hash ~ '^[0-9a-f]{64}$'),
    network text NOT NULL CHECK (length(network) BETWEEN 2 AND 49),
    occurred_at timestamptz NOT NULL,
    kind text NOT NULL CHECK (kind IN ('password', 'second_factor', 'wait_start')),
    wait_limit text CHECK (wait_limit IN ('account_address', 'address', 'account', 'known_browser')),
    known_browser_hash text CHECK (known_browser_hash ~ '^[0-9a-f]{64}$'),
    CHECK ((kind = 'wait_start') = (wait_limit IS NOT NULL))
);
CREATE INDEX sign_in_failure_key ON app.sign_in_failure (key_hash, occurred_at);
CREATE INDEX sign_in_failure_network ON app.sign_in_failure (network, occurred_at);
CREATE INDEX sign_in_failure_browser ON app.sign_in_failure (known_browser_hash, occurred_at)
    WHERE known_browser_hash IS NOT NULL;
ALTER TABLE app.sign_in_failure ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.sign_in_failure FORCE ROW LEVEL SECURITY;
CREATE POLICY sign_in_failure_platform ON app.sign_in_failure
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.sign_in_failure FROM PUBLIC;
GRANT SELECT, INSERT ON app.sign_in_failure TO classguard_app;

-- Jobs (ADR-013, BACKEND_ARCHITECTURE §5): next start, last result, and a lock, so a second process cannot run the
-- same job. A row is added by the change file of the job that needs it; the application only reads and changes.
CREATE TABLE app.job (
    name text PRIMARY KEY CHECK (name ~ '^[a-z][a-z0-9_]{1,39}$'),
    next_start_at timestamptz NOT NULL,
    locked_until timestamptz,
    locked_by text CHECK (length(locked_by) <= 100),
    last_started_at timestamptz,
    last_finished_at timestamptz,
    last_result text CHECK (last_result IN ('success', 'failed')),
    CHECK ((locked_until IS NULL) = (locked_by IS NULL))
);
ALTER TABLE app.job ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.job FORCE ROW LEVEL SECURITY;
CREATE POLICY job_platform ON app.job
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.job FROM PUBLIC;
GRANT SELECT ON app.job TO classguard_app;
GRANT UPDATE (next_start_at, locked_until, locked_by, last_started_at, last_finished_at, last_result)
    ON app.job TO classguard_app;

-- Narrower than change file 0003 (found by the AT-107 list): the chain state may change only its position and value,
-- never its organization or the singleton mark.
REVOKE UPDATE ON app.organization_chain, app.platform_chain FROM classguard_app;
GRANT UPDATE (last_position, last_value) ON app.organization_chain, app.platform_chain TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 5 WHERE version = 4;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
