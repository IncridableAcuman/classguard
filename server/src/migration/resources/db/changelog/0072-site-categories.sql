--liquibase formatted sql

--changeset classguard:0072-site-categories splitStatements:false
--comment: Map 8.6 (D-263). Site categories from open lists (UT1, Université Toulouse Capitole, CC BY-SA 4.0). The Platform Operator uploads a category's domains file in parts (site_category_upload, site_category_upload_part; platform tables). On completion the server turns it into the category's list: the first 8 bytes of the SHA-256 of every domain, sorted and without repeats (site_category_list with its SHA-256, site_category_list_part with the bytes), which agents download for their DNS filter; the domains themselves are not kept. A rule set names categories for its draft and versions (draft_categories, categories; only with sites in block mode).
CREATE TABLE app.site_category_upload (
    id uuid PRIMARY KEY,
    category text NOT NULL CHECK (category ~ '^[a-z][a-z_]{1,39}$'),
    size bigint NOT NULL CHECK (size BETWEEN 1 AND 268435456),
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200)
);

CREATE TABLE app.site_category_upload_part (
    upload_id uuid NOT NULL REFERENCES app.site_category_upload (id) ON DELETE CASCADE,
    part integer NOT NULL CHECK (part >= 0),
    data bytea NOT NULL,
    PRIMARY KEY (upload_id, part)
);

CREATE TABLE app.site_category_list (
    category text PRIMARY KEY CHECK (category ~ '^[a-z][a-z_]{1,39}$'),
    domain_count integer NOT NULL CHECK (domain_count BETWEEN 1 AND 20000000),
    size bigint NOT NULL CHECK (size >= 12),
    sha256 text NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    imported_at timestamptz NOT NULL,
    imported_by_name text NOT NULL CHECK (length(imported_by_name) BETWEEN 1 AND 200)
);

CREATE TABLE app.site_category_list_part (
    category text NOT NULL REFERENCES app.site_category_list (category) ON DELETE CASCADE,
    part integer NOT NULL CHECK (part >= 0),
    data bytea NOT NULL,
    PRIMARY KEY (category, part)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['site_category_upload', 'site_category_upload_part', 'site_category_list',
                             'site_category_list_part'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format($p$CREATE POLICY %I ON app.%I
            USING (current_setting('classguard.context', true) = 'platform')
            WITH CHECK (current_setting('classguard.context', true) = 'platform')$p$, t || '_platform', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
        EXECUTE format('GRANT SELECT, INSERT, DELETE ON app.%I TO classguard_app', t);
    END LOOP;
END $$;
GRANT UPDATE (data) ON app.site_category_upload_part TO classguard_app;
GRANT UPDATE (data) ON app.site_category_list_part TO classguard_app;

ALTER TABLE app.site_rule_set ADD COLUMN draft_categories text[] NOT NULL DEFAULT '{}'
    CHECK (cardinality(draft_categories) <= 40);
GRANT UPDATE (draft_categories) ON app.site_rule_set TO classguard_app;
ALTER TABLE app.site_rule_version ADD COLUMN categories text[] NOT NULL DEFAULT '{}'
    CHECK (cardinality(categories) <= 40);
-- A version may block only categories (D-263).
ALTER TABLE app.site_rule_version
    DROP CONSTRAINT site_rule_version_entries,
    ADD CONSTRAINT site_rule_version_entries CHECK (cardinality(domains) + cardinality(pages) <= 1000
        AND (cardinality(domains) + cardinality(pages) + cardinality(categories) >= 1 OR app_mode <> 'off'));

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 72 WHERE version = 71;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
