package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.StorageSession;

/** The device side of FR-POL-002: groups of the session's organization and the devices they still reach. */
class DeviceGroupReachTest {

    private final StorageSession session = mock(StorageSession.class);
    private final DeviceGroupReach reach = new DeviceGroupReach();

    @Test
    void lockingReadsTheGroupsForShare() {
        UUID a = UUID.randomUUID();
        when(session.query(contains("FROM app.device_group WHERE id IN (?)"), any(Object[].class))).thenReturn(List.of(
                DeviceTestSupport.row("id", a, "name", "Room A")));
        assertThat(reach.lockExisting(session, List.of(a))).isEqualTo(Map.of(a, "Room A"));
        verify(session).query(contains("ORDER BY id FOR SHARE"), any(Object[].class));
    }

    @Test
    void reachCountsOnlyPendingAndActiveDevicesPerSystem() {
        when(session.query(contains("d.state IN ('pending', 'active')"), any(Object[].class))).thenReturn(List.of(
                DeviceTestSupport.row("os", "linux", "devices", 3L), DeviceTestSupport.row("os", "windows", "devices", 1L)));
        assertThat(reach.reachBySystem(session, Set.of(UUID.randomUUID(), UUID.randomUUID())))
                .isEqualTo(Map.of("linux", 3L, "windows", 1L));
        verify(session).query(contains("m.group_id IN (?, ?)"), any(Object[].class));
    }

    @Test
    void emptyInputNeedsNoQuery() {
        assertThat(reach.names(session, List.of())).isEmpty();
        assertThat(reach.reachBySystem(session, Set.of())).isEmpty();
        verifyNoInteractions(session);
    }
}
