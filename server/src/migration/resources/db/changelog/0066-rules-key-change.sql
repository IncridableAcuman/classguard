--liquibase formatted sql

--changeset classguard:0066-rules-key-change splitStatements:false
--comment: Map 7.17 (D-249): key change of the rules signing key. Each agent names the rules keys it trusts with every rules request (header ClassGuard-Rules-Keys); the server keeps the last list per device, so the Platform Operator sees how many computers have learnt the next key before switching to it. The list is written again only when it changes or after an hour; it holds only public key ids.

CREATE TABLE app.device_rules_key (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    key_ids text NOT NULL CHECK (key_ids ~ '^[0-9a-f]{16}(,[0-9a-f]{16}){0,3}$'),
    reported_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id) ON DELETE CASCADE
);
CREATE INDEX device_rules_key_reported ON app.device_rules_key (organization_id, reported_at);
ALTER TABLE app.device_rules_key ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.device_rules_key FORCE ROW LEVEL SECURITY;
CREATE POLICY device_rules_key_own ON app.device_rules_key
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.device_rules_key FROM PUBLIC;
GRANT SELECT, INSERT ON app.device_rules_key TO classguard_app;
GRANT UPDATE (key_ids, reported_at) ON app.device_rules_key TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 66 WHERE version = 65;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
