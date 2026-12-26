package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/** Address-limited attempts gathered in memory (D-160 Q7): no database work per attempt, nothing lost on failure. */
class LimitedAttemptsTest {

    private final Storage storage = mock(Storage.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final StorageSession platform = mock(StorageSession.class);

    @SuppressWarnings("unchecked")
    private void platformRuns() {
        doAnswer(i -> ((Work<Object>) i.getArgument(1)).run(platform)).when(storage).inPlatform(any(), any());
    }

    @Test
    void countingTouchesNoStorageAndOneWriteCarriesTheNumber() {
        platformRuns();
        LimitedAttempts attempts = LimitedAttempts.manual(storage, audit);
        for (int i = 0; i < 1000; i++) {
            attempts.count();
        }
        verifyNoInteractions(storage, audit);

        assertThat(attempts.write()).isEqualTo(1000);
        verify(audit).count(platform, CountedKind.ENROLLMENT_REFUSED, null, 1000);
        verify(audit, never()).count(platform, CountedKind.ENROLLMENT_REFUSED, null);
    }

    @Test
    void aFailedWriteKeepsTheNumberForTheNextTry() {
        doThrow(new StorageException.Unavailable("08006")).when(storage).inPlatform(any(), any());
        LimitedAttempts attempts = LimitedAttempts.manual(storage, audit);
        attempts.count();
        attempts.count();

        assertThat(attempts.write()).isZero();
        assertThat(attempts.pending()).isEqualTo(2);

        org.mockito.Mockito.reset(storage);
        platformRuns();
        attempts.count();
        assertThat(attempts.write()).isEqualTo(3);
        verify(audit).count(platform, CountedKind.ENROLLMENT_REFUSED, null, 3);
    }

    @Test
    void writtenAtOnceEveryAttemptIsASingleCount() {
        platformRuns();
        LimitedAttempts attempts = LimitedAttempts.atOnce(storage, audit);
        attempts.count();
        verify(audit).count(platform, CountedKind.ENROLLMENT_REFUSED, null);
        assertThat(attempts.pending()).isZero();
    }
}
