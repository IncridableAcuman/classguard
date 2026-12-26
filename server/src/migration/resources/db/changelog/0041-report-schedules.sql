--liquibase formatted sql

--changeset classguard:0041-report-schedules splitStatements:false
--comment: Map section 15.8: scheduled reports. A schedule names one report of the catalog (GET /api/v1/reports), daily or weekly; the job report_schedule (every 15 minutes, ADR-013) builds each due report with the whole organization and only the report's permission, and stores it as CSV text in report_run (at most 2,000,000 characters). Runs are kept 90 days and seen by users with the report's permission and the whole organization. Nothing is e-mailed (D-182). Creating and removing a schedule are audited.
CREATE TABLE app.report_schedule (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    report_id text NOT NULL CHECK (report_id ~ '^[a-z]+(-[a-z]+)*$' AND length(report_id) <= 40),
    frequency text NOT NULL CHECK (frequency IN ('daily', 'weekly')),
    period_days integer NOT NULL CHECK (period_days BETWEEN 1 AND 90),
    next_run_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    created_by uuid NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    PRIMARY KEY (organization_id, id)
);

CREATE TABLE app.report_run (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    schedule_id uuid,
    report_id text NOT NULL CHECK (report_id ~ '^[a-z]+(-[a-z]+)*$' AND length(report_id) <= 40),
    period_from timestamptz,
    period_to timestamptz,
    generated_at timestamptz NOT NULL,
    content text NOT NULL CHECK (length(content) <= 2000000),
    rows_count integer NOT NULL CHECK (rows_count >= 0),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, schedule_id) REFERENCES app.report_schedule (organization_id, id) ON DELETE SET NULL (schedule_id)
);
CREATE INDEX report_run_time ON app.report_run (organization_id, generated_at DESC, id);

ALTER TABLE app.report_schedule ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.report_schedule FORCE ROW LEVEL SECURITY;
CREATE POLICY report_schedule_own ON app.report_schedule
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
ALTER TABLE app.report_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.report_run FORCE ROW LEVEL SECURITY;
CREATE POLICY report_run_own ON app.report_run
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

REVOKE ALL ON app.report_schedule, app.report_run FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.report_schedule TO classguard_app;
GRANT UPDATE (next_run_at) ON app.report_schedule TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.report_run TO classguard_app;

-- The forced row rules also bind the owner: the job row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('report_schedule', now());

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 41 WHERE version = 40;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
