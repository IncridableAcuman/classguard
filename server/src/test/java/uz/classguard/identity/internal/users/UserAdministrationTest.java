package uz.classguard.identity.internal.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
import java.util.List;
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
import uz.classguard.organization.api.EmailAddress;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.InvitationToken;
import uz.classguard.organization.api.Invitations;
import uz.classguard.organization.api.Role;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/**
 * FR-ORG-002 and FR-ORG-003 without a database: last-owner rule, revision, sessions ended with a change, invitation
 * rules, and the order of the acceptance (input first, then link, then one transaction). The SQL and the locking
 * itself were checked against PostgreSQL; the Docker database tests are deferred.
 */
class UserAdministrationTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final Invitations invitations = mock(Invitations.class);
    private boolean storageStateActive;
    private final UserAdministration users = new UserAdministration(storage, audit, invitations,
            new PasswordHashing(), new PasswordGate(2, Duration.ofSeconds(2), 4), Clock.fixed(NOW, ZoneOffset.UTC),
            () -> storageStateActive);
    private final OrganizationId organization = new OrganizationId(UUID.randomUUID());
    private final ConsolePrincipal owner = new ConsolePrincipal(organization, UUID.randomUUID(), "Owner One",
            UUID.randomUUID(), Permissions.of("owner"), NOW.plusSeconds(600), NOW);
    private final UUID target = UUID.randomUUID();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void storageRunsTheWork() {
        when(storage.inOrganization(any(), any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(2))
                .run(session));
        when(storage.inPlatform(any(), any())).thenAnswer(i -> ((Work<Object>) i.getArgument(1)).run(session));
    }

    private static Row user(UUID id, String role, String state, long revision) {
        Map<String, Object> values = new HashMap<>();
        values.put("id", id);
        values.put("name", "N " + id);
        values.put("email", id + "@x.org");
        values.put("role", role);
        values.put("state", state);
        values.put("revision", revision);
        values.put("custom_role_id", null);
        values.put("custom_role_name", null);
        values.put("custom_permissions", null);
        values.put("scope", "organization");
        values.put("email_verified_at", null);
        return new Row(values);
    }

    /** The locked rows, also as the grants the change reads, and the actor as an owner. */
    private void locked(Row... rows) {
        when(session.query(contains("FOR UPDATE"), any())).thenReturn(List.of(rows));
        when(session.queryOne(contains("LEFT JOIN app.custom_role"), any())).thenAnswer(i -> {
            for (Row r : rows) {
                if (r.getUuid("id").equals(i.getArgument(1))) {
                    return Optional.of(r);
                }
            }
            return Optional.empty();
        });
        when(session.queryOne(contains("SELECT role FROM app.user_account"), any()))
                .thenReturn(Optional.of(new Row(Map.of("role", "owner"))));
    }

    @Test
    void theLastActiveOwnerCannotBeDisabledOrLoseTheRole() {
        locked(user(target, "owner", "active", 3));
        assertThat(users.change(owner, target, null, "disabled", 3L, "r", null))
                .isInstanceOf(UserAdministration.Change.LastOwner.class);
        assertThat(users.change(owner, target, "it_administrator", null, 3L, "r", null))
                .isInstanceOf(UserAdministration.Change.LastOwner.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void anotherActiveOwnerAllowsTheChangeWhichEndsTheSessionsAndIsRecorded() {
        UUID other = UUID.randomUUID();
        locked(user(target, "owner", "active", 3), user(other, "owner", "active", 1));
        when(session.update(contains("UPDATE app.user_account"), any(Object[].class))).thenReturn(1);
        when(session.update(contains("UPDATE app.user_session"), any(Object[].class))).thenReturn(2);

        UserAdministration.Change result = users.change(owner, target, null, "disabled", 3L, "req-7", "10.0.0.1");

        assertThat(result).isInstanceOf(UserAdministration.Change.Changed.class);
        UserAdministration.UserView view = ((UserAdministration.Change.Changed) result).user();
        assertThat(view.state()).isEqualTo("disabled");
        assertThat(view.revision()).isEqualTo(4);
        verify(session).update(contains("UPDATE app.user_account"), eq(null), eq("owner"), eq("organization"),
                eq("disabled"), eq(NOW), eq(target), eq(3L));
        verify(session).update(contains("UPDATE app.user_session"), eq(NOW), eq("account_changed"), eq(target));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.disabled");
        assertThat(record.getValue().actorId()).isEqualTo(owner.actor());
        assertThat(record.getValue().details()).containsEntry("sessions_ended", "2")
                .containsEntry("state_before", "active").containsEntry("state_after", "disabled");
        verify(storage).inOrganization(eq(organization), any(), any());
    }

    @Test
    void aRoleChangeIsRecordedAsChangedAndAnsweredInTheApiForm() {
        locked(user(target, "it_administrator", "active", 1), user(UUID.randomUUID(), "owner", "active", 1));
        when(session.update(anyString(), any(Object[].class))).thenReturn(1);
        UserAdministration.Change result = users.change(owner, target, "read_only_operator", null, 1L, "r", null);
        assertThat(((UserAdministration.Change.Changed) result).user().role()).isEqualTo("read_only_operator");
        verify(session).update(contains("UPDATE app.user_account"), eq(null), eq("read_only"), eq("organization"),
                eq("active"), eq(null), eq(target), eq(1L));
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.changed");
    }

    @Test
    void anOldRevisionOrAnUnknownUserChangesNothing() {
        locked(user(target, "it_administrator", "active", 5));
        assertThat(users.change(owner, target, null, "disabled", 4L, "r", null))
                .isInstanceOf(UserAdministration.Change.OldRevision.class);
        locked(user(UUID.randomUUID(), "owner", "active", 1));
        assertThat(users.change(owner, target, null, "disabled", 1L, "r", null))
                .isInstanceOf(UserAdministration.Change.NotFound.class);
        verify(session, never()).update(anyString(), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void wrongChangeInputIsRefusedBeforeStorage() {
        assertThatThrownBy(() -> users.change(owner, target, null, null, 1L, "r", null))
                .isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> users.change(owner, target, "owner", "disabled", 1L, "r", null))
                .isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> users.change(owner, target, "platform_operator", null, 1L, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("role");
        assertThatThrownBy(() -> users.change(owner, target, null, "deleted", 1L, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("state");
        assertThatThrownBy(() -> users.change(owner, target, null, "disabled", null, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("revision");
        verifyNoInteractions(storage, audit);
    }

    @Test
    void removesLastOwnerRule() {
        assertThat(UserAdministration.removesLastOwner("owner", "active", "owner", "disabled", 1)).isTrue();
        assertThat(UserAdministration.removesLastOwner("owner", "active", "read_only", "active", 1)).isTrue();
        assertThat(UserAdministration.removesLastOwner("owner", "active", "owner", "disabled", 2)).isFalse();
        assertThat(UserAdministration.removesLastOwner("it_administrator", "active", "it_administrator",
                "disabled", 1)).isFalse();
        assertThat(UserAdministration.removesLastOwner("owner", "disabled", "owner", "active", 0)).isFalse();
    }

    // ------------------------------------------------------------------ accounts with a one-time password

    private void ownerCreates() {
        when(session.queryOne(contains("SELECT role FROM app.user_account"), any()))
                .thenReturn(Optional.of(new Row(Map.of("role", "owner"))));
        when(session.queryOne(contains("LEFT JOIN app.custom_role"), any()))
                .thenAnswer(i -> Optional.of(user(i.getArgument(1), "read_only", "active", 1)));
    }

    @Test
    void anAccountGetsAHashedOneTimePasswordThatMustBeChangedAndIsRecordedWithoutIt() {
        ownerCreates();
        when(session.queryOne(contains("WHERE email = ?"), eq("p@x.org"))).thenReturn(Optional.empty());

        UserAdministration.Creation result = users.create(owner, "P@X.org", "Pupil Teacher", "read_only_operator",
                null, null, "r", "10.0.0.1");

        assertThat(result).isInstanceOf(UserAdministration.Creation.Created.class);
        UserAdministration.Creation.Created created = (UserAdministration.Creation.Created) result;
        String temporary = created.temporaryPassword();
        assertThat(temporary).hasSize(19);
        assertThat(created.toString()).doesNotContain(temporary);
        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        verify(session).update(contains("password_change_required"), values.capture());
        Object[] v = values.getValue();
        assertThat(v[2]).isEqualTo("p@x.org");
        assertThat(v[3]).isEqualTo("Pupil Teacher");
        assertThat(v[4]).isEqualTo("read_only");
        assertThat(new PasswordHashing().matches(temporary, (String) v[7])).isTrue();
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.created");
        assertThat(record.getValue().details()).containsEntry("one_time_password", "issued");
        assertThat(record.getValue().toString() + record.getValue().details()).doesNotContain(temporary)
                .doesNotContain((String) v[7]);
        verifyNoInteractions(invitations);
    }

    @Test
    void anAddressWithAnAccountGetsNoSecondOne() {
        ownerCreates();
        when(session.queryOne(contains("WHERE email = ?"), eq("p@x.org"))).thenReturn(Optional.of(user(target,
                "read_only", "disabled", 1)));
        assertThat(users.create(owner, "p@x.org", "P", "it_administrator", null, null, "r", null))
                .isInstanceOf(UserAdministration.Creation.AlreadyExists.class);
        verify(session, never()).update(contains("INSERT INTO app.user_account"), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void wrongAccountInputIsRefusedBeforeStorage() {
        assertThatThrownBy(() -> users.create(owner, "not an address", "P", "owner", null, null, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("email");
        assertThatThrownBy(() -> users.create(owner, "p@x.org", " ", "owner", null, null, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("name");
        assertThatThrownBy(() -> users.create(owner, "p@x.org", "P", "king", null, null, "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("role");
        verifyNoInteractions(storage);
    }

    @Test
    void anAddressActiveInThisOrganizationCannotBeInvited() {
        when(session.queryOne(contains("FROM app.user_account"), any())).thenReturn(Optional.of(user(target,
                "read_only", "active", 1)));
        assertThat(users.invite(owner, "Person@X.org", "it_administrator", "r", null))
                .isInstanceOf(UserAdministration.Invitation.AlreadyActive.class);
        verify(session).queryOne(contains("state = 'active'"), eq("person@x.org"));
        verifyNoInteractions(invitations, audit);
    }

    @Test
    void anInvitationIsIssuedAndRecordedWithoutTheLink() {
        when(session.queryOne(anyString(), any())).thenReturn(Optional.empty());
        UUID id = UUID.randomUUID();
        when(invitations.issue(eq(session), eq(new EmailAddress("p@x.org")), eq(Invitations.Grant.of(Role.READ_ONLY)),
                eq(NOW)))
                .thenReturn(new Invitations.Issued(id, new InvitationToken("secret-of-the-link"),
                        NOW.plus(Duration.ofHours(72))));
        UserAdministration.Invitation result = users.invite(owner, "p@x.org", "read_only_operator", "r", null);
        assertThat(result).isInstanceOf(UserAdministration.Invitation.Invited.class);
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.invited");
        assertThat(record.getValue().toString()).doesNotContain("secret-of-the-link");
        assertThat(record.getValue().details().values()).doesNotContain("secret-of-the-link");
    }

    @Test
    void wrongInvitationInputIsRefused() {
        assertThatThrownBy(() -> users.invite(owner, "not an address", "owner", "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("email");
        assertThatThrownBy(() -> users.invite(owner, "p@x.org", "platform_operator", "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("role");
        verifyNoInteractions(storage);
    }

    @Test
    void onlyACancelledInvitationIsRecorded() {
        UUID id = UUID.randomUUID();
        when(invitations.grant(session, id)).thenReturn(Optional.of(Invitations.Grant.of(Role.READ_ONLY)));
        when(invitations.cancel(session, id)).thenReturn(Invitations.Cancellation.NOT_OPEN);
        assertThat(users.cancelInvitation(owner, id, "r", null)).isEqualTo(Invitations.Cancellation.NOT_OPEN);
        verifyNoInteractions(audit);
        when(invitations.cancel(session, id)).thenReturn(Invitations.Cancellation.CANCELLED);
        assertThat(users.cancelInvitation(owner, id, "r", null)).isEqualTo(Invitations.Cancellation.CANCELLED);
        verify(audit).recordInOrganization(eq(session), any());
    }

    /** A principal without user.manage (or an operator) never reaches the data, even if a route were wrong. */
    @Test
    void onlyAnOwnerOfAnOrganizationIsServed() {
        ConsolePrincipal it = new ConsolePrincipal(organization, UUID.randomUUID(), "IT", UUID.randomUUID(),
                Permissions.of("it_administrator"), NOW.plusSeconds(600), NOW);
        ConsolePrincipal operator = new ConsolePrincipal(null, UUID.randomUUID(), "Op", UUID.randomUUID(),
                Set.of("org.manage", "service.view", "release.manage"), NOW.plusSeconds(600), NOW);
        assertThatThrownBy(() -> users.list(it, null, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> users.list(operator, null, null)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void acceptanceChecksNameAndPasswordBeforeTheLink() {
        assertThatThrownBy(() -> users.accept("t", "Name", "password1234", "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("password");
        assertThatThrownBy(() -> users.accept("t", "Name", "short", "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("password");
        assertThatThrownBy(() -> users.accept("t", " ", "Tashkent-river-42", "r", null))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("name");
        verifyNoInteractions(storage, invitations);
    }

    @Test
    void anUnusableLinkIsRefusedWithoutHashingOrWriting() {
        when(invitations.find(eq(session), eq("unknown"), eq(NOW))).thenReturn(Optional.empty());
        assertThat(users.accept("unknown", "Name", "Tashkent-river-42", "r", null))
                .isInstanceOf(UserAdministration.Acceptance.LinkRefused.class);
        verify(storage, never()).inOrganization(any(), any(), any());
    }

    @Test
    void aLinkUsedMeanwhileIsRefused() {
        UUID invitation = UUID.randomUUID();
        when(invitations.find(eq(session), eq("tok"), eq(NOW)))
                .thenReturn(Optional.of(new Invitations.Found(organization, invitation)));
        when(invitations.claim(session, invitation, NOW)).thenReturn(Optional.empty());
        assertThat(users.accept("tok", "Name", "Tashkent-river-42", "r", null))
                .isInstanceOf(UserAdministration.Acceptance.LinkRefused.class);
        verify(session, never()).update(contains("INSERT"), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void anExistingAccountRollsTheClaimBack() {
        UUID invitation = UUID.randomUUID();
        when(invitations.find(eq(session), eq("tok"), eq(NOW)))
                .thenReturn(Optional.of(new Invitations.Found(organization, invitation)));
        when(invitations.claim(session, invitation, NOW)).thenReturn(Optional.of(
                new Invitations.Claimed(invitation, new EmailAddress("p@x.org"), Role.OWNER)));
        when(session.queryOne(contains("FROM app.user_account"), eq("p@x.org")))
                .thenReturn(Optional.of(user(target, "owner", "disabled", 1)));
        assertThat(users.accept("tok", "Name", "Tashkent-river-42", "r", null))
                .isInstanceOf(UserAdministration.Acceptance.AlreadyExists.class);
        verify(session, never()).update(contains("INSERT"), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void acceptanceCreatesTheAccountWithTheInvitedRoleAndAHashedPassword() {
        UUID invitation = UUID.randomUUID();
        when(invitations.find(eq(session), eq("tok"), eq(NOW)))
                .thenReturn(Optional.of(new Invitations.Found(organization, invitation)));
        when(invitations.claim(session, invitation, NOW)).thenReturn(Optional.of(
                new Invitations.Claimed(invitation, new EmailAddress("p@x.org"), Role.IT_ADMINISTRATOR)));
        when(session.queryOne(anyString(), any())).thenReturn(Optional.empty());

        UserAdministration.Acceptance result = users.accept("tok", "New Person", "Tashkent-river-42", "r", "::1");

        assertThat(result).isInstanceOf(UserAdministration.Acceptance.Accepted.class);
        ArgumentCaptor<Object> values = ArgumentCaptor.forClass(Object.class);
        verify(session).update(contains("INSERT INTO app.user_account"), values.capture(), values.capture(),
                values.capture(), values.capture(), values.capture(), values.capture(), values.capture(),
                values.capture(), values.capture(), values.capture());
        List<Object> inserted = values.getAllValues();
        assertThat(inserted.get(0)).isEqualTo(organization);
        assertThat(inserted.get(2)).isEqualTo("p@x.org");
        assertThat(inserted.get(3)).isEqualTo("New Person");
        assertThat(inserted.get(4)).isEqualTo("it_administrator");
        assertThat(inserted.get(5)).isNull();
        assertThat(inserted.get(6)).isEqualTo("organization");
        assertThat((String) inserted.get(7)).startsWith("$argon2id$").doesNotContain("Tashkent-river-42");
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("user.accepted");
        assertThat(record.getValue().toString()).doesNotContain("Tashkent-river-42");
        assertThat(inserted.get(9)).isEqualTo(false);
    }

    /** D-232: the Platform Operator's first owner gets a one-time password that must be replaced. */
    @Test
    void theFirstOwnerGetsAOneTimePasswordThatMustBeReplaced() {
        UUID invitation = UUID.randomUUID();
        when(invitations.find(eq(session), eq("tok"), eq(NOW)))
                .thenReturn(Optional.of(new Invitations.Found(organization, invitation)));
        when(invitations.claim(session, invitation, NOW)).thenReturn(Optional.of(
                new Invitations.Claimed(invitation, new EmailAddress("o@x.org"), Role.OWNER)));
        when(session.queryOne(anyString(), any())).thenReturn(Optional.empty());

        UserAdministration.FirstOwner result = users.acceptFirstOwner("tok", "Olim Owner", "r", "::1");

        assertThat(result).isInstanceOf(UserAdministration.FirstOwner.Issued.class);
        String password = ((UserAdministration.FirstOwner.Issued) result).temporaryPassword();
        assertThat(password).matches("[A-Za-z2-9]{4}(-[A-Za-z2-9]{4}){3}");
        assertThat(result.toString()).doesNotContain(password);
        ArgumentCaptor<Object> values = ArgumentCaptor.forClass(Object.class);
        verify(session).update(contains("password_change_required"), values.capture(), values.capture(),
                values.capture(), values.capture(), values.capture(), values.capture(), values.capture(),
                values.capture(), values.capture(), values.capture());
        List<Object> inserted = values.getAllValues();
        assertThat(inserted.get(4)).isEqualTo("owner");
        assertThat((String) inserted.get(7)).startsWith("$argon2id$").doesNotContain(password);
        assertThat(inserted.get(9)).isEqualTo(true);
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().details()).containsEntry("one_time_password", "issued");
        assertThat(record.getValue().toString()).doesNotContain(password);

        assertThat(users.acceptFirstOwner("unknown", "Olim Owner", "r", "::1"))
                .isInstanceOf(UserAdministration.FirstOwner.Refused.class);
    }

    /** FR-ORG-003/4 with FR-AUD-004/12: in the storage state only disabling is performed. */
    @Test
    void inTheStorageStateOnlyDisablingIsPerformed() {
        storageStateActive = true;
        UUID other = UUID.randomUUID();
        locked(user(target, "it_administrator", "active", 1), user(other, "owner", "active", 1));
        when(session.update(anyString(), any(Object[].class))).thenReturn(1);

        assertThat(users.change(owner, target, null, "disabled", 1L, "r", null))
                .isInstanceOf(UserAdministration.Change.Changed.class);
        verify(audit).recordInOrganization(eq(session), any());

        assertThatThrownBy(() -> users.change(owner, target, "owner", null, 2L, "r", null))
                .isInstanceOf(uz.classguard.platform.api.StorageException.StorageFull.class);
        assertThatThrownBy(() -> users.change(owner, target, null, "active", 2L, "r", null))
                .isInstanceOf(uz.classguard.platform.api.StorageException.StorageFull.class);
        assertThatThrownBy(() -> users.invite(owner, "p@x.org", "owner", "r", null))
                .isInstanceOf(uz.classguard.platform.api.StorageException.StorageFull.class);
        assertThatThrownBy(() -> users.cancelInvitation(owner, UUID.randomUUID(), "r", null))
                .isInstanceOf(uz.classguard.platform.api.StorageException.StorageFull.class);
        assertThatThrownBy(() -> users.accept("tok", "Name", "Tashkent-river-42", "r", null))
                .isInstanceOf(uz.classguard.platform.api.StorageException.StorageFull.class);
        verifyNoInteractions(invitations);
    }
}
