--liquibase formatted sql

--changeset classguard:0044-audit-retention splitStatements:false
--comment: Device map 13.10 (SRS §7.1 AuditEvent: 1 year, D-60/4; FR-ORG-005; FR-AUD-002 main flow 4): the retention program removes audit records older than one year, in each chain from its oldest record up to the last old one. In the same transaction it writes the record audit.records_removed with the last removed position and its chain value, so the rest of the chain stays verifiable. Only the retention account gets DELETE; the application account keeps only SELECT and INSERT (AT-072). Empty month parts stay until the removal of parts is decided (K-19).
-- The audit tables belong to the partition owner (§3.1, NV-6).
SET LOCAL ROLE classguard_partition_owner;
GRANT DELETE ON audit.organization_record, audit.platform_record TO classguard_retention;
RESET ROLE;

DO $$
DECLARE
    changed integer;
BEGIN
    UPDATE app.structure_version SET version = 44 WHERE version = 43;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
