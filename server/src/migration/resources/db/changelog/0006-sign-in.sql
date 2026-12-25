--liquibase formatted sql

--changeset classguard:0006-sign-in splitStatements:false
--comment: M1 part 8 (FR-IAM-001, FR-AUD-004/2, /3, D-74, D-132 = K-22 variant 3, DATABASE_ARCHITECTURE §3.4): early lookups owned by the function owner; attempt rows of the table for counting (pending until the closing transaction); marks and counts of the 15-minute windows per log, with the affected existing accounts.
-- K-22 variant 3: an attempt row is written before the password check and counts as a failure until T2 closes it.
ALTER TABLE app.sign_in_failure ADD COLUMN request_id text CHECK (length(request_id) <= 64);
ALTER TABLE app.sign_in_failure ADD COLUMN state text NOT NULL DEFAULT 'failure'
    CHECK (state IN ('pending', 'failure', 'success'));
GRANT UPDATE (state) ON app.sign_in_failure TO classguard_app;

-- D-74: one row per log and UTC window of 15 minutes (:00, :15, :30, :45). The row is the mark of FR-AUD-004/3;
-- "summarized" changes once, so a second summary for the same window is refused.
CREATE TABLE app.organization_audit_window (
    organization_id uuid NOT NULL,
    window_start timestamptz NOT NULL,
    over_limit integer NOT NULL DEFAULT 0 CHECK (over_limit >= 0),
    blocked integer NOT NULL DEFAULT 0 CHECK (blocked >= 0),
    combined_start integer NOT NULL DEFAULT 0 CHECK (combined_start >= 0),
    no_wait integer NOT NULL DEFAULT 0 CHECK (no_wait >= 0),
    overflow boolean NOT NULL DEFAULT false,
    first_at timestamptz NOT NULL,
    last_at timestamptz NOT NULL CHECK (last_at >= first_at),
    summarized boolean NOT NULL DEFAULT false,
    CHECK (window_start = to_timestamp(floor(extract(epoch FROM window_start) / 900) * 900)),
    CHECK (first_at >= window_start AND last_at < window_start + interval '15 minutes'),
    PRIMARY KEY (organization_id, window_start)
);
ALTER TABLE app.organization_audit_window ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.organization_audit_window FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_audit_window_own ON app.organization_audit_window
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.organization_audit_window FROM PUBLIC;
GRANT SELECT, INSERT ON app.organization_audit_window TO classguard_app;
GRANT UPDATE (over_limit, blocked, combined_start, no_wait, overflow, last_at, summarized)
    ON app.organization_audit_window TO classguard_app;

CREATE TABLE app.organization_audit_window_account (
    organization_id uuid NOT NULL,
    window_start timestamptz NOT NULL,
    account_id uuid NOT NULL,
    PRIMARY KEY (organization_id, window_start, account_id),
    FOREIGN KEY (organization_id, window_start) REFERENCES app.organization_audit_window (organization_id, window_start)
);
ALTER TABLE app.organization_audit_window_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.organization_audit_window_account FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_audit_window_account_own ON app.organization_audit_window_account
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.organization_audit_window_account FROM PUBLIC;
GRANT SELECT, INSERT ON app.organization_audit_window_account TO classguard_app;

CREATE TABLE app.platform_audit_window (
    window_start timestamptz PRIMARY KEY,
    over_limit integer NOT NULL DEFAULT 0 CHECK (over_limit >= 0),
    blocked integer NOT NULL DEFAULT 0 CHECK (blocked >= 0),
    combined_start integer NOT NULL DEFAULT 0 CHECK (combined_start >= 0),
    no_wait integer NOT NULL DEFAULT 0 CHECK (no_wait >= 0),
    overflow boolean NOT NULL DEFAULT false,
    first_at timestamptz NOT NULL,
    last_at timestamptz NOT NULL CHECK (last_at >= first_at),
    summarized boolean NOT NULL DEFAULT false,
    CHECK (window_start = to_timestamp(floor(extract(epoch FROM window_start) / 900) * 900)),
    CHECK (first_at >= window_start AND last_at < window_start + interval '15 minutes')
);
ALTER TABLE app.platform_audit_window ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.platform_audit_window FORCE ROW LEVEL SECURITY;
CREATE POLICY platform_audit_window_platform ON app.platform_audit_window
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.platform_audit_window FROM PUBLIC;
GRANT SELECT, INSERT ON app.platform_audit_window TO classguard_app;
GRANT UPDATE (over_limit, blocked, combined_start, no_wait, overflow, last_at, summarized)
    ON app.platform_audit_window TO classguard_app;

-- Early lookups (§3.4): the function owner may bypass row rules; only these columns.
GRANT SELECT (id, sign_in_name, state) ON app.organization TO classguard_lookup_owner;
GRANT SELECT (organization_id, id, email, state, password_hash) ON app.user_account TO classguard_lookup_owner;
GRANT SELECT (organization_id, id, user_id, token_hash, started_at, last_activity_at, last_verified_at, ended_at)
    ON app.user_session TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

-- Sign-in: identity and state of the organization; identity, state and password hash of the account. No row for an
-- unknown organization; account columns are empty for an unknown address.
CREATE FUNCTION lookup.sign_in_account(sign_in_name text, email text)
    RETURNS TABLE (organization_id uuid, organization_state text, account_id uuid, account_state text,
                   password_hash text)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT o.id, o.state, u.id, u.state, u.password_hash
      FROM app.organization o
      LEFT JOIN app.user_account u ON u.organization_id = o.id AND u.email = sign_in_account.email
     WHERE o.sign_in_name = sign_in_account.sign_in_name
$$;

-- Each console request: organization, account and times of an open session, found by the hash of its value.
CREATE FUNCTION lookup.user_session(token_hash text)
    RETURNS TABLE (organization_id uuid, session_id uuid, user_id uuid, started_at timestamptz,
                   last_activity_at timestamptz, last_verified_at timestamptz)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT s.organization_id, s.id, s.user_id, s.started_at, s.last_activity_at, s.last_verified_at
      FROM app.user_session s
     WHERE s.token_hash = user_session.token_hash AND s.ended_at IS NULL
$$;

REVOKE ALL ON FUNCTION lookup.sign_in_account(text, text), lookup.user_session(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.sign_in_account(text, text), lookup.user_session(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 6 WHERE version = 5;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
