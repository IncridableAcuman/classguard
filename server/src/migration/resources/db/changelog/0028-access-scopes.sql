--liquibase formatted sql

--changeset classguard:0028-access-scopes splitStatements:false
--comment: Map section 2 (D-185 to D-188): custom roles of an organization, and the reach of a user or an invitation limited to branches and rooms. A user with scope 'organization' reaches the whole organization; with scope 'limited' only the listed branches (every room of the branch, also rooms made later) and rooms. A deleted branch or room removes its scope rows, but the scope stays 'limited', so a user never gains reach by a deletion. An owner always has the whole organization.
CREATE TABLE app.custom_role (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    name text NOT NULL CHECK (length(name) BETWEEN 1 AND 60 AND name !~ '[[:cntrl:]]' AND name = btrim(name)),
    permissions text[] NOT NULL CHECK (cardinality(permissions) BETWEEN 1 AND 9 AND array_position(permissions, NULL) IS NULL
        AND permissions <@ ARRAY['user.manage', 'audit.read', 'device.read', 'device.enroll', 'device.manage',
                                 'group.manage', 'policy.read', 'policy.manage', 'data.export']::text[]),
    created_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    PRIMARY KEY (organization_id, id)
);
CREATE UNIQUE INDEX custom_role_name ON app.custom_role (organization_id, lower(name));

ALTER TABLE app.user_account DROP CONSTRAINT user_account_role_check;
ALTER TABLE app.user_account ADD COLUMN custom_role_id uuid;
ALTER TABLE app.user_account ADD COLUMN scope text NOT NULL DEFAULT 'organization';
ALTER TABLE app.user_account ADD CONSTRAINT user_account_role_check
    CHECK (role IN ('owner', 'it_administrator', 'read_only', 'custom'));
ALTER TABLE app.user_account ADD CONSTRAINT user_account_custom_role_check
    CHECK ((role = 'custom') = (custom_role_id IS NOT NULL));
ALTER TABLE app.user_account ADD CONSTRAINT user_account_scope_check
    CHECK (scope IN ('organization', 'limited') AND (role <> 'owner' OR scope = 'organization'));
ALTER TABLE app.user_account ADD CONSTRAINT user_account_custom_role_fk
    FOREIGN KEY (organization_id, custom_role_id) REFERENCES app.custom_role (organization_id, id);
CREATE INDEX user_account_custom_role ON app.user_account (organization_id, custom_role_id)
    WHERE custom_role_id IS NOT NULL;

-- No reference to custom_role: an accepted or cancelled invitation must not keep a role from being deleted; the role
-- is checked again when the link is accepted.
ALTER TABLE app.invitation DROP CONSTRAINT invitation_role_check;
ALTER TABLE app.invitation ADD COLUMN custom_role_id uuid;
ALTER TABLE app.invitation ADD COLUMN scope text NOT NULL DEFAULT 'organization';
ALTER TABLE app.invitation ADD CONSTRAINT invitation_role_check
    CHECK (role IN ('owner', 'it_administrator', 'read_only', 'custom'));
ALTER TABLE app.invitation ADD CONSTRAINT invitation_custom_role_check
    CHECK ((role = 'custom') = (custom_role_id IS NOT NULL));
ALTER TABLE app.invitation ADD CONSTRAINT invitation_scope_check
    CHECK (scope IN ('organization', 'limited') AND (role <> 'owner' OR scope = 'organization'));

CREATE TABLE app.user_scope (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    branch_id uuid,
    room_id uuid,
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, user_id) REFERENCES app.user_account (organization_id, id),
    FOREIGN KEY (organization_id, branch_id) REFERENCES app.branch (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE,
    CHECK ((branch_id IS NULL) <> (room_id IS NULL))
);
CREATE UNIQUE INDEX user_scope_branch ON app.user_scope (organization_id, user_id, branch_id) WHERE branch_id IS NOT NULL;
CREATE UNIQUE INDEX user_scope_room ON app.user_scope (organization_id, user_id, room_id) WHERE room_id IS NOT NULL;
CREATE INDEX user_scope_branch_ref ON app.user_scope (organization_id, branch_id) WHERE branch_id IS NOT NULL;
CREATE INDEX user_scope_room_ref ON app.user_scope (organization_id, room_id) WHERE room_id IS NOT NULL;

CREATE TABLE app.invitation_scope (
    organization_id uuid NOT NULL,
    id uuid NOT NULL,
    invitation_id uuid NOT NULL,
    branch_id uuid,
    room_id uuid,
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, invitation_id) REFERENCES app.invitation (organization_id, id),
    FOREIGN KEY (organization_id, branch_id) REFERENCES app.branch (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE,
    CHECK ((branch_id IS NULL) <> (room_id IS NULL))
);
CREATE INDEX invitation_scope_invitation ON app.invitation_scope (organization_id, invitation_id);
CREATE INDEX invitation_scope_branch_ref ON app.invitation_scope (organization_id, branch_id) WHERE branch_id IS NOT NULL;
CREATE INDEX invitation_scope_room_ref ON app.invitation_scope (organization_id, room_id) WHERE room_id IS NOT NULL;

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['custom_role', 'user_scope', 'invitation_scope'] LOOP
        EXECUTE format('ALTER TABLE app.%I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE app.%I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY %I ON app.%I'
            || ' USING (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)'
            || ' WITH CHECK (current_setting(''classguard.context'', true) = ''organization'''
            || ' AND organization_id = nullif(current_setting(''classguard.organization_id'', true), '''')::uuid)',
            t || '_own', t);
        EXECUTE format('REVOKE ALL ON app.%I FROM PUBLIC', t);
    END LOOP;
END $$;

-- The rooms a limited user reaches: rooms named directly and every room of a named branch (inheritance). The view
-- runs with the rights and row rules of the caller.
CREATE VIEW app.user_room_scope WITH (security_invoker = true) AS
    SELECT s.organization_id, s.user_id, s.room_id
      FROM app.user_scope s WHERE s.room_id IS NOT NULL
    UNION
    SELECT s.organization_id, s.user_id, r.id AS room_id
      FROM app.user_scope s
      JOIN app.room r ON r.organization_id = s.organization_id AND r.branch_id = s.branch_id
     WHERE s.branch_id IS NOT NULL;
REVOKE ALL ON app.user_room_scope FROM PUBLIC;

GRANT SELECT, INSERT, DELETE ON app.custom_role TO classguard_app;
GRANT UPDATE (name, permissions, revision) ON app.custom_role TO classguard_app;
GRANT UPDATE (custom_role_id, scope) ON app.user_account TO classguard_app;
GRANT SELECT, INSERT, DELETE ON app.user_scope TO classguard_app;
GRANT SELECT, INSERT ON app.invitation_scope TO classguard_app;
GRANT SELECT ON app.user_room_scope TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 28 WHERE version = 27;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
