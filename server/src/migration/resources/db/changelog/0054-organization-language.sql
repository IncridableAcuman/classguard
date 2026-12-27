--liquibase formatted sql

--changeset classguard:0054-organization-language splitStatements:false
--comment: Map 20.16 (D-236). Each organization has one language for the texts the server writes (e-mails, report titles and columns, CSV files): uz (Latin), ru or en; Uzbek for existing and new organizations. Only the Owner changes it, with the revision.

ALTER TABLE app.organization ADD COLUMN language text NOT NULL DEFAULT 'uz'
    CHECK (language IN ('uz', 'ru', 'en'));
GRANT UPDATE (language) ON app.organization TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 54 WHERE version = 53;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
