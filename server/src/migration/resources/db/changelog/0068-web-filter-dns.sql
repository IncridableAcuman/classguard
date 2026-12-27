--liquibase formatted sql

--changeset classguard:0068-web-filter-dns splitStatements:false
--comment: Map 8.13 and 8.14 (D-261, D-262). web_filter_setting: per organization whether the agents run their DNS filter (dnsFilter in the signed rules); no row = off. web_block_count: how many lookups the DNS filter of a device blocked for one rule set on one day of the device's clock, as the agent reports the total of the day through PUT /agent/v1/web-blocks. No domain, address, time of day or account is stored: only the count (privacy, D-262). Counts older than 180 days are removed when the device reports.
CREATE TABLE app.web_filter_setting (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    dns_filter boolean NOT NULL,
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1)
);

ALTER TABLE app.web_filter_setting ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.web_filter_setting FORCE ROW LEVEL SECURITY;
CREATE POLICY web_filter_setting_own ON app.web_filter_setting
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.web_filter_setting FROM PUBLIC;
GRANT SELECT, INSERT ON app.web_filter_setting TO classguard_app;
GRANT UPDATE (dns_filter, changed_at, changed_by_name, revision) ON app.web_filter_setting TO classguard_app;

CREATE TABLE app.web_block_count (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    rule_set_id uuid NOT NULL,
    day date NOT NULL,
    count bigint NOT NULL CHECK (count BETWEEN 1 AND 10000000),
    received_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id, rule_set_id, day),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id)
);
CREATE INDEX web_block_count_day ON app.web_block_count (organization_id, day);

ALTER TABLE app.web_block_count ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.web_block_count FORCE ROW LEVEL SECURITY;
CREATE POLICY web_block_count_own ON app.web_block_count
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);
REVOKE ALL ON app.web_block_count FROM PUBLIC;
GRANT SELECT, INSERT, DELETE ON app.web_block_count TO classguard_app;
GRANT UPDATE (count, received_at) ON app.web_block_count TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 68 WHERE version = 67;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
