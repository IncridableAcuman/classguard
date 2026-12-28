--liquibase formatted sql

--changeset classguard:0084-room-alerts splitStatements:false
--comment: Room alerts of the AI Smart Classroom (map 22.3, 22.5, D-283): the alert job opens an alert while a room's fresh value is beyond the organization's limits (or above its capacity), or a safety event of the last 24 hours exists, and closes it when that ends; e-mailed and sent to webhooks like device alerts. Limits per organization (no row = the defaults of D-277). Rooms only, never people (D-276).
CREATE TABLE app.room_alert_setting (
    organization_id uuid NOT NULL PRIMARY KEY REFERENCES app.organization (id),
    co2_warning integer NOT NULL CHECK (co2_warning BETWEEN 400 AND 5000),
    co2_critical integer NOT NULL CHECK (co2_critical BETWEEN 400 AND 5000),
    temperature_min integer NOT NULL CHECK (temperature_min BETWEEN -10 AND 40),
    temperature_max integer NOT NULL CHECK (temperature_max BETWEEN -10 AND 40),
    humidity_min integer NOT NULL CHECK (humidity_min BETWEEN 0 AND 100),
    humidity_max integer NOT NULL CHECK (humidity_max BETWEEN 0 AND 100),
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1),
    CHECK (co2_warning < co2_critical),
    CHECK (temperature_min < temperature_max),
    CHECK (humidity_min < humidity_max)
);

CREATE TABLE app.room_alert (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    room_id uuid NOT NULL,
    kind text NOT NULL CHECK (kind IN ('safety_event', 'over_capacity', 'co2_high', 'temperature_low',
        'temperature_high', 'humidity_low', 'humidity_high')),
    level text NOT NULL CHECK (level IN ('warning', 'critical')),
    opened_at timestamptz NOT NULL,
    seen_at timestamptz NOT NULL CHECK (seen_at >= opened_at),
    closed_at timestamptz CHECK (closed_at >= opened_at),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX room_alert_open ON app.room_alert (organization_id, room_id, kind) WHERE closed_at IS NULL;
CREATE INDEX room_alert_times ON app.room_alert (organization_id, opened_at);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['room_alert_setting', 'room_alert'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)',
            t || '_own', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
    END LOOP;
END $$;
GRANT SELECT, INSERT ON app.room_alert_setting TO classguard_app;
GRANT UPDATE (co2_warning, co2_critical, temperature_min, temperature_max, humidity_min, humidity_max, changed_at,
    changed_by_name, revision) ON app.room_alert_setting TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.room_alert TO classguard_app;
GRANT UPDATE (level, seen_at, closed_at) ON app.room_alert TO classguard_app;

-- Webhooks may ask for room alerts; alert e-mails may be about rooms.
ALTER TABLE app.webhook_endpoint DROP CONSTRAINT webhook_endpoint_events_check;
ALTER TABLE app.webhook_endpoint ADD CONSTRAINT webhook_endpoint_events_check CHECK (cardinality(events) BETWEEN 1 AND 6
    AND events <@ ARRAY['alert.opened', 'alert.escalated', 'alert.closed', 'room_alert.opened', 'room_alert.closed',
        'audit.recorded']::text[]);
ALTER TABLE app.webhook_delivery DROP CONSTRAINT webhook_delivery_event_type_check;
ALTER TABLE app.webhook_delivery ADD CONSTRAINT webhook_delivery_event_type_check CHECK (event_type IN ('alert.opened',
    'alert.escalated', 'alert.closed', 'room_alert.opened', 'room_alert.closed', 'audit.recorded', 'test'));
ALTER TABLE app.email_message DROP CONSTRAINT email_message_reason_check;
ALTER TABLE app.email_message ADD CONSTRAINT email_message_reason_check
    CHECK (reason IN ('alert_opened', 'alert_escalated', 'room_alert_opened', 'test', 'report', 'security_notice',
        'email_verification'));

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 84 WHERE version = 83;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
