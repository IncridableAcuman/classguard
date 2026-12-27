-- One-time setup of the ClassGuard database, M1 parts 3, 4, 7 and 8 (DATABASE_ARCHITECTURE.md §3.3; part 3 package
-- §B4.3, §C4). Runs as the administrator inside the container, in the database classguard:
--   database/scripts/setup.sh
-- It can run again: every statement leaves the same state.
-- No password is set here: passwords are set separately as SCRAM verifiers (P3-6 P-A, setup.sh).
--
-- Only the two roles of the approved core of ADR-005 (§2.2) are made: the application account and the
-- migration account. From part 4 the migration account can sign in (P3-11), only to apply the change files
-- through the migration program (D-94); it owns the schema app. D-98 is decided as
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
        CREATE ROLE classguard_migration LOGIN;
    END IF;
    -- Part 7 (D-72, D-92, D-121): partition owner (nobody signs in) and partition maintenance (DATABASE_ARCHITECTURE §3.1).
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_partition_owner') THEN
        CREATE ROLE classguard_partition_owner NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_partition_maintenance') THEN
        CREATE ROLE classguard_partition_maintenance LOGIN;
    END IF;
    -- Part 8 (DATABASE_ARCHITECTURE §3, §3.4): function owner of the early lookups; nobody signs in.
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_lookup_owner') THEN
        CREATE ROLE classguard_lookup_owner NOLOGIN;
    END IF;
    -- Part 8 (DATABASE_ARCHITECTURE §3): retention, a separate daily program with its own system user. In M1 it
    -- deletes only failed sign-ins; its other rights come with the parts that need them (D-121).
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_retention') THEN
        CREATE ROLE classguard_retention LOGIN;
    END IF;
    -- D-246: the operator setup command creates Platform Operator accounts with a one-time password.
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_operator_setup') THEN
        CREATE ROLE classguard_operator_setup LOGIN;
    END IF;
    -- Map section 16 (D-213): the backup program streams the log and takes base backups through replication only.
    IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'classguard_backup') THEN
        CREATE ROLE classguard_backup LOGIN REPLICATION;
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

-- Migration account (part 4): sign-in only for the migration program; no attribute beyond LOGIN. One
-- connection is used by Liquibase; two allow a second run to wait for the lock instead of failing at once.
-- A structure change never waits long for a lock held by the server, so it never blocks the server for long.
ALTER ROLE classguard_migration LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS
    CONNECTION LIMIT 2;
ALTER ROLE classguard_migration SET lock_timeout = '10s';

-- Partition owner (part 7, §3.1): owns the audit tables, their parts and the two partition functions; nothing else.
ALTER ROLE classguard_partition_owner NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS;
-- Partition maintenance (part 7, §3.1): login only for the maintenance program (own system user; its sign-in line in
-- pg_hba.conf comes with that program, part 10). Only runs the partition functions; no right on any table.
ALTER ROLE classguard_partition_maintenance LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION
    NOBYPASSRLS CONNECTION LIMIT 1;
ALTER ROLE classguard_partition_maintenance SET lock_timeout = '2s';
-- Function owner (part 8, §3.4): owns only the early lookups, may bypass row rules (that is its purpose), has only
-- the needed column rights (given by the change files) and CREATE in schema lookup. The migration account cannot
-- create a role that bypasses row rules, so the administrator creates it here.
ALTER ROLE classguard_lookup_owner NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION BYPASSRLS;
-- Retention (part 8, §3): login only for the retention program; follows the row rules like the application.
ALTER ROLE classguard_retention LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS
    CONNECTION LIMIT 1;
ALTER ROLE classguard_retention SET statement_timeout = '60s';
ALTER ROLE classguard_retention SET lock_timeout = '5s';
ALTER ROLE classguard_retention SET idle_in_transaction_session_timeout = '60s';
-- Operator setup (D-246): login only for the operator setup command, run by the server administrator; follows the row
-- rules; restrictive row rules (change file 0060) let it change only operator accounts that still have a one-time
-- password. One connection, short limits.
ALTER ROLE classguard_operator_setup LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS
    CONNECTION LIMIT 1;
ALTER ROLE classguard_operator_setup SET statement_timeout = '30s';
ALTER ROLE classguard_operator_setup SET lock_timeout = '5s';
ALTER ROLE classguard_operator_setup SET idle_in_transaction_session_timeout = '30s';
-- Backup (map section 16, D-213): replication connections only (pg_hba.conf), no right on any table, no CONNECT on
-- the database; a stream and a base backup at the same time.
ALTER ROLE classguard_backup LOGIN REPLICATION NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS
    CONNECTION LIMIT 3;

-- No membership of a product role in any role (predefined roles included), §C4. The only membership is given again
-- below: migration in the partition owner with INHERIT FALSE, SET TRUE (§3.1, D-72).
DO $$
DECLARE m record;
BEGIN
    FOR m IN SELECT r.rolname AS member, g.rolname AS grp
               FROM pg_catalog.pg_auth_members a
               JOIN pg_catalog.pg_roles r ON r.oid = a.member
               JOIN pg_catalog.pg_roles g ON g.oid = a.roleid
              WHERE r.rolname IN ('classguard_app', 'classguard_migration', 'classguard_partition_owner',
                                  'classguard_partition_maintenance', 'classguard_lookup_owner',
                                  'classguard_retention', 'classguard_backup', 'classguard_operator_setup')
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
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO classguard_migration', current_database());
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO classguard_partition_maintenance', current_database());
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO classguard_retention', current_database());
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO classguard_operator_setup', current_database());
    EXECUTE format('ALTER DATABASE %I OWNER TO postgres', current_database());
END
$$;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
ALTER SCHEMA public OWNER TO pg_database_owner;

-- Schema app (part 4, D-92 setup row phased by D-121): owned by the migration account, which creates every
-- object of the change files there. The application may only use it; its rights on each object come from the
-- change files. No right for PUBLIC.
CREATE SCHEMA IF NOT EXISTS app AUTHORIZATION classguard_migration;
ALTER SCHEMA app OWNER TO classguard_migration;
REVOKE ALL ON SCHEMA app FROM PUBLIC;
GRANT USAGE ON SCHEMA app TO classguard_app, classguard_retention, classguard_operator_setup;
-- Functions made by the migration account are not executable by PUBLIC by default (§B4.3; globally, not per
-- schema, because a global right cannot be removed per schema).
ALTER DEFAULT PRIVILEGES FOR ROLE classguard_migration REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;

-- Part 7 (D-72, D-92, D-121; DATABASE_ARCHITECTURE §3.1, §3.3): schema audit, owned by the partition owner, because
-- the owner of a schema can drop its tables. The migration account may switch to the partition owner for a change
-- file (INHERIT FALSE: it never uses those rights by itself). The partition maintenance account is never a member of
-- the partition owner. No CREATE on audit for anybody else.
CREATE SCHEMA IF NOT EXISTS audit AUTHORIZATION classguard_partition_owner;
ALTER SCHEMA audit OWNER TO classguard_partition_owner;
REVOKE ALL ON SCHEMA audit FROM PUBLIC;
GRANT USAGE ON SCHEMA audit TO classguard_app, classguard_partition_maintenance, classguard_retention,
    classguard_operator_setup;
GRANT classguard_partition_owner TO classguard_migration WITH INHERIT FALSE, SET TRUE;
ALTER DEFAULT PRIVILEGES FOR ROLE classguard_partition_owner REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;

-- Part 8 (§3.4): schema lookup for the early lookups. Owned by migration; only the function owner may create in it.
-- Migration may switch to the function owner for a change file (INHERIT FALSE); it is on the AT-107 list for that.
CREATE SCHEMA IF NOT EXISTS lookup AUTHORIZATION classguard_migration;
ALTER SCHEMA lookup OWNER TO classguard_migration;
REVOKE ALL ON SCHEMA lookup FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA lookup TO classguard_lookup_owner;
GRANT USAGE ON SCHEMA lookup TO classguard_app;
GRANT USAGE ON SCHEMA app TO classguard_lookup_owner;
GRANT classguard_lookup_owner TO classguard_migration WITH INHERIT FALSE, SET TRUE;
ALTER DEFAULT PRIVILEGES FOR ROLE classguard_lookup_owner REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;

-- Part 8 (SECURITY_ARCHITECTURE §2.2, AT-004): test mark. Owned by the administrator, so no product account can set
-- or remove it; all product accounts can only read it. The administrator sets it once with test-mark.sql, only on a
-- database for the separate test build. The normal server and the normal migration program refuse a marked database.
CREATE SCHEMA IF NOT EXISTS mark;
REVOKE ALL ON SCHEMA mark FROM PUBLIC;
CREATE TABLE IF NOT EXISTS mark.test_mark (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    set_at timestamptz NOT NULL DEFAULT now()
);
REVOKE ALL ON mark.test_mark FROM PUBLIC;
GRANT USAGE ON SCHEMA mark TO classguard_app, classguard_migration, classguard_retention, classguard_operator_setup;
GRANT SELECT ON mark.test_mark TO classguard_app, classguard_migration, classguard_retention,
    classguard_operator_setup;
