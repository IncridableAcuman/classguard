package uz.classguard.support;

/**
 * Test-only objects for part 3 (no product table exists before part 5): one organization table owned by a
 * separate NOLOGIN owner, with row rules enabled and forced. Made by the administrator; never in a product
 * database.
 */
public final class TestSchema {

    public static final String ORG_A = "00000000-0000-0000-0000-00000000000a";
    public static final String ORG_B = "00000000-0000-0000-0000-00000000000b";

    private TestSchema() {
    }

    /** Creates the schema cgt_rls once (idempotent) and clears its rows. */
    public static void prepare(TestDatabase database) {
        database.admin("classguard", """
                DO $$ BEGIN
                  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'cgt_owner') THEN
                    CREATE ROLE cgt_owner NOLOGIN;
                  END IF;
                END $$;
                CREATE SCHEMA IF NOT EXISTS cgt_rls AUTHORIZATION cgt_owner;
                GRANT USAGE ON SCHEMA cgt_rls TO classguard_app;
                SET ROLE cgt_owner;
                CREATE TABLE IF NOT EXISTS cgt_rls.notes (
                    org uuid NOT NULL,
                    id bigint NOT NULL,
                    text text NOT NULL,
                    PRIMARY KEY (org, id));
                ALTER TABLE cgt_rls.notes ENABLE ROW LEVEL SECURITY;
                ALTER TABLE cgt_rls.notes FORCE ROW LEVEL SECURITY;
                DROP POLICY IF EXISTS notes_org ON cgt_rls.notes;
                CREATE POLICY notes_org ON cgt_rls.notes
                  USING      (org = nullif(current_setting('classguard.organization_id', true), '')::uuid)
                  WITH CHECK (org = nullif(current_setting('classguard.organization_id', true), '')::uuid);
                GRANT SELECT, INSERT, UPDATE, DELETE ON cgt_rls.notes TO classguard_app;
                RESET ROLE;
                TRUNCATE cgt_rls.notes;
                """);
    }
}
