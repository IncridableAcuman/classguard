--liquibase formatted sql

--changeset classguard:0052-integrations splitStatements:false
--comment: Map 19.4 and 19.7 (D-228, D-229). Webhooks: up to 10 HTTPS addresses of an organization receive chosen events (alerts opened, escalated, closed; every audit record) as signed POST requests; each event is one delivery with up to six attempts, kept 30 days. The signing secret is not stored: the server derives it from its key, the organization, the address and secret_version. SIEM: one syslog server of an organization (RFC 5424 over TLS, RFC 5425 framing) receives every audit record and alert change. integration_cursor and the cursor columns of siem_setting say how far each has read; the job integration_dispatch sends both.
CREATE TABLE app.webhook_endpoint (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    url text NOT NULL CHECK (length(url) BETWEEN 9 AND 500 AND url ~ '^https://[^[:space:][:cntrl:]]+$'),
    events text[] NOT NULL CHECK (cardinality(events) BETWEEN 1 AND 4
        AND events <@ ARRAY['alert.opened', 'alert.escalated', 'alert.closed', 'audit.recorded']::text[]),
    enabled boolean NOT NULL,
    secret_version integer NOT NULL CHECK (secret_version >= 1),
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    changed_at timestamptz NOT NULL CHECK (changed_at >= created_at),
    revision bigint NOT NULL CHECK (revision >= 1),
    failures_in_row integer NOT NULL DEFAULT 0 CHECK (failures_in_row >= 0),
    last_success_at timestamptz,
    last_failure_at timestamptz,
    last_failure text CHECK (last_failure ~ '^[a-z_0-9]{1,40}$'),
    PRIMARY KEY (organization_id, id)
);

CREATE TABLE app.webhook_delivery (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    endpoint_id uuid NOT NULL,
    event_key text NOT NULL CHECK (length(event_key) BETWEEN 1 AND 100),
    event_type text NOT NULL CHECK (event_type IN ('alert.opened', 'alert.escalated', 'alert.closed',
        'audit.recorded', 'test')),
    payload text NOT NULL CHECK (length(payload) BETWEEN 2 AND 16000),
    created_at timestamptz NOT NULL,
    state text NOT NULL CHECK (state IN ('queued', 'sent', 'failed')),
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 6),
    next_attempt_at timestamptz NOT NULL,
    finished_at timestamptz CHECK (finished_at >= created_at),
    response_status integer CHECK (response_status BETWEEN 100 AND 599),
    failure text CHECK (failure ~ '^[a-z_0-9]{1,40}$'),
    CHECK ((state = 'queued') = (finished_at IS NULL)),
    PRIMARY KEY (organization_id, id),
    UNIQUE (organization_id, endpoint_id, event_key),
    FOREIGN KEY (organization_id, endpoint_id) REFERENCES app.webhook_endpoint (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX webhook_delivery_due ON app.webhook_delivery (organization_id, next_attempt_at) WHERE state = 'queued';
CREATE INDEX webhook_delivery_time ON app.webhook_delivery (organization_id, created_at DESC, id);

CREATE TABLE app.integration_cursor (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    audit_position bigint NOT NULL CHECK (audit_position >= 0),
    alert_since timestamptz NOT NULL
);

CREATE TABLE app.siem_setting (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    enabled boolean NOT NULL,
    host text NOT NULL CHECK (length(host) BETWEEN 1 AND 253 AND host ~ '^[A-Za-z0-9.:-]+$'),
    port integer NOT NULL CHECK (port BETWEEN 1 AND 65535),
    ca_certificate text CHECK (length(ca_certificate) BETWEEN 1 AND 20000),
    changed_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision >= 1),
    audit_position bigint NOT NULL CHECK (audit_position >= 0),
    alert_since timestamptz NOT NULL,
    sent_total bigint NOT NULL DEFAULT 0 CHECK (sent_total >= 0),
    last_sent_at timestamptz,
    last_failure_at timestamptz,
    last_failure text CHECK (last_failure ~ '^[a-z_0-9]{1,40}$')
);

ALTER TABLE app.webhook_endpoint ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.webhook_endpoint FORCE ROW LEVEL SECURITY;
CREATE POLICY webhook_endpoint_own ON app.webhook_endpoint
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
ALTER TABLE app.webhook_delivery ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.webhook_delivery FORCE ROW LEVEL SECURITY;
CREATE POLICY webhook_delivery_own ON app.webhook_delivery
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
ALTER TABLE app.integration_cursor ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.integration_cursor FORCE ROW LEVEL SECURITY;
CREATE POLICY integration_cursor_own ON app.integration_cursor
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
ALTER TABLE app.siem_setting ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.siem_setting FORCE ROW LEVEL SECURITY;
CREATE POLICY siem_setting_own ON app.siem_setting
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

REVOKE ALL ON app.webhook_endpoint, app.webhook_delivery, app.integration_cursor, app.siem_setting FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.webhook_endpoint TO classguard_app;
GRANT UPDATE (name, url, events, enabled, secret_version, changed_at, revision, failures_in_row, last_success_at,
    last_failure_at, last_failure) ON app.webhook_endpoint TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.webhook_delivery TO classguard_app;
GRANT UPDATE (state, attempts, next_attempt_at, finished_at, response_status, failure) ON app.webhook_delivery
    TO classguard_app;
GRANT SELECT, INSERT ON app.integration_cursor TO classguard_app;
GRANT UPDATE (audit_position, alert_since) ON app.integration_cursor TO classguard_app;
GRANT SELECT, INSERT ON app.siem_setting TO classguard_app;
GRANT UPDATE (enabled, host, port, ca_certificate, changed_at, revision, audit_position, alert_since, sent_total,
    last_sent_at, last_failure_at, last_failure) ON app.siem_setting TO classguard_app;

-- The forced row rules also bind the owner: the job row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('integration_dispatch', now());

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 52 WHERE version = 51;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
