--liquibase formatted sql

--changeset classguard:0074-service-settings splitStatements:false
--comment: Map 18.1 (D-268): server-wide settings the Platform Operator changes in the console, kept in the one platform row of service_setting. The support contact (name, e-mail, phone, web or Telegram link, each optional) is shown on the sign-in page and in the console. The announcement (at most 500 characters, info or warning, optional end) is a banner for every signed-in user and blocks nothing, unlike maintenance mode. default_language is the language a new organization starts with. Every change raises the revision and is recorded in the platform audit log.
ALTER TABLE app.service_setting
    ADD COLUMN support_name text CHECK (length(support_name) BETWEEN 1 AND 200),
    ADD COLUMN support_email text CHECK (length(support_email) BETWEEN 3 AND 254),
    ADD COLUMN support_phone text CHECK (support_phone ~ '^\+?[0-9 ()-]{5,30}$'),
    ADD COLUMN support_link text CHECK (length(support_link) BETWEEN 9 AND 300 AND support_link ~ '^https://'),
    ADD COLUMN announcement_message text CHECK (length(announcement_message) BETWEEN 1 AND 500),
    ADD COLUMN announcement_level text CHECK (announcement_level IN ('info', 'warning')),
    ADD COLUMN announcement_until timestamptz,
    ADD COLUMN default_language text NOT NULL DEFAULT 'uz' CHECK (default_language IN ('uz', 'ru', 'en')),
    ADD CONSTRAINT service_setting_announcement CHECK ((announcement_message IS NULL) = (announcement_level IS NULL)
        AND (announcement_message IS NOT NULL OR announcement_until IS NULL));
GRANT UPDATE (support_name, support_email, support_phone, support_link, announcement_message, announcement_level,
    announcement_until, default_language) ON app.service_setting TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 74 WHERE version = 73;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
