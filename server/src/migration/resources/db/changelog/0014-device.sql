--liquibase formatted sql

--changeset classguard:0014-device splitStatements:false
--comment: M3 console side (FR-DEV-003 to FR-DEV-007, FR-MON-002, FR-ADM-001/002; SRS §7.1 Device, DeviceCredential, DeviceEvent, DeviceGroup; DATABASE_ARCHITECTURE §2 rule 3: foreign keys carry the organization, so a device cannot be put into a foreign group). The application account gets NO right to insert devices or credentials: devices come only from enrollment (FR-DEV-002), which waits for D-110; those rights are added with enrollment. States and transitions of FR-DEV-005/1 are checked by the program under a row lock; the table refuses unknown values and incomplete dates.
CREATE TABLE app.device (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 255 AND name !~ '[[:cntrl:]]'),
    os text NOT NULL CHECK (os IN ('linux', 'windows', 'macos')),
    os_version text CHECK (length(os_version) <= 100),
    agent_version text CHECK (length(agent_version) <= 40),
    state text NOT NULL CHECK (state IN ('pending', 'active', 'revoked', 'retired')),
    ownership text NOT NULL CHECK (ownership IN ('corporate', 'byod', 'shared', 'kiosk')),
    created_at timestamptz NOT NULL,
    activated_at timestamptz CHECK (activated_at >= created_at),
    revoked_at timestamptz CHECK (revoked_at >= created_at),
    retirement_requested_at timestamptz CHECK (retirement_requested_at >= created_at),
    retired_at timestamptz CHECK (retired_at >= created_at),
    removal_confirmed boolean,
    last_seen_at timestamptz,
    suspected_copy boolean NOT NULL,
    earlier_device_id uuid,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, earlier_device_id) REFERENCES app.device (organization_id, id),
    CHECK (state <> 'active' OR activated_at IS NOT NULL),
    CHECK (state <> 'revoked' OR revoked_at IS NOT NULL),
    CHECK ((state = 'retired') = (retired_at IS NOT NULL)),
    CHECK ((state = 'retired') = (removal_confirmed IS NOT NULL)),
    CHECK (earlier_device_id IS NULL OR earlier_device_id <> id)
);
CREATE INDEX device_name ON app.device (organization_id, lower(name), id);
CREATE INDEX device_last_seen ON app.device (organization_id, last_seen_at DESC NULLS LAST, id);
CREATE INDEX device_state ON app.device (organization_id, state);
ALTER TABLE app.device ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device FORCE ROW LEVEL SECURITY;
CREATE POLICY device_own ON app.device
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device FROM PUBLIC;
GRANT SELECT ON app.device TO classguard_app;
GRANT UPDATE (state, ownership, revoked_at, retirement_requested_at, retired_at, removal_confirmed, revision)
    ON app.device TO classguard_app;

CREATE TABLE app.device_credential (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    device_id uuid NOT NULL,
    fingerprint text NOT NULL UNIQUE CHECK (fingerprint ~ '^[0-9a-f]{64}$'),
    key_protection text CHECK (length(key_protection) <= 40),
    started_at timestamptz NOT NULL,
    first_used_at timestamptz CHECK (first_used_at >= started_at),
    ended_at timestamptz CHECK (ended_at >= started_at),
    end_reason text CHECK (end_reason ~ '^[a-z_]{1,40}$'),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE INDEX device_credential_device ON app.device_credential (organization_id, device_id);
ALTER TABLE app.device_credential ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_credential FORCE ROW LEVEL SECURITY;
CREATE POLICY device_credential_own ON app.device_credential
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_credential FROM PUBLIC;
GRANT SELECT ON app.device_credential TO classguard_app;
GRANT UPDATE (ended_at, end_reason) ON app.device_credential TO classguard_app;

CREATE TABLE app.device_event (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    device_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL,
    type text NOT NULL CHECK (type ~ '^[a-z]+(_[a-z]+)*$' AND length(type) <= 40),
    summary text NOT NULL CHECK (length(summary) BETWEEN 1 AND 500),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);
CREATE INDEX device_event_time ON app.device_event (organization_id, device_id, occurred_at DESC, id);
ALTER TABLE app.device_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_event FORCE ROW LEVEL SECURITY;
CREATE POLICY device_event_own ON app.device_event
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_event FROM PUBLIC;
GRANT SELECT, INSERT ON app.device_event TO classguard_app;

CREATE TABLE app.device_group (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    created_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id)
);
CREATE UNIQUE INDEX device_group_name ON app.device_group (organization_id, lower(name));
ALTER TABLE app.device_group ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_group FORCE ROW LEVEL SECURITY;
CREATE POLICY device_group_own ON app.device_group
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_group FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.device_group TO classguard_app;
GRANT UPDATE (name, revision) ON app.device_group TO classguard_app;

CREATE TABLE app.device_group_member (
    organization_id uuid NOT NULL,
    group_id uuid NOT NULL,
    device_id uuid NOT NULL,
    added_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, group_id, device_id),
    FOREIGN KEY (organization_id, group_id) REFERENCES app.device_group (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);
CREATE INDEX device_group_member_device ON app.device_group_member (organization_id, device_id);
ALTER TABLE app.device_group_member ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_group_member FORCE ROW LEVEL SECURITY;
CREATE POLICY device_group_member_own ON app.device_group_member
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_group_member FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.device_group_member TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 14 WHERE version = 13;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
