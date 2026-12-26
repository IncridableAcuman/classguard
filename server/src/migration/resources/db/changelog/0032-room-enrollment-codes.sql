--liquibase formatted sql

--changeset classguard:0032-room-enrollment-codes splitStatements:false
--comment: Classroom track C-7 (D-176, SRS FR-DEV-001 alternative flow and criterion 4): a room enrollment code is made for one room and can be used up to max_uses times (1 to 500, default 50) within 7 days; it is stored only as the SHA-256 hex of its value (160 random bits), can be cancelled, and every device enrolled with it lands in that room. Each use is one row of room_enrollment_code_use (one device enrolls once; a repeat with the same key within 24 hours gets the same device, FR-DEV-002/4). Codes and their uses go with their room (ON DELETE CASCADE), as the room's other rows do. One early lookup by the hash, like enrollment tokens (0018); state, end and count are read again under a row lock.
CREATE TABLE app.room_enrollment_code (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    room_id uuid NOT NULL,
    code_hash text NOT NULL UNIQUE CHECK (code_hash ~ '^[0-9a-f]{64}$'),
    label text CHECK (length(label) BETWEEN 1 AND 100 AND label = btrim(label) AND label !~ '[[:cntrl:]]'),
    state text NOT NULL CHECK (state IN ('open', 'cancelled')),
    max_uses integer NOT NULL CHECK (max_uses BETWEEN 1 AND 500),
    use_count integer NOT NULL DEFAULT 0 CHECK (use_count >= 0 AND use_count <= max_uses),
    created_at timestamptz NOT NULL,
    created_by uuid NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    expires_at timestamptz NOT NULL,
    cancelled_at timestamptz CHECK (cancelled_at >= created_at),
    cancelled_by_name text CHECK (length(cancelled_by_name) BETWEEN 1 AND 200),
    last_used_at timestamptz CHECK (last_used_at >= created_at AND last_used_at < expires_at),
    PRIMARY KEY (organization_id, id),
    FOREIGN KEY (organization_id, room_id) REFERENCES app.room (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, created_by) REFERENCES app.user_account (organization_id, id),
    CHECK (expires_at = created_at + interval '7 days'),
    CHECK ((state = 'cancelled') = (cancelled_at IS NOT NULL)),
    CHECK ((cancelled_at IS NULL) = (cancelled_by_name IS NULL)),
    CHECK ((use_count = 0) = (last_used_at IS NULL))
);
CREATE INDEX room_enrollment_code_room ON app.room_enrollment_code (organization_id, room_id, created_at DESC, id DESC);
CREATE INDEX room_enrollment_code_open ON app.room_enrollment_code (organization_id, expires_at) WHERE state = 'open';

CREATE TABLE app.room_enrollment_code_use (
    organization_id uuid NOT NULL,
    device_id uuid NOT NULL,
    code_id uuid NOT NULL,
    used_at timestamptz NOT NULL,
    PRIMARY KEY (organization_id, device_id),
    FOREIGN KEY (organization_id, code_id) REFERENCES app.room_enrollment_code (organization_id, id) ON DELETE CASCADE,
    FOREIGN KEY (organization_id, device_id) REFERENCES app.device (organization_id, id)
);
CREATE INDEX room_enrollment_code_use_code ON app.room_enrollment_code_use (organization_id, code_id, used_at);

DO $$
DECLARE t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['room_enrollment_code', 'room_enrollment_code_use'] LOOP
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
-- No DELETE: codes and uses leave only with their room (cascade). A use is never changed.
GRANT SELECT, INSERT ON app.room_enrollment_code TO classguard_app;
GRANT UPDATE (state, cancelled_at, cancelled_by_name, use_count, last_used_at) ON app.room_enrollment_code
    TO classguard_app;
GRANT SELECT, INSERT ON app.room_enrollment_code_use TO classguard_app;

GRANT SELECT (organization_id, id, code_hash) ON app.room_enrollment_code TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.room_enrollment_code(code_hash text)
    RETURNS TABLE (organization_id uuid, code_id uuid)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT c.organization_id, c.id
      FROM app.room_enrollment_code c
     WHERE c.code_hash = room_enrollment_code.code_hash
$$;

REVOKE ALL ON FUNCTION lookup.room_enrollment_code(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.room_enrollment_code(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 32 WHERE version = 31;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
