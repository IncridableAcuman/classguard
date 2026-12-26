--liquibase formatted sql

--changeset classguard:0017-enrollment-token-retention splitStatements:false
--comment: Retention of enrollment tokens (SRS §7.1 EnrollmentToken "30 days after end", FR-ORG-005, DATABASE_ARCHITECTURE §3 "deletes expired data, one organization at a time", §3.4 early lookup "identifiers of all organizations: jobs, retention; no names"). The retention account gets: the identifiers of all organizations through one early lookup (no names, no state); on app.enrollment_token only the columns that decide the end and DELETE (never the hash, the label or a creator); add records to the audit log of an organization and move its chain (the record of a deletion is written in the same transaction, so no record means no deletion). It gets no right to delete audit records and none on any other organization table. Row rules of each table stay in force: the run works in the context of one organization after the other.
SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.organization_ids(after_id uuid, max_rows integer)
    RETURNS TABLE (organization_id uuid)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT o.id
      FROM app.organization o
     WHERE organization_ids.after_id IS NULL OR o.id > organization_ids.after_id
     ORDER BY o.id
     LIMIT least(greatest(organization_ids.max_rows, 1), 1000)
$$;

REVOKE ALL ON FUNCTION lookup.organization_ids(uuid, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.organization_ids(uuid, integer) TO classguard_retention;

RESET ROLE;

GRANT USAGE ON SCHEMA lookup TO classguard_retention;
GRANT SELECT (organization_id, id, state, expires_at, cancelled_at, used_at) ON app.enrollment_token
    TO classguard_retention;
GRANT DELETE ON app.enrollment_token TO classguard_retention;
GRANT SELECT ON app.organization_chain TO classguard_retention;
GRANT UPDATE (last_position, last_value) ON app.organization_chain TO classguard_retention;
-- The audit tables belong to the partition owner (§3.1, NV-6).
SET LOCAL ROLE classguard_partition_owner;
GRANT SELECT, INSERT ON audit.organization_record TO classguard_retention;
RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 17 WHERE version = 16;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
