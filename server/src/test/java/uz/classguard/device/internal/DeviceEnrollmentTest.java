package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.StoredAuditRecord;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.device.api.DeviceRegistration.NewDevice;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageSession;

/** Device creation by enrollment (FR-DEV-002/3, FR-DEV-006, AC-05.2) with storage and audit replaced. */
class DeviceEnrollmentTest {

    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
    /** The database clock, 7 minutes ahead of the server: beyond the 5 minutes of the insert policies (0020). */
    private static final Instant DATABASE_NOW = NOW.plus(Duration.ofMinutes(7));
    private static final OrganizationId ORG = new OrganizationId(UUID.randomUUID());
    private static final String FINGERPRINT = "0123456789abcdef".repeat(4);
    private final AuditLog audit = mock(AuditLog.class);
    private final StorageSession session = mock(StorageSession.class);
    private final DeviceEnrollment enrollment = new DeviceEnrollment(audit);
    private final List<Object[]> statements = new ArrayList<>();
    private final List<AuditRecord> records = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(session.organization()).thenReturn(Optional.of(ORG));
        when(session.queryOne("SELECT now() AS now")).thenReturn(Optional.of(new Row(Map.of("now", DATABASE_NOW))));
        doAnswer(i -> {
            Object[] all = new Object[] {i.getArgument(0), i.getRawArguments()[1]};
            statements.add(all);
            return 1;
        }).when(session).update(anyString(), any(Object[].class));
        doAnswer(i -> {
            records.add(i.getArgument(1));
            return mock(StoredAuditRecord.class);
        }).when(audit).recordInOrganization(any(), any());
    }

    private static NewDevice facts(String name, String os, String version, String agent, String protection) {
        return new NewDevice(name, os, version, agent, FINGERPRINT, protection);
    }

    @Test
    void aPendingCorporateDeviceWithItsCredentialHistoryAndRecord() {
        DeviceRegistration.Registered registered = enrollment.registerPending(session,
                facts("  PC-101 ", "linux", "24.04", "0.1.0", "file"), NOW,
                DeviceRegistration.Enrollment.token(UUID.randomUUID()), "r-1", "192.0.2.1");

        assertThat(registered.fingerprint()).isEqualTo(FINGERPRINT);
        // The stored times and the answer follow the database clock, never the server's (0020).
        assertThat(registered.credentialExpiresAt()).isEqualTo(DATABASE_NOW.plus(Duration.ofDays(90)));
        assertThat(statements).hasSize(3);
        assertThat((String) statements.get(0)[0]).startsWith("INSERT INTO app.device (")
                .contains("'pending', 'corporate'");
        Object[] device = (Object[]) statements.get(0)[1];
        assertThat(device[0]).isEqualTo(ORG);
        assertThat(device[1]).isEqualTo(registered.deviceId());
        assertThat(device[2]).isEqualTo("PC-101");
        assertThat((String) statements.get(1)[0]).startsWith("INSERT INTO app.device_credential");
        assertThat(device).contains(DATABASE_NOW).doesNotContain(NOW);
        assertThat((Object[]) statements.get(1)[1]).contains(FINGERPRINT, "file", DATABASE_NOW).doesNotContain(NOW);
        assertThat((Object[]) statements.get(2)[1]).contains(DATABASE_NOW).doesNotContain(NOW);
        assertThat((String) statements.get(2)[0]).startsWith("INSERT INTO app.device_event");
        assertThat(records).hasSize(1);
        AuditRecord r = records.get(0);
        assertThat(r.action()).isEqualTo("device.enrolled");
        assertThat(r.actorKind()).isEqualTo(ActorKind.DEVICE);
        assertThat(r.targetId()).isEqualTo(registered.deviceId());
        assertThat(r.details()).containsEntry("state", "pending").containsEntry("ownership", "corporate");
        assertThat(r.toString()).doesNotContain(FINGERPRINT);
    }

    @Test
    void factsAreCheckedAndNamed() {
        assertThat(enrollment.check(facts("PC", "windows", " ", "1.2.3-rc1", null)).osVersion()).isNull();
        String[][] bad = {
            {null, "linux", null, "1", null, "name"}, {" ", "linux", null, "1", null, "name"},
            {"a".repeat(256), "linux", null, "1", null, "name"}, {"PC\u0007", "linux", null, "1", null, "name"},
            {"PC", "android", null, "1", null, "os"}, {"PC", null, null, "1", null, "os"},
            {"PC", "linux", "x".repeat(101), "1", null, "osVersion"},
            {"PC", "linux", null, null, null, "agentVersion"}, {"PC", "linux", null, "1 0", null, "agentVersion"},
            {"PC", "linux", null, "1", "TPM", "keyProtection"},
        };
        for (String[] b : bad) {
            assertThatThrownBy(() -> enrollment.check(facts(b[0], b[1], b[2], b[3], b[4])))
                    .isInstanceOf(DeviceRegistration.InvalidFact.class)
                    .satisfies(e -> assertThat(((DeviceRegistration.InvalidFact) e).field()).isEqualTo(b[5]));
        }
        assertThatThrownBy(() -> enrollment.check(new NewDevice("PC", "linux", null, "1", "abc", null)))
                .isInstanceOf(DeviceRegistration.InvalidFact.class);
    }

    @Test
    void outsideAnOrganizationNothingIsCreated() {
        when(session.organization()).thenReturn(Optional.empty());
        assertThatThrownBy(() -> enrollment.registerPending(session, facts("PC", "linux", null, "1", null), NOW,
                DeviceRegistration.Enrollment.token(UUID.randomUUID()), null, null)).isInstanceOf(IllegalStateException.class);
        assertThat(statements).isEmpty();
    }
}
