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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
 * Own password change (SRS §6.1 PUT /api/v1/me/password, FR-IAM-004/3, FR-IAM-003/6) without a database. The SQL
 * was checked against PostgreSQL; the Docker database tests are deferred.
 */
class PasswordChangeTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final PasswordHashing HASHING = new PasswordHashing();
    private static final String OLD = "Old-password-of-Samarkand";
    private static final String NEW = "New-password-of-Bukhara";
    private static final String OLD_HASH = HASHING.hash(OLD);

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private boolean storageStateActive;
    private final PasswordChange change = new PasswordChange(storage, audit, HASHING,
            new PasswordGate(2, Duration.ofSeconds(2), 4), () -> storageStateActive, Clock.fixed(NOW, ZoneOffset.UTC));
    private final OrganizationId organization = new OrganizationId(UUID.randomUUID());
    private final ConsolePrincipal user = new ConsolePrincipal(organization, UUID.randomUUID(), "Read Only",
            UUID.randomUUID(), Permissions.of("read_only"), NOW.plusSeconds(600), NOW);
    private final ConsolePrincipal operator = new ConsolePrincipal(null, UUID.randomUUID(), "Op", UUID.randomUUID(),
            Set.of("org.manage"), NOW.plusSeconds(600), NOW);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void storageRunsTheWork() {
        when(storage.inOrganization(any(), any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(2))
                .run(session));
        when(storage.inPlatform(any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(1)).run(session));
    }

    private void stored(String table, String hash) {
        when(session.queryOne(contains("FROM " + table), any())).thenReturn(Optional.of(
                new Row(Map.of("password_hash", hash))));
        when(session.update(contains("UPDATE " + table), any(Object[].class))).thenReturn(1);
    }

    @Test
    void aUserChangesThePasswordAndEverySessionAndKnownBrowserEnds() {
        stored("app.user_account", OLD_HASH);
        when(session.update(contains("UPDATE app.user_session"), any(Object[].class))).thenReturn(2);

        assertThat(change.change(user, OLD, NEW, "req-1", "10.0.0.1"))
                .isEqualTo(new PasswordChange.Result.Changed(2));

        verify(session).queryOne(contains("FROM app.user_account WHERE id = ? FOR UPDATE"), eq(user.actor()));
        verify(session).update(contains("UPDATE app.user_account SET password_hash = ?"),
                argThat(h -> h instanceof String s && HASHING.matches(NEW, s)), eq(user.actor()));
        verify(session).update(contains("UPDATE app.user_session"), eq(NOW), eq("password_changed"), eq(user.actor()));
        verify(session).update(contains("UPDATE app.user_known_browser"), eq(NOW), eq("password_changed"),
                eq(user.actor()));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.password_changed");
        assertThat(record.getValue().details()).containsEntry("sessions_ended", "2");
        assertThat(record.getValue().toString() + record.getValue().details()).doesNotContain(OLD)
                .doesNotContain(NEW).doesNotContain("$argon2id$");
    }

    // ------------------------------------------------------------------ first own password (PO 2026-12-26)

    private void oneTimePassword(boolean required) {
        Map<String, Object> values = new java.util.HashMap<>();
        values.put("password_hash", OLD_HASH);
        values.put("password_change_required", required);
        when(session.queryOne(contains("password_change_required FROM app.user_account"), eq(user.actor())))
                .thenReturn(Optional.of(new Row(values)));
        when(session.queryOne(contains("FOR UPDATE"), eq(user.actor())))
                .thenReturn(Optional.of(new Row(Map.of("password_hash", OLD_HASH))));
        when(session.update(contains("UPDATE app.user_account"), any(Object[].class))).thenReturn(1);
    }

    @Test
    void theFirstOwnPasswordClearsTheMarkKeepsThisSessionAndEndsTheOthers() {
        oneTimePassword(true);
        when(session.update(contains("UPDATE app.user_session"), any(Object[].class))).thenReturn(1);

        assertThat(change.initial(user, OLD, NEW, "req-1", "10.0.0.1")).isEqualTo(new PasswordChange.Result.Changed(1));

        verify(session).update(contains("password_change_required = false"),
                argThat(h -> h instanceof String s && HASHING.matches(NEW, s)), eq(user.actor()));
        verify(session).update(contains("id <> ?"), eq(NOW), eq("password_changed"), eq(user.actor()),
                eq(user.session()));
        verify(session, never()).update(contains("UPDATE app.user_known_browser"), any(Object[].class));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.password_set");
        assertThat(record.getValue().toString() + record.getValue().details()).doesNotContain(OLD)
                .doesNotContain(NEW).doesNotContain("$argon2id$");
    }

    @Test
    void theFirstChangeNeedsTheOneTimePasswordAMarkedAccountAndANewPassword() {
        oneTimePassword(true);
        assertThat(change.initial(user, "Wrong-one-time-password", NEW, "r", null))
                .isInstanceOf(PasswordChange.Result.WrongCurrentPassword.class);
        assertThatThrownBy(() -> change.initial(user, OLD, OLD, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("newPassword");
        oneTimePassword(false);
        assertThat(change.initial(user, OLD, NEW, "r", null)).isInstanceOf(PasswordChange.Result.NotRequired.class);
        verify(session, never()).update(contains("UPDATE app.user_account"), any(Object[].class));
        verifyNoInteractions(audit);
    }

    /** D-246: an operator made by the operator setup command replaces its one-time password in the platform log. */
    @Test
    void anOperatorSetsItsFirstOwnPasswordInThePlatformContext() {
        Map<String, Object> values = new java.util.HashMap<>();
        values.put("password_hash", OLD_HASH);
        values.put("password_change_required", true);
        when(session.queryOne(contains("password_change_required FROM app.operator_account"), eq(operator.actor())))
                .thenReturn(Optional.of(new Row(values)));
        when(session.queryOne(contains("FOR UPDATE"), eq(operator.actor())))
                .thenReturn(Optional.of(new Row(Map.of("password_hash", OLD_HASH))));
        when(session.update(contains("UPDATE app.operator_account"), any(Object[].class))).thenReturn(1);
        when(session.update(contains("UPDATE app.operator_session"), any(Object[].class))).thenReturn(2);

        assertThat(change.initial(operator, OLD, NEW, "r", "10.0.0.2"))
                .isEqualTo(new PasswordChange.Result.Changed(2));

        verify(storage, never()).inOrganization(any(), any(), any());
        verify(session).update(contains("password_change_required = false"),
                argThat(h -> h instanceof String s && HASHING.matches(NEW, s)), eq(operator.actor()));
        verify(session).update(contains("id <> ?"), eq(NOW), eq("password_changed"), eq(operator.actor()),
                eq(operator.session()));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInPlatform(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("operator.password_set");
        assertThat(record.getValue().toString() + record.getValue().details()).doesNotContain(OLD)
                .doesNotContain(NEW).doesNotContain("$argon2id$");
    }

    @Test
    void anOperatorChangesThePasswordInThePlatformContext() {
        stored("app.operator_account", OLD_HASH);
        assertThat(change.change(operator, OLD, NEW, "r", null)).isInstanceOf(PasswordChange.Result.Changed.class);
        verify(storage, never()).inOrganization(any(), any(), any());
        verify(session).update(contains("UPDATE app.operator_session"), eq(NOW), eq("password_changed"),
                eq(operator.actor()));
        verify(session).update(contains("UPDATE app.operator_known_browser"), eq(NOW), eq("password_changed"),
                eq(operator.actor()));
        verify(audit).recordInPlatform(eq(session), argThat(r -> r.action().equals("operator.password_changed")));
    }

    @Test
    void aWrongCurrentPasswordChangesNothing() {
        stored("app.user_account", OLD_HASH);
        assertThat(change.change(user, "Wrong-password-entirely", NEW, "r", null))
                .isInstanceOf(PasswordChange.Result.WrongCurrentPassword.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    /** A change in parallel since the check: the hash under the lock differs, this request is refused. */
    @Test
    void aParallelChangeWins() {
        when(session.queryOne(contains("FROM app.user_account"), any()))
                .thenReturn(Optional.of(new Row(Map.of("password_hash", OLD_HASH))))
                .thenReturn(Optional.of(new Row(Map.of("password_hash", HASHING.hash("Another-new-password-1")))));
        assertThat(change.change(user, OLD, NEW, "r", null))
                .isInstanceOf(PasswordChange.Result.WrongCurrentPassword.class);
        verify(session, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void inputIsCheckedBeforeStorageAndTheStorageStateRefuses() {
        assertThatThrownBy(() -> change.change(user, "", NEW, "r", null)).isInstanceOf(InvalidInput.class)
                .extracting("field").isEqualTo("currentPassword");
        assertThatThrownBy(() -> change.change(user, OLD, "short", "r", null)).isInstanceOf(InvalidInput.class)
                .extracting("field").isEqualTo("newPassword");
        assertThatThrownBy(() -> change.change(user, OLD, "aaaaaaaaaaaaaaaa", "r", null))
                .isInstanceOf(InvalidInput.class);
        storageStateActive = true;
        assertThatThrownBy(() -> change.change(user, OLD, NEW, "r", null))
                .isInstanceOf(StorageException.StorageFull.class);
        verifyNoInteractions(storage, audit);
    }
}
