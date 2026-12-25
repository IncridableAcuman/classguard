--liquibase formatted sql

--changeset classguard:0004-organization splitStatements:false
--comment: M1 part 7 (FR-ORG-001, DATABASE_ARCHITECTURE §3, §4): organizations and invitations. Forced row rules: only the organization of the context. The sign-in name is in the canonical form of SRS §6.1, unique on the platform, and can only be added (no UPDATE right on it). Invitations keep only the SHA-256 hash of their link; one open first-owner invitation per organization.
CREATE TABLE app.organization (
    id uuid PRIMARY KEY,
    sign_in_name text NOT NULL UNIQUE CHECK (sign_in_name ~ '^[a-z0-9][a-z0-9-]{1,38}[a-z0-9]$'),
    display_name text NOT NULL CHECK (length(display_name) BETWEEN 1 AND 200),
    state text NOT NULL CHECK (state IN ('active', 'suspended')),
    created_at timestamptz NOT NULL,
    recovery_contact text CHECK (length(recovery_contact) BETWEEN 1 AND 500),
    revision bigint NOT NULL CHECK (revision > 0)
);
ALTER TABLE app.organization ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.organization FORCE ROW LEVEL SECURITY;
CREATE POLICY organization_own ON app.organization
    USING (current_setting('classguard.context', true) = 'organization'
           AND id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.organization FROM PUBLIC;
GRANT SELECT, INSERT ON app.organization TO classguard_app;
GRANT UPDATE (display_name, state, recovery_contact, revision) ON app.organization TO classguard_app;

CREATE TABLE app.invitation (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    email text NOT NULL CHECK (length(email) BETWEEN 3 AND 254 AND email !~ '[A-Z[:space:][:cntrl:]]'
                               AND email ~ '^[^@]+@[^@]+$'),
    role text NOT NULL CHECK (role IN ('owner', 'it_administrator', 'read_only')),
    first_owner boolean NOT NULL,
    token_hash text NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at),
    state text NOT NULL CHECK (state IN ('open', 'accepted', 'cancelled', 'expired')),
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id),
    CHECK (NOT first_owner OR role = 'owner')
);
CREATE UNIQUE INDEX invitation_one_open_first_owner ON app.invitation (organization_id)
    WHERE first_owner AND state = 'open';
ALTER TABLE app.invitation ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.invitation FORCE ROW LEVEL SECURITY;
CREATE POLICY invitation_own ON app.invitation
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.invitation FROM PUBLIC;
GRANT SELECT, INSERT ON app.invitation TO classguard_app;
GRANT UPDATE (state, revision) ON app.invitation TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 4 WHERE version = 3;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
