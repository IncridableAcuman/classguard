--liquibase formatted sql

--changeset classguard:0063-replaced-device-key splitStatements:false
--comment: FR-DEV-003 main flow 3 and acceptance criterion 4 (device map 5.19, AT-106): a device key whose credential was replaced by a renewal (end_reason 'renewed', set when its successor was first used) is still refused with 401, but the server must find its device first. If the device is pending or active and the successor was first used less than 90 days ago, the device is marked as a suspected copy (the copy renewed first; the real computer still has the earlier key). Older keys, and keys of revoked or retired devices, are only refused and recorded in the device history. One early lookup of DATABASE_ARCHITECTURE §3.4, for renewed credentials only; state, age and the mark are decided under a row lock in the organization context.
GRANT SELECT (end_reason) ON app.device_credential TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.replaced_device_credential(fingerprint text)
    RETURNS TABLE (organization_id uuid, device_id uuid)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT c.organization_id, c.device_id
      FROM app.device_credential c
     WHERE c.fingerprint = replaced_device_credential.fingerprint
       AND c.end_reason = 'renewed'
     ORDER BY c.ended_at DESC
     LIMIT 1
$$;

REVOKE ALL ON FUNCTION lookup.replaced_device_credential(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.replaced_device_credential(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 63 WHERE version = 62;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
