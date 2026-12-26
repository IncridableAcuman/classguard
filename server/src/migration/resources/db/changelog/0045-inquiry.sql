--liquibase formatted sql

--changeset classguard:0045-inquiry splitStatements:false
--comment: Inquiries from the public landing page (contact form): name, phone, optional organization, number of computers and message, as the visitor wrote them, with the page language. Only the Platform Operator reads them and moves them through new, contacted and closed (platform context only, no organization). The network address of the visitor is not kept.
CREATE TABLE app.inquiry (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
    organization_name text CHECK (length(organization_name) BETWEEN 1 AND 150),
    phone text NOT NULL CHECK (phone ~ '^\+?[0-9 ()-]{5,32}$'),
    computers integer CHECK (computers BETWEEN 1 AND 100000),
    message text CHECK (length(message) BETWEEN 1 AND 2000),
    language text NOT NULL CHECK (language IN ('uz', 'ru', 'en')),
    state text NOT NULL CHECK (state IN ('new', 'contacted', 'closed')),
    changed_at timestamptz,
    changed_by_name text CHECK (length(changed_by_name) <= 200),
    revision bigint NOT NULL CHECK (revision >= 1)
);
CREATE INDEX inquiry_list ON app.inquiry (created_at DESC, id DESC);

ALTER TABLE app.inquiry ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.inquiry FORCE ROW LEVEL SECURITY;
CREATE POLICY inquiry_platform ON app.inquiry
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.inquiry FROM PUBLIC;
GRANT SELECT, INSERT ON app.inquiry TO classguard_app;
GRANT UPDATE (state, changed_at, changed_by_name, revision) ON app.inquiry TO classguard_app;

DO $$
DECLARE
    changed integer;
BEGIN
    UPDATE app.structure_version SET version = 45 WHERE version = 44;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
