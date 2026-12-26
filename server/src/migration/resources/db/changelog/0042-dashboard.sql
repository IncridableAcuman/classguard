--liquibase formatted sql

--changeset classguard:0042-dashboard splitStatements:false
--comment: Map section 14 (D-209 to D-212): the dashboard. organization_daily_statistic holds one line per organization and day (the organization's time zone) with the numbers of that day, written by the job dashboard_snapshot (every hour, the line of the day is replaced by the latest numbers); lines older than 365 days are removed by the same job. user_dashboard holds the widgets a user chose to see, in order. No device list, no person and no visited site is kept here.
CREATE TABLE app.organization_daily_statistic (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    day date NOT NULL,
    devices integer NOT NULL CHECK (devices >= 0),
    active integer NOT NULL CHECK (active >= 0),
    online integer NOT NULL CHECK (online >= 0),
    seen_last_day integer NOT NULL CHECK (seen_last_day >= 0),
    open_critical integer NOT NULL CHECK (open_critical >= 0),
    open_warning integer NOT NULL CHECK (open_warning >= 0),
    devices_unwanted integer NOT NULL CHECK (devices_unwanted >= 0),
    rules_current integer NOT NULL CHECK (rules_current >= 0),
    rules_total integer NOT NULL CHECK (rules_total >= rules_current),
    recorded_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, day)
);

CREATE TABLE app.user_dashboard (
    organization_id uuid NOT NULL,
    user_id uuid NOT NULL,
    widgets text[] NOT NULL CHECK (cardinality(widgets) <= 20),
    changed_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision >= 1),
    PRIMARY KEY (organization_id, user_id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['organization_daily_statistic', 'user_dashboard'] LOOP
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
GRANT SELECT, INSERT, DELETE ON app.organization_daily_statistic TO classguard_app;
GRANT UPDATE (devices, active, online, seen_last_day, open_critical, open_warning, devices_unwanted, rules_current,
    rules_total, recorded_at) ON app.organization_daily_statistic TO classguard_app;
GRANT SELECT, INSERT ON app.user_dashboard TO classguard_app;
GRANT UPDATE (widgets, changed_at, revision) ON app.user_dashboard TO classguard_app;

-- The forced row rules also bind the owner: the job row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('dashboard_snapshot', now());

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 42 WHERE version = 41;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
