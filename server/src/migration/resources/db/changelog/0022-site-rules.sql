--liquibase formatted sql

--changeset classguard:0022-site-rules splitStatements:false
--comment: Classroom track C-2 (D-165, docs/product/CLASSROOM_TRACK.md): website rules. A rule set has a mode (block the listed sites, or allow only them), domains (each also covers its subdomains) and exact pages (host and path), as one draft and published versions that can never be changed (the application account may only insert and read versions). A room has at most one rule set; deleting the room removes its row. The values are normalized by the application; the table bounds their number and length.
CREATE TABLE app.site_rule_set (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100 AND name = btrim(name) AND name !~ '[[:cntrl:]]'),
    draft_mode text NOT NULL CHECK (draft_mode IN ('block', 'allow_only')),
    draft_domains text[] NOT NULL CHECK (cardinality(draft_domains) <= 1000),
    draft_pages text[] NOT NULL CHECK (cardinality(draft_pages) <= 1000),
    draft_changed_at timestamptz NOT NULL,
    draft_changed_by_name text NOT NULL CHECK (length(draft_changed_by_name) BETWEEN 1 AND 200),
    current_version integer CHECK (current_version >= 1),
    created_at timestamptz NOT NULL,
    archived_at timestamptz CHECK (archived_at >= created_at),
    revision bigint NOT NULL CHECK (revision >= 1),
    PRIMARY KEY (organization_id, id),
    CHECK (cardinality(draft_domains) + cardinality(draft_pages) <= 1000)
);
CREATE UNIQUE INDEX site_rule_set_name ON app.site_rule_set (organization_id, lower(name)) WHERE archived_at IS NULL;

CREATE TABLE app.site_rule_version (
    organization_id uuid NOT NULL,
    rule_set_id uuid NOT NULL,
    version integer NOT NULL CHECK (version >= 1),
    mode text NOT NULL CHECK (mode IN ('block', 'allow_only')),
    domains text[] NOT NULL,
    pages text[] NOT NULL,
    published_at timestamptz NOT NULL,
    published_by uuid NOT NULL,
    published_by_name text NOT NULL CHECK (length(published_by_name) BETWEEN 1 AND 200),
    PRIMARY KEY (organization_id, rule_set_id, version),
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id),
    CHECK (cardinality(domains) + cardinality(pages) BETWEEN 1 AND 1000)
);

CREATE TABLE app.room_site_rules (
    organization_id uuid NOT NULL,
    room_id uuid NOT NULL,
    rule_set_id uuid NOT NULL,
    assigned_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, room_id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id)
);
CREATE INDEX room_site_rules_set ON app.room_site_rules (organization_id, rule_set_id);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['site_rule_set', 'site_rule_version', 'room_site_rules'] LOOP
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
GRANT SELECT, INSERT ON app.site_rule_set TO classguard_app;
GRANT UPDATE (name, draft_mode, draft_domains, draft_pages, draft_changed_at, draft_changed_by_name, current_version,
    archived_at, revision) ON app.site_rule_set TO classguard_app;
-- A published version cannot be changed or removed.
GRANT SELECT, INSERT ON app.site_rule_version TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.room_site_rules TO classguard_app;
GRANT UPDATE (rule_set_id, assigned_at) ON app.room_site_rules TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 22 WHERE version = 21;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
