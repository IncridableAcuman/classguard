--liquibase formatted sql

--changeset classguard:0007-known-browser splitStatements:false
--comment: M1 part 8 (FR-IAM-003/3 to /6, SECURITY_ARCHITECTURE §2.1, DATABASE_ARCHITECTURE §3.4, §4): early lookup of a user's known browser by the hash of its value. The hash contains the canonical sign-in name and address, so a value has no effect for another account; the lookup returns only account and end.
GRANT SELECT (organization_id, id, user_id, value_hash, expires_at, ended_at) ON app.user_known_browser
    TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.user_known_browser(value_hash text)
    RETURNS TABLE (organization_id uuid, browser_id uuid, user_id uuid, expires_at timestamptz)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT b.organization_id, b.id, b.user_id, b.expires_at
      FROM app.user_known_browser b
     WHERE b.value_hash = user_known_browser.value_hash AND b.ended_at IS NULL
$$;

REVOKE ALL ON FUNCTION lookup.user_known_browser(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.user_known_browser(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 7 WHERE version = 6;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
