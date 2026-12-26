--liquibase formatted sql

--changeset classguard:0033-site-rule-levels splitStatements:false
--comment: Map section 7 (D-196 to D-199): website rule sets on more levels than the room. The organization has at most one rule set, a branch at most one, a static group at most one with a priority (1 to 100, unique in the organization, so two groups of one device never tie), and a device at most one (an exception). The nearest level wins: device, then the group with the highest priority, room, branch, organization; a device exception also wins during lessons. Rows of a branch, group or device that is deleted go with it (the application ends them first and records it).
CREATE TABLE app.organization_site_rules (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    rule_set_id uuid NOT NULL,
    assigned_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id),
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id)
);
CREATE INDEX organization_site_rules_set ON app.organization_site_rules (organization_id, rule_set_id);

CREATE TABLE app.branch_site_rules (
    organization_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    rule_set_id uuid NOT NULL,
    assigned_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, branch_id),
    FOREIGN KEY (organization_id, branch_id) REFERENCES app.branch (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id)
);
CREATE INDEX branch_site_rules_set ON app.branch_site_rules (organization_id, rule_set_id);

CREATE TABLE app.group_site_rules (
    organization_id uuid NOT NULL,
    group_id uuid NOT NULL,
    rule_set_id uuid NOT NULL,
    priority integer NOT NULL CHECK (priority BETWEEN 1 AND 100),
    assigned_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, group_id),
    UNIQUE (organization_id, priority),
    FOREIGN KEY (organization_id, group_id) REFERENCES app.device_group (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id)
);
CREATE INDEX group_site_rules_set ON app.group_site_rules (organization_id, rule_set_id);

CREATE TABLE app.device_site_rules (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    rule_set_id uuid NOT NULL,
    assigned_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id),
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id),
    FOREIGN KEY (organization_id, rule_set_id) REFERENCES app.site_rule_set (organization_id, id)
);
CREATE INDEX device_site_rules_set ON app.device_site_rules (organization_id, rule_set_id);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['organization_site_rules', 'branch_site_rules', 'group_site_rules', 'device_site_rules']
    LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)',
            t || '_own', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
        EXECUTE format('GRANT SELECT, INSERT, DELETE ON app.%I TO classguard_app', t);
    END LOOP;
END $$;
GRANT UPDATE (rule_set_id, assigned_at) ON app.organization_site_rules TO classguard_app;
GRANT UPDATE (rule_set_id, assigned_at) ON app.branch_site_rules TO classguard_app;
GRANT UPDATE (rule_set_id, priority, assigned_at) ON app.group_site_rules TO classguard_app;
GRANT UPDATE (rule_set_id, assigned_at) ON app.device_site_rules TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 33 WHERE version = 32;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
