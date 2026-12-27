--liquibase formatted sql

--changeset classguard:0069-app-rules splitStatements:false
--comment: Map 9.2 to 9.4 (D-257): program rules in website rule sets. A rule set's draft and each version get a program mode (off; block: the listed programs are stopped; allow_only: only the listed programs run in the user's session) and up to 200 program entries: a program file name, or a folder (Windows path with a drive letter, or a Linux path) ending with its separator. The application normalizes the entries (AppEntries); these checks keep a wrong value out even so. A version may now hold no site when it has programs; a version with a program mode other than off has at least one program.
ALTER TABLE app.site_rule_set
    ADD COLUMN draft_app_mode text NOT NULL DEFAULT 'off' CHECK (draft_app_mode IN ('off', 'block', 'allow_only')),
    ADD COLUMN draft_apps text[] NOT NULL DEFAULT '{}' CHECK (cardinality(draft_apps) <= 200),
    ADD CONSTRAINT site_rule_set_draft_apps_entries CHECK (array_position(draft_apps, NULL) IS NULL
        AND position(E'\n' IN array_to_string(draft_apps, '')) = 0
        AND (cardinality(draft_apps) = 0
            OR array_to_string(draft_apps, E'\n') ~ '^[^\n[:upper:][:cntrl:]]{1,250}(\n[^\n[:upper:][:cntrl:]]{1,250})*$'));

ALTER TABLE app.site_rule_version
    ADD COLUMN app_mode text NOT NULL DEFAULT 'off' CHECK (app_mode IN ('off', 'block', 'allow_only')),
    ADD COLUMN apps text[] NOT NULL DEFAULT '{}' CHECK (cardinality(apps) <= 200),
    ADD CONSTRAINT site_rule_version_apps_entries CHECK (array_position(apps, NULL) IS NULL
        AND position(E'\n' IN array_to_string(apps, '')) = 0
        AND (cardinality(apps) = 0
            OR array_to_string(apps, E'\n') ~ '^[^\n[:upper:][:cntrl:]]{1,250}(\n[^\n[:upper:][:cntrl:]]{1,250})*$')),
    ADD CONSTRAINT site_rule_version_apps_present CHECK (app_mode = 'off' OR cardinality(apps) >= 1),
    DROP CONSTRAINT site_rule_version_check,
    ADD CONSTRAINT site_rule_version_entries CHECK (cardinality(domains) + cardinality(pages) <= 1000
        AND (cardinality(domains) + cardinality(pages) >= 1 OR app_mode <> 'off'));

GRANT UPDATE (draft_app_mode, draft_apps) ON app.site_rule_set TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 69 WHERE version = 68;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
