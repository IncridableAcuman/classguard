package uz.classguard.platform.internal.telemetry;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.RefusedRequests.Kind;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.Work;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** NFR-OBS-004, D-70, D-76, D-135: hourly records of refused requests in their own table with a bounded quota. */
class HourlyRefusalsTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    @BeforeEach
    void empty() {
        sql("TRUNCATE app.telemetry_hour;");
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    /** A clock that the test moves. */
    private static final class Moving extends Clock {
        Instant now;

        Moving(Instant now) {
            this.now = now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void writesOneRowPerFinishedHourAndKindWithoutAnythingElse() {
        Instant hour = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofHours(3));
        Moving clock = new Moving(hour.plusSeconds(60));
        HourlyRefusals refusals = new HourlyRefusals(testStorage.storage(), clock);
        for (int i = 0; i < 1_000; i++) {
            refusals.count(Kind.OVERLOADED);
        }
        refusals.count(Kind.STORAGE);
        assertThat(refusals.writeFinishedHours()).as("the running hour is not written").isZero();

        clock.now = hour.plus(Duration.ofMinutes(61));
        refusals.count(Kind.OVERLOADED);
        assertThat(refusals.writeFinishedHours()).isEqualTo(2);
        assertThat(sql("SELECT kind, count, hour_end - hour_start FROM app.telemetry_hour ORDER BY kind;"))
                .isEqualTo("overloaded|1000|01:00:00\nstorage|1|01:00:00");
        assertThat(refusals.pending(Kind.OVERLOADED)).as("the new hour stays in memory").isEqualTo(1);
    }

    @Test
    void keepsAtMostTheQuotaAndNothingOlderThan90Days() {
        sql("INSERT INTO app.telemetry_hour (kind, hour_start, hour_end, count)"
                + " SELECT 'storage', h, h + interval '1 hour', 1 FROM generate_series("
                + " date_trunc('hour', now()) - interval '100 days', date_trunc('hour', now()) - interval '2 hours',"
                + " interval '1 hour') h;");
        Instant hour = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofHours(1));
        Moving clock = new Moving(hour.plusSeconds(1));
        HourlyRefusals refusals = new HourlyRefusals(testStorage.storage(), clock);
        refusals.count(Kind.STORAGE);
        clock.now = hour.plus(Duration.ofMinutes(61));
        refusals.writeFinishedHours();

        assertThat(sql("SELECT count(*) <= " + HourlyRefusals.MAX_ROWS
                + ", min(hour_start) >= now() - interval '90 days 1 hour', max(count)"
                + " FROM app.telemetry_hour WHERE kind = 'storage';")).isEqualTo("t|t|1");
    }

    /** D-70: a failed store blocks nothing and loses nothing; the counts are written with the next try. */
    @Test
    void aFailedWriteKeepsTheCountsInMemory() {
        Instant hour = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofHours(2));
        Moving clock = new Moving(hour.plusSeconds(1));
        boolean[] fail = {true};
        Storage real = testStorage.storage();
        Storage flaky = new Storage() {
            @Override
            public <T> T inPlatform(Access access, Work<T> work) {
                if (fail[0]) {
                    throw new StorageException.StorageFull("53100");
                }
                return real.inPlatform(access, work);
            }

            @Override
            public <T> T inOrganization(uz.classguard.platform.api.OrganizationId organization, Access access,
                    Work<T> work) {
                return real.inOrganization(organization, access, work);
            }
        };
        HourlyRefusals refusals = new HourlyRefusals(flaky, clock);
        refusals.count(Kind.STORAGE);
        refusals.count(Kind.STORAGE);
        clock.now = hour.plus(Duration.ofMinutes(61));
        assertThat(refusals.writeFinishedHours()).isZero();
        refusals.count(Kind.STORAGE);
        assertThat(refusals.pending(Kind.STORAGE)).isEqualTo(3);

        fail[0] = false;
        clock.now = hour.plus(Duration.ofMinutes(121));
        assertThat(refusals.writeFinishedHours()).isEqualTo(2);
        assertThat(sql("SELECT sum(count) FROM app.telemetry_hour;")).isEqualTo("3");
        assertThat(refusals.pending(Kind.STORAGE)).isZero();
    }
}
