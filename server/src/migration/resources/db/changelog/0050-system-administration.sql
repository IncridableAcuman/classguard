--liquibase formatted sql

--changeset classguard:0050-system-administration splitStatements:false
--comment: Map section 18 (D-222 to D-224). Jobs can be paused by the Platform Operator: while paused_at is set, a trigger keeps next_start_at at infinity, so no server claims the job, and a run that was already going cannot schedule itself again. service_setting is one platform row with maintenance mode (organization users may only read). organization_feature_off lists, per organization, the product areas the operator turned off. It is a platform table: organization users never read it, and the server checks it in the platform context. organization_id refers to the organization but gives no access to it.
ALTER TABLE app.job ADD COLUMN paused_at timestamptz;
ALTER TABLE app.job ADD COLUMN paused_by_name text CHECK (length(paused_by_name) BETWEEN 1 AND 200);
ALTER TABLE app.job ADD CONSTRAINT job_paused_by CHECK ((paused_at IS NULL) = (paused_by_name IS NULL));

CREATE FUNCTION app.job_keep_paused() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    IF NEW.paused_at IS NOT NULL THEN
        NEW.next_start_at := 'infinity';
    END IF;
    RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION app.job_keep_paused() FROM PUBLIC;
CREATE TRIGGER job_keep_paused BEFORE INSERT OR UPDATE ON app.job
    FOR EACH ROW EXECUTE FUNCTION app.job_keep_paused();
GRANT UPDATE (paused_at, paused_by_name) ON app.job TO classguard_app;

CREATE TABLE app.service_setting (
    id boolean PRIMARY KEY DEFAULT true CHECK (id),
    maintenance boolean NOT NULL,
    maintenance_message text CHECK (length(maintenance_message) BETWEEN 1 AND 500),
    maintenance_since timestamptz,
    changed_at timestamptz,
    changed_by_name text CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1),
    CHECK (maintenance = (maintenance_since IS NOT NULL))
);

CREATE TABLE app.organization_feature_off (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    feature text NOT NULL CHECK (feature IN ('room_live', 'unwanted_software', 'reports', 'remote_actions',
        'email_alerts')),
    turned_off_at timestamptz NOT NULL,
    turned_off_by_name text NOT NULL CHECK (length(turned_off_by_name) BETWEEN 1 AND 200),
    PRIMARY KEY (organization_id, feature)
);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['service_setting', 'organization_feature_off'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''platform'')'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''platform'')', t || '_platform', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
    END LOOP;
END $$;
GRANT SELECT ON app.service_setting TO classguard_app;
GRANT UPDATE (maintenance, maintenance_message, maintenance_since, changed_at, changed_by_name, revision)
    ON app.service_setting TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.organization_feature_off TO classguard_app;

-- The forced row rules also bind the owner: the single row is added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.service_setting (maintenance, revision) VALUES (false, 1);

DO $$
DECLARE
    changed integer;
BEGIN
    UPDATE app.structure_version SET version = 50 WHERE version = 49;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
