package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uz.classguard.device.internal.DeviceTestSupport.NOW;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/** Export of the device list (FR-ADM-003, AC-14.3) without a database. */
class DeviceExportTest {

    private static final Set<String> OWNER = Set.of("device.read", "data.export");

    private final Storage storage = mock(Storage.class);
    private final StorageSession session = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final DeviceExport export = new DeviceExport(storage, audit, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void storageRunsTheWork() {
        DeviceTestSupport.runs(storage, session);
        when(session.queryOne(contains("FROM app.room_device"), any(Object[].class))).thenReturn(Optional.empty());
    }

    private static DeviceDirectory.Filter filter(String state) {
        return new DeviceDirectory.Filter(null, state, null, null, null, null, null, null, null);
    }

    @Test
    void readsEveryPageOfTheFilteredListAndRecordsTheExport() {
        List<Row> first = new ArrayList<>();
        for (int i = 0; i < DeviceDirectory.MAX_PAGE + 1; i++) {
            first.add(DeviceTestSupport.device(UUID.randomUUID(), String.format("PC-%03d", i), "active", NOW));
        }
        List<Row> second = List.of(DeviceTestSupport.device(UUID.randomUUID(), "PC-200", "active", NOW));
        when(session.query(contains("FROM app.device d"), any(Object[].class))).thenReturn(first)
                .thenReturn(second);

        DeviceExport.Table t = export.export(DeviceTestSupport.principal(OWNER), filter("active"), "r-1", "10.0.0.1")
                .orElseThrow();

        assertThat(t.rows()).hasSize(DeviceDirectory.MAX_PAGE + 1);
        assertThat(t.rows().get(0)).hasSize(DeviceExport.COLUMNS.size()).element(1).isEqualTo("PC-000");
        ArgumentCaptor<AuditRecord> record = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(session), record.capture());
        assertThat(record.getValue().action()).isEqualTo("device.exported");
        assertThat(record.getValue().details()).containsEntry("rows", "201").containsEntry("state", "active");
    }

    @Test
    void noDevicesGiveAnEmptyTableThatIsStillRecorded() {
        when(session.query(contains("FROM app.device d"), any(Object[].class))).thenReturn(List.of());
        assertThat(export.export(DeviceTestSupport.principal(OWNER), filter(null), "r-1", null).orElseThrow().rows())
                .isEmpty();
        verify(audit).recordInOrganization(eq(session), any());
    }

    @Test
    void withoutDataExportOrDeviceReadNothingIsRead() {
        assertThat(export.export(DeviceTestSupport.principal(DeviceTestSupport.READ_ONLY), filter(null), "r", null))
                .isEmpty();
        assertThat(export.export(DeviceTestSupport.principal(Set.of("data.export")), filter(null), "r", null))
                .isEmpty();
        verifyNoInteractions(storage, audit);
    }

    @Test
    void anUnknownFilterValueIsRefusedBeforeAnythingIsRecorded() {
        assertThatThrownBy(() -> export.export(DeviceTestSupport.principal(OWNER), filter("lost"), "r", null))
                .isInstanceOf(uz.classguard.organization.api.InvalidInput.class);
        verify(audit, never()).recordInOrganization(any(), any());
    }
}
