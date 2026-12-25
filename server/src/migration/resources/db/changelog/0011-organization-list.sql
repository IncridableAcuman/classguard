--liquibase formatted sql

--changeset classguard:0011-organization-list splitStatements:false
--comment: Slice step 1 (FR-ORG-001, SRS §6.2 GET /api/v1/organizations, DATABASE_ARCHITECTURE §3.4 "List of organizations, only with org.manage"): early lookup of identity, display name, sign-in name and state of the organizations, one page after a cursor, ordered by identity. The device count is not stored anywhere yet (no device table before M3). The route checks org.manage before it calls the lookup; the function owner reads only these columns.
GRANT SELECT (display_name) ON app.organization TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.organization_list(after_id uuid, max_rows integer)
    RETURNS TABLE (organization_id uuid, display_name text, sign_in_name text, state text)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT o.id, o.display_name, o.sign_in_name, o.state
      FROM app.organization o
     WHERE organization_list.after_id IS NULL OR o.id > organization_list.after_id
     ORDER BY o.id
     LIMIT least(greatest(organization_list.max_rows, 1), 201)
$$;

REVOKE ALL ON FUNCTION lookup.organization_list(uuid, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.organization_list(uuid, integer) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 11 WHERE version = 10;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
