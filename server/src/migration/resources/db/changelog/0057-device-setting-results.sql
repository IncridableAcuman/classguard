--liquibase formatted sql

--changeset classguard:0057-device-setting-results splitStatements:false
--comment: FR-POL-004 and FR-POL-005 (D-240): the latest result per device and managed setting as the agent reports it through POST /agent/v1/policy-results: applied (read again after applying), failed (with the reason, also "reversed: server not reachable" and "failed: managed by another tool"), not_supported, pending. rules_checksum is the checksum of the signed document the result belongs to; policy_id and policy_version name the first source policy of the setting in that document (D-152). reported_at is the device's time (bounded by the server), received_at the database time. When the last assignment of a setting ends, the agent restores the original value and reports released: the row is deleted. Changes of a result go to the device history, not the audit log (SRS §7.4).
CREATE TABLE app.device_setting_result (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    setting text NOT NULL CHECK (setting IN ('firewall', 'screenLockMinutes')),
    result text NOT NULL CHECK (result IN ('applied', 'failed', 'not_supported', 'pending')),
    reason text CHECK (length(reason) BETWEEN 1 AND 500 AND reason !~ '[[:cntrl:]]'),
    rules_checksum text NOT NULL CHECK (rules_checksum ~ '^[0-9a-f]{64}$'),
    policy_id uuid,
    policy_version integer CHECK (policy_version >= 1),
    reported_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id, setting),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    CHECK ((policy_id IS NULL) = (policy_version IS NULL))
);

ALTER TABLE app.device_setting_result ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_setting_result FORCE ROW LEVEL SECURITY;
CREATE POLICY device_setting_result_own ON app.device_setting_result
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_setting_result FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.device_setting_result TO classguard_app;
GRANT UPDATE (result, reason, rules_checksum, policy_id, policy_version, reported_at, received_at)
    ON app.device_setting_result TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 57 WHERE version = 56;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
