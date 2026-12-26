--liquibase formatted sql

--changeset classguard:0047-security-incident splitStatements:false
--comment: Device map 13.15, minimal security incident management. An incident of an organization has a title, an optional description, a severity (low, medium, high) and a state (open, investigating, closed); it may name the audit record (security event) it was opened from, with that record's action and time copied, because audit records are removed after one year (13.10) and must stay removable. Notes are only added, never changed or removed. Every change is also written to the organization's audit log by the application.
CREATE TABLE app.security_incident (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    title text NOT NULL CHECK (length(title) BETWEEN 1 AND 200),
    description text CHECK (length(description) BETWEEN 1 AND 4000),
    severity text NOT NULL CHECK (severity IN ('low', 'medium', 'high')),
    state text NOT NULL CHECK (state IN ('open', 'investigating', 'closed')),
    source_event_id uuid,
    source_action text CHECK (length(source_action) <= 100),
    source_time timestamptz,
    opened_at timestamptz NOT NULL,
    opened_by uuid NOT NULL,
    opened_by_name text NOT NULL CHECK (length(opened_by_name) BETWEEN 1 AND 200),
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    closed_at timestamptz,
    revision bigint NOT NULL CHECK (revision >= 1),
    PRIMARY KEY (organization_id, id),
    CHECK ((state = 'closed') = (closed_at IS NOT NULL)),
    CHECK ((source_event_id IS NULL) = (source_action IS NULL) AND (source_event_id IS NULL) = (source_time IS NULL))
);
CREATE INDEX security_incident_list ON app.security_incident (organization_id, opened_at DESC, id DESC);

CREATE TABLE app.security_incident_note (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    incident_id uuid NOT NULL,
    written_at timestamptz NOT NULL,
    author_id uuid NOT NULL,
    author_name text NOT NULL CHECK (length(author_name) BETWEEN 1 AND 200),
    text text NOT NULL CHECK (length(text) BETWEEN 1 AND 4000),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, incident_id) REFERENCES app.security_incident (organization_id, id)
);
CREATE INDEX security_incident_note_of ON app.security_incident_note (organization_id, incident_id, written_at);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['security_incident', 'security_incident_note'] LOOP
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
GRANT SELECT, INSERT ON app.security_incident TO classguard_app;
GRANT UPDATE (severity, state, changed_at, changed_by_name, closed_at, revision) ON app.security_incident
    TO classguard_app;
GRANT SELECT, INSERT ON app.security_incident_note TO classguard_app;

DO $$
DECLARE
    changed integer;
BEGIN
    UPDATE app.structure_version SET version = 47 WHERE version = 46;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
