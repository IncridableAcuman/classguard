package uz.classguard.identity.internal.reset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/**
 * FR-IAM-009 without a database: own and foreign accounts, a newer reset replaces the older one, the link is
 * refused after use, end and replacement, sessions and known browsers end, state and factor are kept, no link in a
 * record, storage state, and the normal program completes no reset without the factor step (B-8). The SQL was checked
 * against PostgreSQL; the Docker database tests are deferred.
 */
class PasswordResetsTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final String PASSWORD = "Tashkent-river-42";

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private ResetFactorCheck.Outcome factorOutcome = ResetFactorCheck.Outcome.VERIFIED;
    private boolean storageStateActive;
    private final OrganizationId organization = new OrganizationId(UUID.randomUUID());
    private final ConsolePrincipal owner = new ConsolePrincipal(organization, UUID.randomUUID(), "Owner One",
            UUID.randomUUID(), Permissions.of("owner"), NOW.plusSeconds(600), NOW);
    private final UUID target = UUID.randomUUID();
    private final UUID resetId = UUID.randomUUID();
    private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private PasswordResets resets() {
        return new PasswordResets(storage, audit, new PasswordHashing(), new PasswordGate(2, Duration.ofSeconds(2), 4),
                (s, o, u, c) -> factorOutcome, () -> storageStateActive, clock);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void storageRunsTheWork() {
        when(storage.inOrganization(any(), any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(2))
                .run(session));
        when(storage.inPlatform(any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(1)).run(session));
    }

    private static Row row(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return new Row(values);
    }

    // ------------------------------------------------------------------ start

    @Test
    void theOwnerGivesANewOneTimePasswordThatEndsSessionsAndIsRecordedWithoutIt() {
        when(session.queryOne(contains("FROM app.user_account"), eq(target)))
                .thenReturn(Optional.of(row("id", target, "email", "t@x.org")));
        when(session.update(contains("SET state = 'replaced'"), any(Object[].class))).thenReturn(1);
        when(session.update(contains("UPDATE app.user_session"), any(Object[].class))).thenReturn(2);

        PasswordResets.Start result = resets().start(owner, target, "Forgot it", "req-1", "10.0.0.1");

        assertThat(result).isInstanceOf(PasswordResets.Start.Started.class);
        PasswordResets.Start.Started started = (PasswordResets.Start.Started) result;
        String temporary = started.temporaryPassword();
        assertThat(temporary).matches("[a-km-zA-HJ-NP-Z2-9]{4}(-[a-km-zA-HJ-NP-Z2-9]{4}){3}");
        assertThat(started.toString()).doesNotContain(temporary);
        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        verify(session).update(contains("password_change_required = true"), values.capture());
        String hash = (String) values.getValue()[0];
        assertThat(new PasswordHashing().matches(temporary, hash)).isTrue();
        // FR-IAM-009/4: the time of the reset is kept for a later factor reset.
        assertThat(values.getValue()[1]).isEqualTo(NOW);
        assertThat(values.getValue()[2]).isEqualTo(target);
        verify(session).update(contains("SET state = 'replaced'"), eq(NOW), eq(target));
        verify(session).update(contains("UPDATE app.user_session"), eq(NOW), eq(target));
        verify(session).update(contains("UPDATE app.user_known_browser"), eq(NOW), eq(target));
        verify(session, never()).update(contains("INSERT INTO app.password_reset"), any(Object[].class));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.password_reset");
        assertThat(record.getValue().targetId()).isEqualTo(target);
        assertThat(record.getValue().details()).containsEntry("reason", "Forgot it")
                .containsEntry("sessions_ended", "2").containsEntry("links_ended", "1");
        assertThat(record.getValue().toString() + record.getValue().details())
                .doesNotContain(temporary).doesNotContain(hash);
    }

    @Test
    void theOwnAccountIs409AndAForeignOrUnknownAccount404() {
        assertThat(resets().start(owner, owner.actor(), "x", "r", null))
                .isInstanceOf(PasswordResets.Start.OwnAccount.class);
        verifyNoInteractions(storage);
        // The row rules hide a user of another organization: the lookup in the own context finds nothing.
        when(session.queryOne(contains("FROM app.user_account"), eq(target))).thenReturn(Optional.empty());
        assertThat(resets().start(owner, target, "x", "r", null)).isInstanceOf(PasswordResets.Start.NotFound.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void onlyAnOwnerWithAReasonMayStart() {
        ConsolePrincipal admin = new ConsolePrincipal(organization, UUID.randomUUID(), "IT", UUID.randomUUID(),
                Permissions.of("it_administrator"), NOW.plusSeconds(600), NOW);
        assertThatThrownBy(() -> resets().start(admin, target, "x", "r", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> resets().start(owner, target, " ", "r", null)).isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> resets().start(owner, target, "a\u0000b", "r", null))
                .isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> resets().start(owner, target, "x".repeat(501), "r", null))
                .isInstanceOf(InvalidInput.class);
        verifyNoInteractions(storage);
    }

    // ------------------------------------------------------------- completion

    private ResetToken openReset(String state, Instant expiresAt) {
        ResetToken token = ResetToken.random();
        when(session.queryOne(contains("lookup.password_reset"), eq(token.hash()))).thenReturn(Optional.of(
                row("organization_id", organization.value(), "reset_id", resetId, "state", state,
                        "expires_at", expiresAt)));
        when(session.queryOne(contains("FROM app.password_reset"), eq(resetId))).thenReturn(Optional.of(
                row("user_id", target, "state", state, "expires_at", expiresAt)));
        when(session.queryOne(contains("FROM app.user_account"), eq(target)))
                .thenReturn(Optional.of(row("name", "Target", "email", "t@x.org")));
        when(session.update(contains("UPDATE app.user_account"), any(Object[].class))).thenReturn(1);
        when(session.update(contains("SET state = 'completed'"), any(Object[].class))).thenReturn(1);
        when(session.update(contains("UPDATE app.user_session"), any(Object[].class))).thenReturn(2);
        when(session.update(contains("UPDATE app.user_known_browser"), any(Object[].class))).thenReturn(1);
        return token;
    }

    @Test
    void completionSetsThePasswordEndsSessionsAndKnownBrowsersAndKeepsStateAndFactor() {
        ResetToken token = openReset("open", NOW.plusSeconds(600));

        assertThat(resets().complete(token.reveal(), PASSWORD, "123456", "req-2", null))
                .isInstanceOf(PasswordResets.Completion.Completed.class);

        verify(session).update(contains("UPDATE app.user_account SET password_hash = ?, revision = revision + 1"),
                argThat(h -> h instanceof String s && s.startsWith("$argon2id$")), eq(target));
        verify(session).update(contains("SET state = 'completed'"), eq(NOW), eq(resetId));
        verify(session).update(contains("UPDATE app.user_session"), eq(NOW), eq("password_reset"), eq(target));
        verify(session).update(contains("UPDATE app.user_known_browser"), eq(NOW), eq("password_reset"),
                eq(target));
        // Criterion 3: no state, factor or role is touched.
        verify(session, never()).update(contains("state ="), argThat(a -> "active".equals(a)));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.password_reset_completed");
        assertThat(record.getValue().details()).containsEntry("sessions_ended", "2")
                .containsEntry("known_browsers_ended", "1").containsEntry("end_reason", "password_reset");
        assertThat(record.getValue().toString() + record.getValue().details()).doesNotContain(token.reveal())
                .doesNotContain(token.hash()).doesNotContain(PASSWORD);
    }

    /** Criterion 1: after use, after a newer reset, after 1 hour, and for unknown or malformed links: one answer. */
    @Test
    void usedReplacedExpiredUnknownAndMalformedLinksGetTheSameRefusal() {
        for (String state : new String[] {"completed", "replaced"}) {
            ResetToken token = openReset(state, NOW.plusSeconds(600));
            assertThat(resets().complete(token.reveal(), PASSWORD, "1", "r", null))
                    .isInstanceOf(PasswordResets.Completion.LinkRefused.class);
        }
        ResetToken expired = openReset("open", NOW);
        assertThat(resets().complete(expired.reveal(), PASSWORD, "1", "r", null))
                .isInstanceOf(PasswordResets.Completion.LinkRefused.class);
        when(session.queryOne(contains("lookup.password_reset"), anyString())).thenReturn(Optional.empty());
        assertThat(resets().complete(ResetToken.random().reveal(), PASSWORD, "1", "r", null))
                .isInstanceOf(PasswordResets.Completion.LinkRefused.class);
        assertThat(resets().complete("short", PASSWORD, "1", "r", null))
                .isInstanceOf(PasswordResets.Completion.LinkRefused.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    /** A second request with the same link finds the reset completed under the row lock. */
    @Test
    void aLinkUsedInParallelIsRefusedUnderTheLock() {
        ResetToken token = openReset("open", NOW.plusSeconds(600));
        when(session.queryOne(contains("FROM app.password_reset"), eq(resetId))).thenReturn(Optional.of(
                row("user_id", target, "state", "completed", "expires_at", NOW.plusSeconds(600))));
        assertThat(resets().complete(token.reveal(), PASSWORD, "1", "r", null))
                .isInstanceOf(PasswordResets.Completion.LinkRefused.class);
        verify(session, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void theNormalProgramCompletesNoResetWithoutTheFactorStep() {
        ResetToken token = openReset("open", NOW.plusSeconds(600));
        factorOutcome = ResetFactorCheck.Outcome.NOT_AVAILABLE;
        assertThat(resets().complete(token.reveal(), PASSWORD, "123456", "r", null))
                .isInstanceOf(PasswordResets.Completion.FactorNotAvailable.class);
        factorOutcome = ResetFactorCheck.Outcome.REFUSED;
        assertThat(resets().complete(token.reveal(), PASSWORD, "123456", "r", null))
                .isInstanceOf(PasswordResets.Completion.FactorRefused.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
        assertThat(new ResetFactorCheck.FactorNotAvailable().check(session, organization, target, "1"))
                .isEqualTo(ResetFactorCheck.Outcome.NOT_AVAILABLE);
    }

    @Test
    void aWeakPasswordOrAnOverlongCodeIs422BeforeTheLink() {
        assertThatThrownBy(() -> resets().complete(ResetToken.random().reveal(), "short", "1", "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("newPassword");
        // D-181: the code may be missing (no factor yet); the check refuses a missing code of a confirmed factor.
        assertThatThrownBy(() -> resets().complete(ResetToken.random().reveal(), PASSWORD, "1".repeat(65), "r",
                null)).isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("factorCode");
        verifyNoInteractions(storage);
    }

    @Test
    void bothStepsGet503InTheStorageState() {
        storageStateActive = true;
        assertThatThrownBy(() -> resets().start(owner, target, "x", "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        assertThatThrownBy(() -> resets().complete(ResetToken.random().reveal(), PASSWORD, "1", "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        verifyNoInteractions(storage, audit);
    }
}
