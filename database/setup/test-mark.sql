-- Marks this database for the separate test build only (SECURITY_ARCHITECTURE §2.2, AT-004). Run once by the
-- administrator after roles.sql, never on a database with real data. The normal server and the normal migration
-- program then refuse this database; the insecure-test build accepts only such a database. There is no command to
-- remove the mark: a marked database stays a test database.
INSERT INTO mark.test_mark (singleton) VALUES (true) ON CONFLICT DO NOTHING;
