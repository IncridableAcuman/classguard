package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uz.classguard.device.internal.DeviceTestSupport.NOW;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Device list, details and history without a database (FR-ADM-001, FR-ADM-002, FR-MON-002). The SQL itself, the keyset
 * order and the isolation were checked against PostgreSQL; the Docker database tests are deferred.
 */
class DeviceDirectoryTest {

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final DeviceDirectory directory = new DeviceDirectory(storage, Clock.fixed(NOW, ZoneOffset.UTC));
    private final DeviceDirectory.Filter none = new DeviceDirectory.Filter(null, null, null, null, null, null, null,
            null);

    @BeforeEach
    void storageRunsTheWork() {
        DeviceTestSupport.runs(storage, session);
    }

    @Test
    void everyFilterIsAPlaceholderInAFixedOrder() {
        UUID group = UUID.randomUUID();
        DeviceDirectory.Query q = DeviceDirectory.query(new DeviceDirectory.Filter("Lab' OR 1=1", "active",
                "online", "linux", group, "name", null, 10), NOW);
        assertThat(q.sql()).contains("strpos(lower(name), ?) > 0", "state = ?", "os = ?", "last_seen_at >= ?",
                "m.group_id = ?").endsWith("ORDER BY lower(name), id LIMIT ?").doesNotContain("OR 1=1");
        // D-273: the search also looks at the signed-in account and the start of an IPv4 address.
        assertThat(q.values()).containsExactly("lab' or 1=1", "lab' or 1=1", "Lab' OR 1=1", "active", "linux",
                NOW.minus(Connection.ONLINE_LIMIT), group, 11);
        assertThat(DeviceDirectory.query(new DeviceDirectory.Filter(null, null, "offline", null, null, "lastSeen",
                null, null), NOW).sql()).contains("last_seen_at < ?")
                .endsWith("ORDER BY last_seen_at DESC NULLS LAST, id LIMIT ?");
        assertThat(DeviceDirectory.query(new DeviceDirectory.Filter(null, null, "never_connected", null, null, null,
                null, null), NOW).sql()).contains("last_seen_at IS NULL");
        // FR-MON-002/4 is not built: nothing is "checking", the filter finds no device instead of a wrong one.
        assertThat(DeviceDirectory.query(new DeviceDirectory.Filter(null, null, "checking", null, null, null, null,
                null), NOW).sql()).contains("AND false");
        assertThat(DeviceDirectory.query(none, NOW).values()).containsExactly(51);
    }

    @Test
    void unknownFilterValuesAre422() {
        for (String[] bad : new String[][] {{"state", "lost"}, {"os", "android"}, {"connection", "ONLINE"},
                {"sort", "name;drop"}, {"limit", "201"}, {"search", " "}, {"cursor", "%%%"}}) {
            DeviceDirectory.Filter f = new DeviceDirectory.Filter(bad[0].equals("search") ? bad[1] : null,
                    bad[0].equals("state") ? bad[1] : null, bad[0].equals("connection") ? bad[1] : null,
                    bad[0].equals("os") ? bad[1] : null, null, bad[0].equals("sort") ? bad[1] : null,
                    bad[0].equals("cursor") ? bad[1] : null, bad[0].equals("limit") ? Integer.valueOf(bad[1]) : null);
            assertThatThrownBy(() -> directory.list(DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY), f))
                    .as(bad[0]).isInstanceOf(InvalidInput.class).extracting("field").isEqualTo(bad[0]);
        }
        verifyNoInteractions(storage);
    }

    /** The cursor of one sort is refused for the other; a name with the separator still works. */
    @Test
    void cursorsCarryTheSortAndSurviveTheSeparatorInAName() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        when(session.query(contains("FROM app.device d"), any(Object[].class))).thenReturn(List.of(
                DeviceTestSupport.device(a, "Lab|1", "active", NOW), DeviceTestSupport.device(b, "Lab|2", "active",
                        null)));
        DeviceDirectory.Page<DeviceDirectory.Listed> page = directory.list(
                DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY),
                new DeviceDirectory.Filter(null, null, null, null, null, null, null, 1));
        assertThat(page.items()).extracting(DeviceDirectory.Listed::name).containsExactly("Lab|1");
        assertThat(page.nextCursor()).isNotNull();
        DeviceDirectory.Query next = DeviceDirectory.query(new DeviceDirectory.Filter(null, null, null, null, null,
                null, page.nextCursor(), 1), NOW);
        assertThat(next.sql()).contains("(lower(name), id) > (?, ?)");
        assertThat(next.values()).containsExactly("lab|1", a, 2);
        assertThatThrownBy(() -> DeviceDirectory.query(new DeviceDirectory.Filter(null, null, null, null, null,
                "lastSeen", page.nextCursor(), 1), NOW)).isInstanceOf(InvalidInput.class);
    }

    @Test
    void lastSeenCursorWithAndWithoutContact() {
        UUID id = UUID.randomUUID();
        String seen = DeviceInput.encode("l|" + NOW + "|" + id);
        DeviceDirectory.Query q = DeviceDirectory.query(new DeviceDirectory.Filter(null, null, null, null, null,
                "lastSeen", seen, null), NOW);
        assertThat(q.sql()).contains("(last_seen_at < ? OR (last_seen_at = ? AND id > ?) OR last_seen_at IS NULL)");
        assertThat(q.values()).containsExactly(NOW, NOW, id, 51);
        DeviceDirectory.Query never = DeviceDirectory.query(new DeviceDirectory.Filter(null, null, null, null, null,
                "lastSeen", DeviceInput.encode("l||" + id), null), NOW);
        assertThat(never.sql()).contains("last_seen_at IS NULL AND id > ?");
    }

    @Test
    void listShowsTheSrsFieldsWithTheConnectionFromServerTime() {
        UUID id = UUID.randomUUID();
        when(session.query(contains("FROM app.device d"), any(Object[].class))).thenReturn(List.of(
                DeviceTestSupport.device(id, "PC", "active", NOW.minusSeconds(200))));
        DeviceDirectory.Listed d = directory.list(DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY), none)
                .items().get(0);
        assertThat(d).isEqualTo(new DeviceDirectory.Listed(id, "PC", "linux", "offline", false,
                NOW.minusSeconds(200), "active", "1.0.0"));
    }

    @Test
    void detailsWithGroupsAndKeyProtectionAndNotFoundForForeign() {
        UUID id = UUID.randomUUID();
        UUID group = UUID.randomUUID();
        when(session.queryOne(contains("FROM app.device WHERE id = ?"), eq(id))).thenReturn(Optional.of(
                DeviceTestSupport.device(id, "PC", "active", null)));
        when(session.query(contains("FROM app.device_group_member m JOIN"), eq(id))).thenReturn(List.of(
                DeviceTestSupport.row("id", group, "name", "Lab")));
        // The present credential (its key protection) and the newest credential (its metadata, M4-1).
        when(session.queryOne(contains("FROM app.device_credential"), eq(id))).thenReturn(Optional.of(
                DeviceTestSupport.row("key_protection", "tpm", "fingerprint", "a".repeat(64), "started_at",
                        NOW.minusSeconds(3_600), "first_used_at", null, "ended_at", null, "end_reason", null)));
        DeviceDirectory.Details d = directory.details(DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY), id)
                .orElseThrow();
        assertThat(d.credential().state()).isEqualTo("valid");
        assertThat(d.credential().expiresAt()).isEqualTo(NOW.minusSeconds(3_600).plus(java.time.Duration.ofDays(90)));
        assertThat(d.groups()).containsExactly(new DeviceDirectory.GroupRef(group, "Lab"));
        assertThat(d.keyProtection()).isEqualTo("tpm");
        assertThat(d.ownership()).isEqualTo("corporate");
        assertThat(d.device().connection()).isEqualTo("never_connected");
        // A device of another organization is hidden by the row rules: the same answer as an unknown one.
        UUID foreign = UUID.randomUUID();
        when(session.queryOne(contains("FROM app.device WHERE id = ?"), eq(foreign))).thenReturn(Optional.empty());
        assertThat(directory.details(DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY), foreign)).isEmpty();
    }

    @Test
    void historyNewestFirstWithFiltersAndACursor() {
        UUID id = UUID.randomUUID();
        UUID event = UUID.randomUUID();
        when(session.queryOne(contains("FROM app.device WHERE id = ?"), eq(id))).thenReturn(Optional.of(
                DeviceTestSupport.row("id", id)));
        when(session.query(contains("FROM app.device_event"), any(Object[].class))).thenReturn(List.of(
                DeviceTestSupport.row("id", event, "occurred_at", NOW, "type", "revoked", "summary", "Revoked: x"),
                DeviceTestSupport.row("id", UUID.randomUUID(), "occurred_at", NOW.minusSeconds(5), "type", "revoked",
                        "summary", "y")));
        DeviceDirectory.Page<DeviceDirectory.Event> page = directory.events(
                DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY), id,
                new DeviceDirectory.EventFilter("revoked", NOW.minusSeconds(3600), NOW.plusSeconds(1), null, 1))
                .orElseThrow();
        assertThat(page.items()).extracting(DeviceDirectory.Event::id).containsExactly(event);
        assertThat(DeviceInput.decode(page.nextCursor())).isEqualTo("e|" + NOW + "|" + event);
        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        org.mockito.Mockito.verify(session).query(contains("ORDER BY occurred_at DESC, id LIMIT ?"),
                values.capture());
        assertThat(values.getValue()).containsExactly(id, "revoked", NOW.minusSeconds(3600), NOW.plusSeconds(1), 2);
        assertThatThrownBy(() -> directory.events(DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY), id,
                new DeviceDirectory.EventFilter("Revoked!", null, null, null, null))).isInstanceOf(InvalidInput.class);
    }

    @Test
    void onlyAUserWithDeviceReadOfAnOrganization() {
        assertThatThrownBy(() -> directory.list(DeviceTestSupport.principal(Set.of("policy.read")), none))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> directory.list(new uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal(
                null, UUID.randomUUID(), "Op", UUID.randomUUID(), Set.of("org.manage", "device.read"), NOW, NOW),
                none)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(storage);
    }
}
