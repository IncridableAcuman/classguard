package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/**
 * FR-DEV-001 and D-155 without a database. The SQL, the table checks, the row rules and the rights were checked on
 * native PostgreSQL; the Docker database tests are deferred.
 */
class EnrollmentTokensTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00.123456Z");
    private static final OrganizationId ORG = new OrganizationId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
    private static final Set<String> ADMIN = Set.of("device.read", "device.enroll", "device.manage");
    private static final Set<String> READ_ONLY = Set.of("device.read", "policy.read");

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private boolean storageStateActive;
    private final EnrollmentTokens tokens = new EnrollmentTokens(storage, audit, () -> storageStateActive,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final ConsolePrincipal admin = principal(ADMIN);
    private final List<Object[]> inserts = new ArrayList<>();
    private long openNow;
    private Access lastAccess;
    private OrganizationId lastOrganization;

    private static ConsolePrincipal principal(Set<String> permissions) {
        return new ConsolePrincipal(ORG, UUID.randomUUID(), "Ilhom IT", UUID.randomUUID(), permissions,
                NOW.plusSeconds(600), NOW);
    }

    private static Row row(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return new Row(values);
    }

    @SuppressWarnings("unchecked")
    @BeforeEach
    void storageRunsTheWork() {
        doAnswer(i -> {
            lastOrganization = i.getArgument(0);
            lastAccess = i.getArgument(1);
            return ((Work<Object>) i.getArgument(2)).run(session);
        }).when(storage).inOrganization(any(), any(), any());
        when(session.queryOne(contains("count(*) AS open"), any(Object[].class)))
                .thenAnswer(i -> Optional.of(row("open", openNow)));
        doAnswer(i -> {
            if (((String) i.getArgument(0)).startsWith("INSERT INTO app.enrollment_token")) {
                inserts.add((Object[]) i.getRawArguments()[1]);
            }
            return 1;
        }).when(session).update(anyString(), any(Object[].class));
    }

    private List<AuditRecord> recorded(int times) {
        ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit, times(times)).recordInOrganization(eq(session), captor.capture());
        return captor.getAllValues();
    }

    private static String hex(String value) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
    }

    // ---------------------------------------------------------------- creating

    @Test
    void createsTokensWith256RandomBitsStoredOnlyAsHashAndEnding24HoursLater() throws Exception {
        EnrollmentTokens.Result result = tokens.create(admin, 3, "  Room 101 ", "r-1", "192.0.2.1");

        assertThat(result).isInstanceOf(EnrollmentTokens.Result.Made.class);
        List<EnrollmentTokens.Created> made = ((EnrollmentTokens.Result.Made) result).tokens();
        assertThat(made).hasSize(3);
        assertThat(lastOrganization).isEqualTo(ORG);
        assertThat(lastAccess).isEqualTo(Access.READ_WRITE);
        Set<String> values = new HashSet<>();
        for (int i = 0; i < made.size(); i++) {
            EnrollmentTokens.Created t = made.get(i);
            assertThat(Base64.getUrlDecoder().decode(t.token())).hasSize(32);
            assertThat(t.token()).matches("[A-Za-z0-9_-]{43}");
            assertThat(t.expiresAt()).isEqualTo(NOW.truncatedTo(java.time.temporal.ChronoUnit.MICROS)
                    .plus(Duration.ofHours(24)));
            assertThat(t.label()).isEqualTo("Room 101");
            values.add(t.token());
            Object[] stored = inserts.get(i);
            // organization, id, hash, label, created_at, created_by, created_by_name, expires_at
            assertThat(stored[0]).isEqualTo(ORG);
            assertThat(stored[1]).isEqualTo(t.id());
            assertThat(stored[2]).isEqualTo(hex(t.token()));
            assertThat(stored).doesNotContain(t.token());
            assertThat(stored[5]).isEqualTo(admin.actor());
            assertThat((Instant) stored[7]).isEqualTo(((Instant) stored[4]).plus(Duration.ofHours(24)));
        }
        assertThat(values).hasSize(3);
    }

    @Test
    void writesOneAuditRecordPerTokenWithoutTheValueOrItsHash() throws Exception {
        EnrollmentTokens.Result.Made made = (EnrollmentTokens.Result.Made) tokens.create(admin, 2, null, "r-2",
                "192.0.2.1");

        List<AuditRecord> records = recorded(2);
        for (int i = 0; i < 2; i++) {
            AuditRecord r = records.get(i);
            assertThat(r.action()).isEqualTo("enrollment.token_created");
            assertThat(r.targetKind()).isEqualTo("enrollment_token");
            assertThat(r.targetId()).isEqualTo(made.tokens().get(i).id());
            assertThat(r.targetName()).isEqualTo("Enrollment token");
            assertThat(r.actorName()).isEqualTo("Ilhom IT");
            assertThat(r.requestId()).isEqualTo("r-2");
            assertThat(r.details()).containsEntry("created_together", "2").containsEntry("shown_once", "true")
                    .doesNotContainKey("label");
            String all = r.toString() + r.details();
            for (EnrollmentTokens.Created t : made.tokens()) {
                assertThat(all).doesNotContain(t.token()).doesNotContain(hex(t.token()));
            }
        }
    }

    @Test
    void lockTheOrganizationBeforeCountingSoThatTheLimitHoldsForParallelCreations() {
        tokens.create(admin, 1, null, "r", "192.0.2.1");

        InOrder order = inOrder(session, audit);
        order.verify(session).queryOne(contains("FROM app.organization WHERE id = ? FOR NO KEY UPDATE"), eq(ORG));
        order.verify(session).queryOne(contains("count(*) AS open"), any(Object[].class));
        order.verify(session).update(contains("INSERT INTO app.enrollment_token"), any(Object[].class));
        order.verify(audit).recordInOrganization(eq(session), any());
    }

    @Test
    void refusesMoreThan200OpenTokensAndChangesNothing() {
        openNow = 190;
        assertThat(tokens.create(admin, 10, null, "r", "192.0.2.1")).isInstanceOf(EnrollmentTokens.Result.Made.class);
        inserts.clear();
        openNow = 191;

        EnrollmentTokens.Result result = tokens.create(admin, 10, null, "r", "192.0.2.1");

        assertThat(result).isEqualTo(new EnrollmentTokens.Result.TooManyOpen(191));
        assertThat(inserts).isEmpty();
        recorded(10); // only those of the first call
    }

    @Test
    void refusesCountsOutside1To50AndBadLabelsBeforeAnyWork() {
        for (Integer count : new Integer[] {null, 0, -1, 51}) {
            assertThatThrownBy(() -> tokens.create(admin, count, null, "r", "192.0.2.1"))
                    .isInstanceOfSatisfying(EnrollmentInvalid.class, e -> assertThat(e.field()).isEqualTo("count"));
        }
        for (String label : new String[] {"x".repeat(101), "a\nb", "tab\there"}) {
            assertThatThrownBy(() -> tokens.create(admin, 1, label, "r", "192.0.2.1"))
                    .isInstanceOfSatisfying(EnrollmentInvalid.class, e -> assertThat(e.field()).isEqualTo("label"));
        }
        verifyNoInteractions(storage, audit);
        assertThat(EnrollmentTokens.label("   ")).isNull();
        assertThat(EnrollmentTokens.label("x".repeat(100))).hasSize(100);
    }

    @Test
    void theValueIsNeverShownByToString() {
        EnrollmentTokens.Created t = ((EnrollmentTokens.Result.Made) tokens.create(admin, 1, null, "r", "192.0.2.1"))
                .tokens().get(0);
        assertThat(t.toString()).doesNotContain(t.token()).contains("(hidden)");
    }

    // ---------------------------------------------------------------- cancelling

    private void storedToken(UUID id, String state, Instant expires) {
        when(session.queryOne(contains("FROM app.enrollment_token WHERE id = ? FOR UPDATE"), eq(id)))
                .thenReturn(Optional.of(row("state", state, "label", "Room 101", "expires_at", expires)));
    }

    @Test
    void cancelsAnOpenTokenOnceWithAnAuditRecord() {
        UUID id = UUID.randomUUID();
        storedToken(id, "open", NOW.plusSeconds(3600));

        assertThat(tokens.cancel(admin, id, "r-3", "192.0.2.1")).isEqualTo(new EnrollmentTokens.Result.Cancelled(true));

        verify(session).update(contains("SET state = 'cancelled'"), any(Object[].class));
        AuditRecord r = recorded(1).get(0);
        assertThat(r.action()).isEqualTo("enrollment.token_cancelled");
        assertThat(r.targetId()).isEqualTo(id);
        assertThat(r.targetName()).isEqualTo("Room 101");
        assertThat(r.details()).containsEntry("expired_before", "false");
    }

    @Test
    void anExpiredTokenCanStillBeCancelled() {
        UUID id = UUID.randomUUID();
        storedToken(id, "open", NOW.minusSeconds(1));

        assertThat(tokens.cancel(admin, id, "r", "192.0.2.1")).isEqualTo(new EnrollmentTokens.Result.Cancelled(true));
        assertThat(recorded(1).get(0).details()).containsEntry("expired_before", "true");
    }

    @Test
    void aRepeatedOrParallelCancelChangesNothingAndWritesNoSecondRecord() {
        UUID id = UUID.randomUUID();
        storedToken(id, "cancelled", NOW.plusSeconds(3600));

        assertThat(tokens.cancel(admin, id, "r", "192.0.2.1")).isEqualTo(new EnrollmentTokens.Result.Cancelled(false));

        verify(session, never()).update(contains("UPDATE"), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void aUsedTokenCannotBeCancelled() {
        UUID id = UUID.randomUUID();
        storedToken(id, "used", NOW.plusSeconds(3600));

        assertThat(tokens.cancel(admin, id, "r", "192.0.2.1")).isEqualTo(new EnrollmentTokens.Result.StateConflict("used"));
        verifyNoInteractions(audit);
    }

    @Test
    void unknownAndForeignTokensAreTheSameNotFound() {
        UUID id = UUID.randomUUID();
        when(session.queryOne(contains("FROM app.enrollment_token WHERE id = ? FOR UPDATE"), eq(id)))
                .thenReturn(Optional.empty());

        assertThat(tokens.cancel(admin, id, "r", "192.0.2.1")).isEqualTo(new EnrollmentTokens.Result.NotFound());
        // Always the session's organization: the row rules hide every other organization's tokens.
        assertThat(lastOrganization).isEqualTo(ORG);
        verifyNoInteractions(audit);
    }

    // ---------------------------------------------------------------- permission and storage state

    @Test
    void changesAreRefusedInTheStorageStateAndWithoutDeviceEnroll() {
        storageStateActive = true;
        assertThatThrownBy(() -> tokens.create(admin, 1, null, "r", "192.0.2.1"))
                .isInstanceOf(StorageException.StorageFull.class);
        assertThatThrownBy(() -> tokens.cancel(admin, UUID.randomUUID(), "r", "192.0.2.1"))
                .isInstanceOf(StorageException.StorageFull.class);
        storageStateActive = false;
        ConsolePrincipal reader = principal(READ_ONLY);
        assertThatThrownBy(() -> tokens.create(reader, 1, null, "r", "192.0.2.1")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tokens.cancel(reader, UUID.randomUUID(), "r", "192.0.2.1"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tokens.list(reader, null, null, null)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(storage, audit);
    }

    // ---------------------------------------------------------------- listing

    @Test
    void listsMetadataNewestFirstWithExpiredDerivedAndACursor() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        List<Row> rows = new ArrayList<>();
        for (UUID id : List.of(a, b, c)) {
            rows.add(row("id", id, "label", null, "shown_state", "open", "created_at", NOW.minusSeconds(60),
                    "created_by_name", "Ilhom IT", "expires_at", NOW.plusSeconds(3600), "cancelled_at", null,
                    "cancelled_by_name", null, "used_at", null, "device_id", null));
        }
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        when(session.query(sql.capture(), any(Object[].class))).thenReturn(rows);

        EnrollmentTokens.Page page = tokens.list(admin, "open", null, 2);

        assertThat(page.items()).extracting(EnrollmentTokens.Listed::id).containsExactly(a, b);
        assertThat(page.nextCursor()).isNotNull();
        assertThat(lastAccess).isEqualTo(Access.READ_ONLY);
        assertThat(sql.getValue()).contains("THEN 'expired'").contains("ORDER BY created_at DESC, id DESC")
                .doesNotContain("token_hash");
        Object[] position = EnrollmentTokens.cursor(page.nextCursor());
        assertThat(position[0]).isEqualTo(NOW.minusSeconds(60));
        assertThat(position[1]).isEqualTo(b);
    }

    @Test
    void refusesUnknownStatesLimitsAndCursors() {
        assertThatThrownBy(() -> tokens.list(admin, "active", null, null))
                .isInstanceOfSatisfying(EnrollmentInvalid.class, e -> assertThat(e.field()).isEqualTo("state"));
        assertThatThrownBy(() -> tokens.list(admin, null, null, 0))
                .isInstanceOfSatisfying(EnrollmentInvalid.class, e -> assertThat(e.field()).isEqualTo("limit"));
        assertThatThrownBy(() -> tokens.list(admin, null, "not a cursor!", null))
                .isInstanceOfSatisfying(EnrollmentInvalid.class, e -> assertThat(e.field()).isEqualTo("cursor"));
        assertThatThrownBy(() -> tokens.list(admin, null, EnrollmentTokens.encode("x|y"), null))
                .isInstanceOfSatisfying(EnrollmentInvalid.class, e -> assertThat(e.field()).isEqualTo("cursor"));
        verifyNoInteractions(storage);
    }
}
