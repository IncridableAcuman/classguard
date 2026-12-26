--liquibase formatted sql

--changeset classguard:0040-device-alerts splitStatements:false
--comment: Map section 12 (MON-03, NOT-01 in the console): alerts on devices. The job alert_check (every minute, ADR-013) opens an alert when a health rule of D-202 starts to hold for an active device (offline for more than 24 hours, no metrics while online, the agent started three times in 24 hours, applying the website rules fails, system disk low, processor or memory high) or the device is a suspected copy, and closes it when the rule no longer holds. At most one open alert per device and kind; level follows the rule. Closed alerts stay 90 days as history. alert_setting holds the kinds an organization does not want raised; user_alert_preference the kinds a user does not want counted as new. E-mail is not sent (D-182).
CREATE TABLE app.device_alert (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    device_id uuid NOT NULL,
    kind text NOT NULL CHECK (kind IN ('offline_long', 'metrics_missing', 'agent_restarts', 'rules_failing',
        'disk_low', 'cpu_high', 'memory_high', 'suspected_copy')),
    level text NOT NULL CHECK (level IN ('warning', 'critical')),
    opened_at timestamptz NOT NULL,
    seen_at timestamptz NOT NULL CHECK (seen_at >= opened_at),
    closed_at timestamptz CHECK (closed_at >= opened_at),
    acknowledged_at timestamptz CHECK (acknowledged_at >= opened_at),
    acknowledged_by_name text CHECK (length(acknowledged_by_name) BETWEEN 1 AND 200),
    CHECK ((acknowledged_at IS NULL) = (acknowledged_by_name IS NULL)),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);
CREATE UNIQUE INDEX device_alert_open ON app.device_alert (organization_id, device_id, kind) WHERE closed_at IS NULL;
CREATE INDEX device_alert_time ON app.device_alert (organization_id, opened_at DESC, id);

CREATE TABLE app.alert_setting (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    disabled_kinds text[] NOT NULL CHECK (cardinality(disabled_kinds) <= 20),
    changed_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision >= 1)
);

CREATE TABLE app.user_alert_preference (
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    muted_kinds text[] NOT NULL CHECK (cardinality(muted_kinds) <= 20),
    PRIMARY KEY (organization_id, user_id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id)
);

ALTER TABLE app.device_alert ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_alert FORCE ROW LEVEL SECURITY;
CREATE POLICY device_alert_own ON app.device_alert
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
ALTER TABLE app.alert_setting ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.alert_setting FORCE ROW LEVEL SECURITY;
CREATE POLICY alert_setting_own ON app.alert_setting
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
ALTER TABLE app.user_alert_preference ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.user_alert_preference FORCE ROW LEVEL SECURITY;
CREATE POLICY user_alert_preference_own ON app.user_alert_preference
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

REVOKE ALL ON app.device_alert, app.alert_setting, app.user_alert_preference FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.device_alert TO classguard_app;
GRANT UPDATE (level, seen_at, closed_at, acknowledged_at, acknowledged_by_name) ON app.device_alert TO classguard_app;
GRANT SELECT, INSERT ON app.alert_setting TO classguard_app;
GRANT UPDATE (disabled_kinds, changed_at, revision) ON app.alert_setting TO classguard_app;
GRANT SELECT, INSERT ON app.user_alert_preference TO classguard_app;
GRANT UPDATE (muted_kinds) ON app.user_alert_preference TO classguard_app;

-- The forced row rules also bind the owner: the job row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('alert_check', now());

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 40 WHERE version = 39;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
