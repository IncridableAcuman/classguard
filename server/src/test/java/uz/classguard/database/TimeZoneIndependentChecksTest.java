package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.support.TestDatabase;

/**
 * Table checks never depend on the session time zone (change file 0019). For {@code timestamptz}, PostgreSQL adds an
 * interval of days, months or years in the session's time zone, which the JDBC driver takes from the JVM; across a change
 * of daylight saving time "+ 90 days" is then not 90 × 24 hours, while the server writes exact durations. Such a check
 * refused valid rows (sign-in failed with the JVM in America/New_York). Lifetimes are written in hours; a device
 * credential's end is computed, not stored.
 */
class TimeZoneIndependentChecksTest {

    private static TestDatabase database;

    @BeforeAll
    static void start() {
        database = TestDatabase.dedicated("localhost");
    }

    @AfterAll
    static void stop() {
        database.close();
    }

    @Test
    void noCheckUsesCalendarIntervals() {
        String out = database.admin("classguard", """
                SELECT n.nspname || '.' || t.relname || ' ' || c.conname
                  FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid
                  JOIN pg_namespace n ON n.oid = t.relnamespace
                 WHERE c.contype = 'c' AND n.nspname IN ('app', 'audit', 'lookup')
                   AND pg_get_constraintdef(c.oid) ~ '''[^'']*(day|mon|year)[^'']*''::interval'
                 ORDER BY 1;
                """);
        assertThat(out.strip()).isEmpty();
    }

    @Test
    void ninetyDayLifetimesAreExactDurations() {
        String out = database.admin("classguard", """
                SELECT n.nspname || '.' || t.relname || ' ' || c.conname
                  FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid
                  JOIN pg_namespace n ON n.oid = t.relnamespace
                 WHERE c.conname IN ('user_known_browser_lifetime', 'operator_known_browser_lifetime')
                   AND pg_get_constraintdef(c.oid) LIKE '%''2160:00:00''::interval%'
                 ORDER BY 1;
                """);
        assertThat(out.strip().split("\n")).containsExactly(
                "app.operator_known_browser operator_known_browser_lifetime",
                "app.user_known_browser user_known_browser_lifetime");
    }

    @Test
    void apiTokenAndRoomCodeLifetimesAreExactDurations() {
        String out = database.admin("classguard", """
                SELECT n.nspname || '.' || t.relname || ' ' || c.conname
                  FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid
                  JOIN pg_namespace n ON n.oid = t.relnamespace
                 WHERE (c.conname = 'api_token_lifetime'
                        AND pg_get_constraintdef(c.oid) LIKE '%''8784:00:00''::interval%')
                    OR (c.conname = 'room_enrollment_code_lifetime'
                        AND pg_get_constraintdef(c.oid) LIKE '%''168:00:00''::interval%')
                 ORDER BY 1;
                """);
        assertThat(out.strip().split("\n")).containsExactly(
                "app.api_token api_token_lifetime",
                "app.room_enrollment_code room_enrollment_code_lifetime");
    }
}
