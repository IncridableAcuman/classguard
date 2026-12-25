--liquibase formatted sql

--changeset classguard:0015-policy splitStatements:false
--comment: Policies (FR-POL-001, FR-POL-002; SRS §7.1 Policy, PolicyVersion, Assignment; D-150 policy → audit). A policy has one draft (settings in columns, so the table itself refuses unknown settings and values out of range) and published versions that can never be changed: the application account may only insert and read versions. Assignments point to static groups of the same organization; deleting a group removes its assignments (FR-DEV-007 alternative flow). Delivery, results and reversal (FR-POL-003 to FR-POL-005) need the agent and are not part of this change.
CREATE TABLE app.policy (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name = btrim(name) AND name !~ '[[:cntrl:]]'),
    draft_firewall boolean CHECK (draft_firewall),
    draft_screen_lock_minutes integer CHECK (draft_screen_lock_minutes BETWEEN 1 AND 60),
    draft_changed_at timestamptz NOT NULL,
    draft_changed_by_name text NOT NULL CHECK (length(draft_changed_by_name) BETWEEN 1 AND 200),
    current_version integer CHECK (current_version >= 1),
    created_at timestamptz NOT NULL,
    archived_at timestamptz CHECK (archived_at >= created_at),
    revision bigint NOT NULL CHECK (revision >= 1),
    PRIMARY KEY (organization_id, id)
);
CREATE UNIQUE INDEX policy_name ON app.policy (organization_id, lower(name)) WHERE archived_at IS NULL;
ALTER TABLE app.policy ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.policy FORCE ROW LEVEL SECURITY;
CREATE POLICY policy_own ON app.policy
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.policy FROM PUBLIC;
GRANT SELECT, INSERT ON app.policy TO classguard_app;
GRANT UPDATE (name, draft_firewall, draft_screen_lock_minutes, draft_changed_at, draft_changed_by_name,
    current_version, archived_at, revision) ON app.policy TO classguard_app;

CREATE TABLE app.policy_version (
    organization_id uuid NOT NULL,
    policy_id uuid NOT NULL,
    version integer NOT NULL CHECK (version >= 1),
    firewall boolean CHECK (firewall),
    screen_lock_minutes integer CHECK (screen_lock_minutes BETWEEN 1 AND 60),
    published_at timestamptz NOT NULL,
    published_by uuid NOT NULL,
    published_by_name text NOT NULL CHECK (length(published_by_name) BETWEEN 1 AND 200),
    restored_from integer CHECK (restored_from >= 1 AND restored_from < version),
    PRIMARY KEY (organization_id, policy_id, version),
    FOREIGN KEY (organization_id, policy_id) REFERENCES app.policy (organization_id, id),
    CHECK (firewall IS NOT NULL OR screen_lock_minutes IS NOT NULL)
);
ALTER TABLE app.policy_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.policy_version FORCE ROW LEVEL SECURITY;
CREATE POLICY policy_version_own ON app.policy_version
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.policy_version FROM PUBLIC;
-- FR-POL-001/2: a published version cannot be changed or removed.
GRANT SELECT, INSERT ON app.policy_version TO classguard_app;

CREATE TABLE app.policy_assignment (
    organization_id uuid NOT NULL,
    policy_id uuid NOT NULL,
    group_id uuid NOT NULL,
    assigned_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, policy_id, group_id),
    FOREIGN KEY (organization_id, policy_id) REFERENCES app.policy (organization_id, id),
    FOREIGN KEY (organization_id, group_id) REFERENCES app.device_group (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX policy_assignment_group ON app.policy_assignment (organization_id, group_id);
ALTER TABLE app.policy_assignment ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.policy_assignment FORCE ROW LEVEL SECURITY;
CREATE POLICY policy_assignment_own ON app.policy_assignment
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.policy_assignment FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.policy_assignment TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 15 WHERE version = 14;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
