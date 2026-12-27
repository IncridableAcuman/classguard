package uz.classguard.identity.internal.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.Work;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * The storage state as the server runs it ({@link StorageState#started}): found by the load test of map 21.11, where
 * a full connection pool started the state and nothing ever ended it, so every sign-in got 503 until a restart.
 */
class StorageStateTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;

    /** The real storage, counting platform calls and failing them on request. */
    private static final class Watched implements Storage {
        final Storage real;
        final AtomicInteger platformCalls = new AtomicInteger();
        final AtomicBoolean failing = new AtomicBoolean();

        Watched(Storage real) {
            this.real = real;
        }

        @Override
        public <T> T inOrganization(OrganizationId organization, Access access, Work<T> work) {
            return real.inOrganization(organization, access, work);
        }

        @Override
        public <T> T inPlatform(Access access, Work<T> work) {
            platformCalls.incrementAndGet();
            if (failing.get()) {
                throw new StorageException.Timeout(null);
            }
            return real.inPlatform(access, work);
        }
    }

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

    private static long records(String action) {
        return Long.parseLong(database.admin("classguard",
                "SELECT count(*) FROM audit.platform_record WHERE action = '" + action + "';").strip());
    }

    @Test
    void requestsNeverOpenAConnectionForTheCheck() {
        Watched storage = new Watched(testStorage.storage());
        try (StorageState state = StorageState.started(storage, TestAuditLogs.real(), Clock.systemUTC())) {
            int afterStart = storage.platformCalls.get();
            for (int i = 0; i < 100; i++) {
                assertThat(state.active()).isFalse();
                state.refuseOrdinaryChange();
            }
            assertThat(storage.platformCalls.get()).as("no second connection inside a caller's transaction")
                    .isEqualTo(afterStart);
        }
    }

    @Test
    void aFailedCheckDoesNotStartTheState() {
        Watched storage = new Watched(testStorage.storage());
        try (StorageState state = StorageState.started(storage, TestAuditLogs.real(), Clock.systemUTC())) {
            storage.failing.set(true);
            state.watch();
            assertThat(state.active()).as("a timeout is no finding about the audit parts").isFalse();
        }
    }

    @Test
    void theStateEndsByItself() {
        Watched storage = new Watched(testStorage.storage());
        long ended = records("storage.state_ended");
        try (StorageState state = StorageState.started(storage, TestAuditLogs.real(), Clock.systemUTC())) {
            state.start(); // for example a storage failure in the sign-in path (FR-IAM-001/8)
            assertThat(state.active()).isTrue();
            storage.failing.set(true);
            state.watch();
            assertThat(state.active()).as("no end while the end record cannot be stored").isTrue();
            storage.failing.set(false);
            state.watch();
            assertThat(state.active()).as("return to N by itself").isFalse();
            assertThat(records("storage.state_ended")).isEqualTo(ended + 1);
        }
    }
}
