--liquibase formatted sql

--changeset classguard:0065-agent-release splitStatements:false
--comment: Map 6.10 and 6.11, agent self-update and version management (FR-AGENT-008, FR-AGENT-009, D-178, ADR-016, ADR-019). Platform tables, kept by the Platform Operator (release.manage). agent_update_key holds the two public keys (primary, reserve) that the operator enters once; the server only checks signatures with them, the private keys stay on the offline signing computer. agent_release is one signed release: the exact signed description bytes, the signature, the facts read from them, and the staged rollout (5, 25, 100 percent; a stop with its reason; one repeat of a stopped stage). agent_release_part holds the program file in parts of at most 1 MiB, so neither upload nor download keeps the whole file in memory. agent_release_device has one row per device that fetched the release: its stage, its answer and when; it carries no device name or organization, so the operator sees counts only (FR-AGENT-009/4).
CREATE TABLE app.agent_update_key (
    key_id text PRIMARY KEY CHECK (key_id IN ('primary', 'reserve')),
    public_key bytea NOT NULL CHECK (length(public_key) = 32),
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200)
);

CREATE TABLE app.agent_release (
    id uuid PRIMARY KEY,
    version text NOT NULL CHECK (version ~ '^(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})$'),
    os text NOT NULL CHECK (os ~ '^[a-z0-9]{1,16}$'),
    arch text NOT NULL CHECK (arch ~ '^[a-z0-9]{1,16}$'),
    key_id text NOT NULL CHECK (key_id IN ('primary', 'reserve')),
    description bytea NOT NULL CHECK (length(description) BETWEEN 2 AND 4096),
    signature bytea NOT NULL CHECK (length(signature) = 64),
    size bigint NOT NULL CHECK (size BETWEEN 1 AND 67108864),
    sha256 text NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    downgrade_allowed boolean NOT NULL,
    notes text CHECK (length(notes) BETWEEN 1 AND 500),
    state text NOT NULL CHECK (state IN ('uploading', 'registered', 'rolling', 'stopped')),
    stage integer NOT NULL CHECK (stage IN (0, 5, 25, 100)),
    stage_started_at timestamptz,
    repeated boolean NOT NULL,
    stop_reason text CHECK (length(stop_reason) BETWEEN 1 AND 500),
    stopped_at timestamptz,
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1),
    UNIQUE (os, arch, version),
    CHECK ((stage = 0) = (stage_started_at IS NULL)),
    CHECK ((state = 'stopped') = (stopped_at IS NOT NULL)),
    CHECK (state <> 'stopped' OR stop_reason IS NOT NULL),
    CHECK (state NOT IN ('uploading', 'registered') OR stage = 0),
    CHECK (state NOT IN ('rolling', 'stopped') OR stage > 0)
);
CREATE INDEX agent_release_rolling ON app.agent_release (os, arch) WHERE state = 'rolling';

CREATE TABLE app.agent_release_part (
    release_id uuid NOT NULL REFERENCES app.agent_release (id) ON DELETE CASCADE,
    part integer NOT NULL CHECK (part BETWEEN 0 AND 63),
    data bytea NOT NULL CHECK (length(data) BETWEEN 1 AND 1048576),
    PRIMARY KEY (release_id, part)
);

CREATE TABLE app.agent_release_device (
    release_id uuid NOT NULL REFERENCES app.agent_release (id) ON DELETE CASCADE,
    device_id uuid NOT NULL,
    stage integer NOT NULL CHECK (stage IN (5, 25, 100)),
    repeated boolean NOT NULL,
    fetched_at timestamptz NOT NULL,
    result text CHECK (result IN ('installing', 'confirmed', 'rolled_back', 'refused')),
    reason text CHECK (reason ~ '^[a-z]+(_[a-z]+)*$' AND length(reason) <= 40),
    answered_at timestamptz,
    PRIMARY KEY (release_id, device_id),
    CHECK ((result IS NULL) = (answered_at IS NULL))
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['agent_update_key', 'agent_release', 'agent_release_part', 'agent_release_device'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''platform'')'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''platform'')', t || '_platform', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
    END LOOP;
END $$;
GRANT SELECT, INSERT, UPDATE (public_key, changed_at, changed_by_name) ON app.agent_update_key TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.agent_release TO classguard_app;
GRANT UPDATE (notes, state, stage, stage_started_at, repeated, stop_reason, stopped_at, changed_at, changed_by_name,
    revision) ON app.agent_release TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.agent_release_part TO classguard_app;
GRANT UPDATE (data) ON app.agent_release_part TO classguard_app;
GRANT SELECT, INSERT ON app.agent_release_device TO classguard_app;
GRANT UPDATE (result, reason, answered_at) ON app.agent_release_device TO classguard_app;

-- Map 6.11: the agent versions in use across organizations, as counts only (no device, no organization), for the
-- operator's overview; revoked and retired devices are left out.
GRANT SELECT (state, agent_version) ON app.device TO classguard_lookup_owner;
SET LOCAL ROLE classguard_lookup_owner;
CREATE FUNCTION lookup.agent_versions()
    RETURNS TABLE (version text, devices bigint)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT coalesce(d.agent_version, 'not reported'), count(*)
      FROM app.device d
     WHERE d.state IN ('pending', 'active')
     GROUP BY 1
$$;
REVOKE ALL ON FUNCTION lookup.agent_versions() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.agent_versions() TO classguard_app;
RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 65 WHERE version = 64;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
