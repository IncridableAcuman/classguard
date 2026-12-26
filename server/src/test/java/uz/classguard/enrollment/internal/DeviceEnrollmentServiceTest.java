package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.audit.api.StoredAuditRecord;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AgentKey;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/**
 * FR-DEV-002 with D-110 A, D-156, D-159, D-160 (and the rule proposed for PA-11) without a database. The SQL, table
 * checks, lookups and rights were checked on native PostgreSQL 18 and in the native end-to-end run.
 */
class DeviceEnrollmentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00.123456Z");
    private static final OrganizationId ORG = new OrganizationId(UUID.fromString("22222222-2222-2222-2222-222222222222"));
    private static final UUID TOKEN_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID DEVICE = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final String TOKEN = "A".repeat(43);
    private static final String ADDRESS = "192.0.2.10";
    private static final DeviceRegistration.Facts FACTS = new DeviceRegistration.Facts("lab-pc-01", "linux",
            "Ubuntu 24.04.1 LTS", "0.1.0", "file");

    private final Storage storage = mock(Storage.class);
    private final StorageSession platform = mock(StorageSession.class);
    private final StorageSession organization = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final DeviceRegistration devices = mock(DeviceRegistration.class);
    private boolean storageState;
    private final DeviceEnrollmentService service = new DeviceEnrollmentService(storage, audit, () -> storageState,
            devices, Clock.fixed(NOW, ZoneOffset.UTC));
    private final AgentKey key = newKey();
    private final List<String> updates = new ArrayList<>();
    private final List<OrganizationId> organizations = new ArrayList<>();

    private static AgentKey newKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return AgentKey.of(generator.generateKeyPair().getPublic().getEncoded());
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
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
        doAnswer(i -> ((Work<Object>) i.getArgument(1)).run(platform)).when(storage).inPlatform(any(), any());
        doAnswer(i -> {
            organizations.add(i.getArgument(0));
            return ((Work<Object>) i.getArgument(2)).run(organization);
        }).when(storage).inOrganization(any(), any(), any());
        when(platform.queryOne(contains("lookup.enrollment_token"), any(Object[].class)))
                .thenReturn(Optional.of(row("organization_id", ORG.value(), "token_id", TOKEN_ID)));
        when(organization.queryOne(contains("lookup.device_credential"), any(Object[].class)))
                .thenReturn(Optional.empty());
        doAnswer(i -> {
            updates.add(i.getArgument(0));
            return 1;
        }).when(organization).update(anyString(), any(Object[].class));
        when(audit.recordFailureWithinLimit(any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(Optional.of(mock(StoredAuditRecord.class)));
        when(devices.register(eq(organization), eq(FACTS), anyString(), eq(NOW)))
                .thenAnswer(i -> new DeviceRegistration.Enrolled(DEVICE, "lab-pc-01", i.getArgument(2),
                        NOW.plus(DeviceRegistration.CREDENTIAL_LIFETIME)));
    }

    private void token(String state, Instant usedAt, UUID device) {
        when(organization.queryOne(contains("FROM app.enrollment_token WHERE id = ? FOR UPDATE"),
                any(Object[].class))).thenReturn(Optional.of(row("state", state, "label", "Room 12",
                        "expires_at", NOW.plusSeconds(3600), "used_at", usedAt, "device_id", device)));
    }

    private void expiredToken() {
        when(organization.queryOne(contains("FROM app.enrollment_token WHERE id = ? FOR UPDATE"),
                any(Object[].class))).thenReturn(Optional.of(row("state", "open", "label", null,
                        "expires_at", NOW.minusSeconds(1), "used_at", null, "device_id", null)));
    }

    private DeviceEnrollmentService.Result enroll(String token, AgentKey bodyKey) {
        return service.enroll(key, new DeviceEnrollmentService.Request(token,
                Base64.getEncoder().encodeToString(bodyKey.publicKey()), FACTS), "req-1", ADDRESS);
    }

    private DeviceEnrollmentService.Result enroll() {
        return enroll(TOKEN, key);
    }

    private AuditRecord refusal(StorageSession session) {
        ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordFailureWithinLimit(eq(session), captor.capture(), eq(200), eq(2000));
        AuditRecord record = captor.getValue();
        assertThat(record.action()).isEqualTo("enrollment.refused");
        assertThat(record.result()).isEqualTo(AuditResult.REFUSED);
        assertThat(record.networkAddress()).isEqualTo(ADDRESS);
        noSecretIn(record);
        return record;
    }

    private void noSecretIn(AuditRecord record) {
        String text = record.toString() + record.details();
        assertThat(text).doesNotContain(TOKEN).doesNotContain(TokenSecrets.hash(TOKEN))
                .doesNotContain(Base64.getEncoder().encodeToString(key.publicKey()));
    }

    @Test
    void anOpenTokenCreatesAPendingDeviceWithTheConnectionKeyInTheTokensOrganization() {
        token("open", null, null);
        DeviceEnrollmentService.Result result = enroll();

        assertThat(result).isEqualTo(new DeviceEnrollmentService.Result.Enrolled(DEVICE, key.fingerprint(),
                NOW.plus(Duration.ofDays(90)), false));
        assertThat(organizations).containsOnly(ORG);
        verify(platform).queryOne(contains("lookup.enrollment_token"), eq(TokenSecrets.hash(TOKEN)));
        verify(devices).register(organization, FACTS, key.fingerprint(), NOW);
        assertThat(updates).singleElement().asString().contains("SET state = 'used', used_at = ?, device_id = ?")
                .contains("AND state = 'open'");
        ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit, org.mockito.Mockito.times(2)).recordInOrganization(eq(organization), captor.capture());
        assertThat(captor.getAllValues()).extracting(AuditRecord::action)
                .containsExactly("enrollment.token_used", "device.enrolled");
        AuditRecord enrolled = captor.getAllValues().get(1);
        assertThat(enrolled.actorKind()).isEqualTo(ActorKind.DEVICE);
        assertThat(enrolled.targetId()).isEqualTo(DEVICE);
        assertThat(enrolled.details()).containsEntry("token_id", TOKEN_ID.toString())
                .containsEntry("key_protection", "file");
        captor.getAllValues().forEach(this::noSecretIn);
    }

    @Test
    void theFactsAreCheckedBeforeTheTokenIsLookedAt() {
        DeviceRegistration.Facts bad = new DeviceRegistration.Facts("lab-pc-01", "android", null, "0.1.0", "file");
        assertThatThrownBy(() -> service.enroll(key, new DeviceEnrollmentService.Request(TOKEN,
                Base64.getEncoder().encodeToString(key.publicKey()), bad), "r", ADDRESS))
                .isInstanceOf(EnrollmentInvalid.class).extracting("field").isEqualTo("os");
        assertThatThrownBy(() -> service.enroll(key, new DeviceEnrollmentService.Request(TOKEN, "not base64!",
                FACTS), "r", ADDRESS)).isInstanceOf(EnrollmentInvalid.class).extracting("field")
                .isEqualTo("publicKey");
        verifyNoInteractions(storage, audit, devices);
    }

    @Test
    void aMalformedOrUnknownTokenIsRefusedAndRecordedInThePlatformLog() {
        assertThat(enroll("short", key)).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(platform).details()).containsEntry("reason", "unknown");
        verify(platform, never()).queryOne(contains("lookup.enrollment_token"), any(Object[].class));

        when(platform.queryOne(contains("lookup.enrollment_token"), any(Object[].class)))
                .thenReturn(Optional.empty());
        org.mockito.Mockito.clearInvocations(audit);
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        AuditRecord record = refusal(platform);
        assertThat(record.details()).containsEntry("reason", "unknown");
        assertThat(record.targetId()).isNull();
        assertThat(organizations).isEmpty();
    }

    @Test
    void aBodyKeyThatIsNotTheConnectionKeyIsRefused() {
        token("open", null, null);
        assertThat(enroll(TOKEN, newKey())).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        AuditRecord record = refusal(organization);
        assertThat(record.details()).containsEntry("reason", "key_mismatch");
        assertThat(record.targetId()).isEqualTo(TOKEN_ID);
        verifyNoInteractions(devices);
    }

    @Test
    void cancelledAndExpiredTokensAreRefusedTheSameWay() {
        token("cancelled", null, null);
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(organization).details()).containsEntry("reason", "cancelled");

        org.mockito.Mockito.clearInvocations(audit);
        expiredToken();
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(organization).details()).containsEntry("reason", "expired");
        verify(devices, never()).register(any(), any(), anyString(), any());
    }

    @Test
    void aKeyThatIsAlreadyACredentialIsRefused() {
        token("open", null, null);
        when(organization.queryOne(contains("lookup.device_credential"), any(Object[].class)))
                .thenReturn(Optional.of(row("device_id", UUID.randomUUID())));
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(organization).details()).containsEntry("reason", "key_in_use");
        verify(devices, never()).register(any(), any(), anyString(), any());
    }

    @Test
    void aParallelUseOfTheSameKeyEndsAsARefusal() {
        token("open", null, null);
        when(devices.register(any(), any(), anyString(), any())).thenThrow(new StorageException.Conflict(null));
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(organization).details()).containsEntry("reason", "key_in_use");
    }

    @Test
    void theSameTokenAndKeyWithin24HoursGiveTheSameDevice() {
        token("used", NOW.minus(Duration.ofHours(23)), DEVICE);
        when(devices.find(organization, DEVICE)).thenReturn(Optional.of(new DeviceRegistration.Existing(DEVICE,
                "lab-pc-01", "pending", key.fingerprint(), NOW.plus(Duration.ofDays(89)), false)));
        assertThat(enroll()).isEqualTo(new DeviceEnrollmentService.Result.Enrolled(DEVICE, key.fingerprint(),
                NOW.plus(Duration.ofDays(89)), true));
        ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audit).recordInOrganization(eq(organization), captor.capture());
        assertThat(captor.getValue().action()).isEqualTo("enrollment.repeated");
        verify(devices, never()).register(any(), any(), anyString(), any());
        assertThat(updates).isEmpty();
    }

    @Test
    void aUsedTokenWithAnotherKeyIsRefused() {
        token("used", NOW.minusSeconds(60), DEVICE);
        when(devices.find(organization, DEVICE)).thenReturn(Optional.of(new DeviceRegistration.Existing(DEVICE,
                "lab-pc-01", "pending", newKey().fingerprint(), NOW.plus(Duration.ofDays(89)), false)));
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(organization).details()).containsEntry("reason", "used");
    }

    @Test
    void theSameKeyAfter24HoursIsRefusedAsExpired() {
        token("used", NOW.minus(Duration.ofHours(24)), DEVICE);
        when(devices.find(organization, DEVICE)).thenReturn(Optional.of(new DeviceRegistration.Existing(DEVICE,
                "lab-pc-01", "active", key.fingerprint(), NOW.plus(Duration.ofDays(89)), false)));
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(organization).details()).containsEntry("reason", "expired");
    }

    /** PA-11 (proposed rule): a revoked or retired device never gets its credential back by repeating. */
    @Test
    void aRevokedDeviceCannotRepeatItsEnrollment() {
        token("used", NOW.minusSeconds(60), DEVICE);
        when(devices.find(organization, DEVICE)).thenReturn(Optional.of(new DeviceRegistration.Existing(DEVICE,
                "lab-pc-01", "revoked", key.fingerprint(), NOW.plus(Duration.ofDays(89)), true)));
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        assertThat(refusal(organization).details()).containsEntry("reason", "device_ended");
    }

    @Test
    void refusalsAboveTheLimitOfSingleRecordsAreCounted() {
        token("cancelled", null, null);
        when(audit.recordFailureWithinLimit(any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(Optional.empty());
        assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        verify(audit).count(organization, CountedKind.ENROLLMENT_REFUSED, null);
    }

    @Test
    void tenRefusalsFromOneAddressGive429WithAWaitingTime() {
        token("cancelled", null, null);
        for (int i = 0; i < FailureLimit.MAX_FAILURES; i++) {
            assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Refused.class);
        }
        DeviceEnrollmentService.Result limited = enroll();
        assertThat(limited).isInstanceOf(DeviceEnrollmentService.Result.Limited.class);
        assertThat(((DeviceEnrollmentService.Result.Limited) limited).retryAfterSeconds()).isPositive();
        // A refused attempt during the waiting time touches neither the database nor the audit log.
        verify(audit, org.mockito.Mockito.times(FailureLimit.MAX_FAILURES))
                .recordFailureWithinLimit(any(), any(), any(Integer.class), any(Integer.class));
    }

    @Test
    void successesDoNotUseUpTheLimit() {
        token("open", null, null);
        for (int i = 0; i < 20; i++) {
            assertThat(enroll()).isInstanceOf(DeviceEnrollmentService.Result.Enrolled.class);
        }
    }

    @Test
    void theStorageStateRefusesEnrollmentBeforeAnyLookup() {
        storageState = true;
        assertThatThrownBy(this::enroll).isInstanceOf(StorageException.StorageFull.class);
        verifyNoInteractions(storage, audit, devices);
    }

    @Test
    void theRequestNeverShowsTheToken() {
        assertThat(new DeviceEnrollmentService.Request(TOKEN, "k", FACTS).toString()).doesNotContain(TOKEN);
    }

    @Test
    void onlyReadAccessIsUsedForTheLookup() {
        token("open", null, null);
        enroll();
        verify(storage).inPlatform(eq(Access.READ_ONLY), any());
        verify(storage).inOrganization(eq(ORG), eq(Access.READ_WRITE), any());
    }
}
