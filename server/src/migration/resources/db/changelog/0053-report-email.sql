--liquibase formatted sql

--changeset classguard:0053-report-email splitStatements:false
--comment: Map 15.8 (D-235). A scheduled report may be e-mailed with its CSV to chosen users of the organization through the organization's own e-mail (D-225). The schedule keeps the user ids; the e-mail queue keeps the run to attach, so the CSV is never copied into the queue; a message of a removed run is removed with it.

ALTER TABLE app.report_schedule ADD COLUMN recipients uuid[] NOT NULL DEFAULT '{}'
    CHECK (cardinality(recipients) <= 20 AND array_position(recipients, NULL) IS NULL);
GRANT UPDATE (recipients) ON app.report_schedule TO classguard_app;

ALTER TABLE app.email_message DROP CONSTRAINT email_message_reason_check;
ALTER TABLE app.email_message ADD CONSTRAINT email_message_reason_check
    CHECK (reason IN ('alert_opened', 'alert_escalated', 'test', 'report'));
ALTER TABLE app.email_message ADD COLUMN report_run_id uuid;
ALTER TABLE app.email_message ADD CONSTRAINT email_message_report_run
    FOREIGN KEY (organization_id, report_run_id) REFERENCES app.report_run (organization_id, id) ON DELETE CASCADE;
ALTER TABLE app.email_message ADD CONSTRAINT email_message_report_check
    CHECK ((reason = 'report') = (report_run_id IS NOT NULL));
CREATE INDEX email_message_report_run ON app.email_message (organization_id, report_run_id)
    WHERE report_run_id IS NOT NULL;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 53 WHERE version = 52;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
