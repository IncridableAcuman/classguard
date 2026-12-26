--liquibase formatted sql

--changeset classguard:0025-site-rule-line-breaks splitStatements:false
--comment: Classroom track C-2 (D-165): 0024 checks the website rule entries joined by line breaks, so an entry that itself holds a line break would pass as two entries. No entry may contain one (the application never writes it; SiteEntries refuses it).
ALTER TABLE app.site_rule_set
    ADD CONSTRAINT site_rule_set_draft_domains_lines CHECK (position(E'\n' IN array_to_string(draft_domains, '')) = 0),
    ADD CONSTRAINT site_rule_set_draft_pages_lines CHECK (position(E'\n' IN array_to_string(draft_pages, '')) = 0);

ALTER TABLE app.site_rule_version
    ADD CONSTRAINT site_rule_version_domains_lines CHECK (position(E'\n' IN array_to_string(domains, '')) = 0),
    ADD CONSTRAINT site_rule_version_pages_lines CHECK (position(E'\n' IN array_to_string(pages, '')) = 0);

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 25 WHERE version = 24;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
