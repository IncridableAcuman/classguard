--liquibase formatted sql

--changeset classguard:0019-time-zone-independent-lifetimes splitStatements:false
--comment: Lifetimes of 90 days as an exact duration (2160 hours), independent of the session time zone. For timestamptz, PostgreSQL adds an interval of days in the session's time zone (the JDBC driver sets it from the JVM), so across a change of daylight saving time "+ interval '90 days'" is 2159 or 2161 hours, while the server writes exactly 90 × 24 hours (java.time.Duration). The checks of 0005 (known browsers) and 0018 (device credentials) therefore refused valid rows in time zones with daylight saving time: sign-in and enrollment failed. Only the checks change; no row and no right changes, and every existing row satisfies the new checks (the server always wrote exact durations).

-- FR-AGENT-004: a credential ends exactly 90 days after its start.
ALTER TABLE app.device_credential DROP CONSTRAINT device_credential_lifetime;
ALTER TABLE app.device_credential ADD CONSTRAINT device_credential_lifetime
    CHECK (expires_at = started_at + interval '2160 hours');

-- Known browsers (0005): at most 90 days.
ALTER TABLE app.user_known_browser DROP CONSTRAINT user_known_browser_check;
ALTER TABLE app.user_known_browser ADD CONSTRAINT user_known_browser_lifetime
    CHECK (expires_at > started_at AND expires_at <= started_at + interval '2160 hours');
ALTER TABLE app.operator_known_browser DROP CONSTRAINT operator_known_browser_check;
ALTER TABLE app.operator_known_browser ADD CONSTRAINT operator_known_browser_lifetime
    CHECK (expires_at > started_at AND expires_at <= started_at + interval '2160 hours');

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 19 WHERE version = 18;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
