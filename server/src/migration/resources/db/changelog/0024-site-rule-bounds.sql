--liquibase formatted sql

--changeset classguard:0024-site-rule-bounds splitStatements:false
--comment: Classroom track C-2 (D-165): bounds of each website rule entry, as the 0022 comment promised ("number and length"). A domain is 1 to 253 characters of lower-case letters, digits, dots and hyphens; a page is 1 to 2,000 printable ASCII characters without spaces; no entry is NULL. The application normalizes the values (SiteEntries); these checks keep a wrong value out even so. The entries are checked joined by line breaks, which no entry may contain: PostgreSQL bounds a regular expression repeat at 255, so a page is up to 8 parts of up to 250. The current version of a set must exist among its versions.
ALTER TABLE app.site_rule_set
    ADD CONSTRAINT site_rule_set_draft_domains_entries CHECK (array_position(draft_domains, NULL) IS NULL
        AND (cardinality(draft_domains) = 0
            OR array_to_string(draft_domains, E'\n') ~ '^[a-z0-9.-]{1,253}(\n[a-z0-9.-]{1,253})*$')),
    ADD CONSTRAINT site_rule_set_draft_pages_entries CHECK (array_position(draft_pages, NULL) IS NULL
        AND (cardinality(draft_pages) = 0
            OR array_to_string(draft_pages, E'\n') ~ '^(?:[!-~]{1,250}){1,8}(\n(?:[!-~]{1,250}){1,8})*$')),
    ADD CONSTRAINT site_rule_set_current_version_exists FOREIGN KEY (organization_id, id, current_version)
        REFERENCES app.site_rule_version (organization_id, rule_set_id, version);

ALTER TABLE app.site_rule_version
    ADD CONSTRAINT site_rule_version_domains_entries CHECK (array_position(domains, NULL) IS NULL
        AND (cardinality(domains) = 0
            OR array_to_string(domains, E'\n') ~ '^[a-z0-9.-]{1,253}(\n[a-z0-9.-]{1,253})*$')),
    ADD CONSTRAINT site_rule_version_pages_entries CHECK (array_position(pages, NULL) IS NULL
        AND (cardinality(pages) = 0
            OR array_to_string(pages, E'\n') ~ '^(?:[!-~]{1,250}){1,8}(\n(?:[!-~]{1,250}){1,8})*$'));

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 24 WHERE version = 23;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
