-- One-time setup of the ClassGuard database, M1 part 3 (DATABASE_ARCHITECTURE.md §3.3; part 3 package
-- §B4.3, §C4). Runs as the administrator inside the container, in the database classguard:
--   database/scripts/setup.sh
-- It can run again: every statement leaves the same state.
-- No password is set here: passwords are set separately as SCRAM verifiers (P3-6 P-A, setup.sh).
--
-- Only the two roles of the approved core of ADR-005 (§2.2) are made: the application account and the
-- migration account. The migration account stays NOLOGIN until part 4 (P3-11). D-98 is decided as
-- variant B, phased (D-121): the other roles of variant B (partition owner, partition maintenance, function
-- owner, retention, operator command) are made only in the part that first needs them, by its own reviewed
-- setup step with its own tests; none is made in advance.

\set ON_ERROR_STOP on

DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_app') THEN
        CREATE ROLE classguard_app LOGIN;
    END IF;
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_migration') THEN
        CREATE ROLE classguard_migration NOLOGIN;
    END IF;
END
$$;

-- Application account: no attribute beyond LOGIN, no membership, owns nothing.
ALTER ROLE classguard_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS
    CONNECTION LIMIT 10;
-- Limits above the server's own limit of 10 s (§B13), so that a lost transaction always ends.
ALTER ROLE classguard_app SET statement_timeout = '15s';
ALTER ROLE classguard_app SET lock_timeout = '5s';
ALTER ROLE classguard_app SET idle_in_transaction_session_timeout = '15s';
ALTER ROLE classguard_app SET transaction_timeout = '15s';

-- Migration account: made, not usable before part 4.
ALTER ROLE classguard_migration NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS;

-- No membership of a product role in any role (predefined roles included), §C4.
DO $$
DECLARE m record;
BEGIN
    FOR m IN SELECT r.rolname AS member, g.rolname AS grp
               FROM pg_catalog.pg_auth_members a
               JOIN pg_catalog.pg_roles r ON r.oid = a.member
               JOIN pg_catalog.pg_roles g ON g.oid = a.roleid
              WHERE r.rolname IN ('classguard_app', 'classguard_migration')
    LOOP
        EXECUTE format('REVOKE %I FROM %I', m.grp, m.member);
    END LOOP;
END
$$;

-- PUBLIC: no connection, no temporary tables in this database; no use of the schema public (§B4.3).
DO $$
BEGIN
    EXECUTE format('REVOKE ALL ON DATABASE %I FROM PUBLIC', current_database());
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO classguard_app', current_database());
    EXECUTE format('ALTER DATABASE %I OWNER TO postgres', current_database());
END
$$;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
ALTER SCHEMA public OWNER TO pg_database_owner;
