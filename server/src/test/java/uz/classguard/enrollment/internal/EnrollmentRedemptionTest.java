package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.CountedKind;
import uz.classguard.audit.api.FailureFamily;
import uz.classguard.audit.api.StoredAuditRecord;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.SlidingWindowLimit;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;
import uz.classguard.support.DeviceKeyMaterial;

/**
 * FR-DEV-002, D-159, D-160 and PA-11 without a database: the decisions of the redemption with storage, audit and the
 * device module replaced. The SQL, rights and row rules are checked on native PostgreSQL by the end-to-end run
 * (M4_1_ENROLLMENT.md); the Docker database tests are deferred.
 */
class EnrollmentRedemptionTest {

    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00.123456Z");
    private static final OrganizationId ORG = new OrganizationId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
    private static final String TOKEN = "q2H1y9bW0cXnU4mJ7sPzA6kLrT3vE8dFgYhNiOoQwKs";
    private static final String ADDRESS = "192.0.2.10";

    @TempDir
    static Path directory;
    private static DeviceKeyMaterial.Key key;
    private static DeviceKeyMaterial.Key otherKey;

    private final Storage storage = mock(Storage.class);
    private final StorageSession organization = mock(StorageSession.class);
    private final StorageSession platform = mock(StorageSession.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final DeviceRegistration devices = mock(DeviceRegistration.class);
    private boolean storageState;
    private boolean overLimit;
    private SlidingWindowLimit limit;
    private EnrollmentRedemption redemption;
    private final UUID tokenId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();
    private Row tokenRow;
    private String organizationState = "active";
    private final List<AuditRecord> failures = new ArrayList<>();
    private final List<AuditRecord> records = new ArrayList<>();
    private final List<String> updates = new ArrayList<>();
    private final List<Boolean> failuresInPlatform = new ArrayList<>();

    @BeforeAll
    static void keys() {
        DeviceKeyMaterial material = new DeviceKeyMaterial(directory);
        key = material.p256();
        otherKey = material.p256();
    }

    private static Row row(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return new Row(values);
    }

    private Row token(String state, Instant usedAt, UUID device) {
        return row("state", state, "label", "Lab", "expires_at", NOW.plus(Duration.ofHours(20)), "used_at", usedAt,
                "device_id", device);
    }

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        limit = new SlidingWindowLimit(EnrollmentRedemption.FAILURES, EnrollmentRedemption.FAILURE_WINDOW, 1000,
                Clock.fixed(NOW, ZoneOffset.UTC));
        redemption = new EnrollmentRedemption(storage, audit, () -> storageState, devices, limit,
                Clock.fixed(NOW, ZoneOffset.UTC));
        tokenRow = token("open", null, null);
        doAnswer(i -> {
            assertThat((OrganizationId) i.getArgument(0)).isEqualTo(ORG);
            return ((Work<Object>) i.getArgument(2)).run(organization);
        }).when(storage).inOrganization(any(), any(), any());
        doAnswer(i -> ((Work<Object>) i.getArgument(1)).run(platform)).when(storage).inPlatform(any(), any());
        when(platform.queryOne(contains("lookup.enrollment_token"), any(Object[].class))).thenAnswer(i -> {
            Object hash = ((Object[]) i.getRawArguments()[1])[0];
            return TokenSecrets.hash(TOKEN).equals(hash) ? Optional.of(row("organization_id", ORG.value(),
                    "token_id", tokenId)) : Optional.empty();
        });
        when(organization.queryOne(contains("FOR UPDATE"), any(Object[].class)))
                .thenAnswer(i -> Optional.ofNullable(tokenRow));
        when(organization.queryOne(contains("FROM app.organization"), any(Object[].class)))
                .thenAnswer(i -> Optional.of(row("state", organizationState)));
        when(organization.queryOne(contains("SELECT label FROM app.enrollment_token"), any(Object[].class)))
                .thenAnswer(i -> Optional.of(row("label", "Lab")));
        when(organization.queryOne(contains("SELECT name FROM app.device"), any(Object[].class)))
                .thenAnswer(i -> Optional.of(row("name", "PC-1")));
        when(organization.organization()).thenReturn(Optional.of(ORG));
        doAnswer(i -> {
            updates.add(i.getArgument(0));
            return 1;
        }).when(organization).update(anyString(), any(Object[].class));
        when(devices.check(any())).thenAnswer(i -> i.getArgument(0));
        when(devices.registerPending(any(), any(), any(), any(), any(), any())).thenAnswer(i -> {
            DeviceRegistration.NewDevice facts = i.getArgument(1);
            return new DeviceRegistration.Registered(deviceId, facts.fingerprint(),
                    NOW.plus(DeviceRegistration.CREDENTIAL_LIFETIME));
        });
        doAnswer(i -> {
            AuditRecord r = i.getArgument(1);
            failures.add(r);
            failuresInPlatform.add(i.getArgument(0) == platform);
            return overLimit ? Optional.empty() : Optional.of(mock(StoredAuditRecord.class));
        }).when(audit).recordFailureWithinLimit(any(), any(), eq(FailureFamily.ENROLLMENT), anyInt(), anyInt());
        doAnswer(i -> {
            records.add(i.getArgument(1));
            return mock(StoredAuditRecord.class);
        }).when(audit).recordInOrganization(any(), any());
    }

    private EnrollmentRedemption.Request request(String token, DeviceKeyMaterial.Key k) {
        return new EnrollmentRedemption.Request(token, k.publicKeyBase64(), "PC-1", "linux", "24.04", "0.1.0",
                "file");
    }

    private EnrollmentRedemption.Outcome redeem(String token, DeviceKeyMaterial.Key body, DeviceKeyMaterial.Key tls) {
        return redemption.redeem(request(token, body), tls == null ? null : new X509Certificate[] {tls.certificate()},
                ADDRESS, "r-1");
    }

    private String fingerprint(DeviceKeyMaterial.Key k) {
        return DeviceKeys.fingerprint(k.certificate().getPublicKey());
    }

    private String onlyRefusalReason() {
        assertThat(failures).hasSize(1);
        AuditRecord r = failures.get(0);
        assertThat(r.action()).isEqualTo("enrollment.refused");
        assertThat(r.actorKind()).isEqualTo(ActorKind.DEVICE);
        assertThat(r.networkAddress()).isEqualTo(ADDRESS);
        assertThat(r.toString()).doesNotContain(TOKEN).doesNotContain(TokenSecrets.hash(TOKEN))
                .doesNotContain(key.publicKeyBase64()).doesNotContain(fingerprint(key));
        return r.details().get("reason");
    }

    @Test
    void anOpenTokenCreatesThePendingDeviceAndIsUsedInTheSameTransaction() {
        EnrollmentRedemption.Outcome outcome = redeem(TOKEN, key, key);

        assertThat(outcome).isEqualTo(new EnrollmentRedemption.Outcome.Enrolled(deviceId, fingerprint(key),
                NOW.plus(Duration.ofDays(90)), false));
        ArgumentCaptor<DeviceRegistration.NewDevice> facts = ArgumentCaptor.forClass(DeviceRegistration.NewDevice.class);
        verify(devices).registerPending(eq(organization), facts.capture(), eq(NOW),
                eq(DeviceRegistration.Enrollment.token(tokenId)), eq("r-1"),
                eq(ADDRESS));
        assertThat(facts.getValue().fingerprint()).isEqualTo(fingerprint(key));
        assertThat(updates).anyMatch(u -> u.startsWith("UPDATE app.enrollment_token SET state = 'used'"));
        assertThat(records).extracting(AuditRecord::action).containsExactly("enrollment.token_used");
        assertThat(records.get(0).targetId()).isEqualTo(tokenId);
        assertThat(records.get(0).details()).containsEntry("device_id", deviceId.toString());
        assertThat(failures).isEmpty();
        verify(storage).inOrganization(eq(ORG), eq(Access.READ_WRITE), any());
    }

    @Test
    void anUnknownTokenIsRefusedAndRecordedInThePlatformLog() {
        assertThat(redeem("x".repeat(43), key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("unknown");
        assertThat(failuresInPlatform).containsExactly(true);
        assertThat(failures.get(0).targetId()).isNull();
        // A value of the wrong form is not even looked up, and is refused the same way.
        failures.clear();
        assertThat(redeem("short", key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(redeem(null, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        verify(devices, never()).registerPending(any(), any(), any(), any(), any(), any());
    }

    @Test
    void endedTokensAreRefusedWithTheirReasonInTheTokensOrganization() {
        tokenRow = token("cancelled", null, null);
        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("cancelled");
        assertThat(failuresInPlatform).containsExactly(false);
        assertThat(failures.get(0).targetId()).isEqualTo(tokenId);

        failures.clear();
        tokenRow = row("state", "open", "label", null, "expires_at", NOW, "used_at", null, "device_id", null);
        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("expired");

        failures.clear();
        tokenRow = token("open", null, null);
        organizationState = "suspended";
        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("organization_suspended");
        verify(devices, never()).registerPending(any(), any(), any(), any(), any(), any());
    }

    @Test
    void theKeyMustBeTheKeyOfTheConnection() {
        // AT-126: a public key without its private key (the connection proved another key, or none).
        assertThat(redeem(TOKEN, key, otherKey)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("key_not_proven");
        failures.clear();
        assertThat(redeem(TOKEN, key, null)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("key_not_proven");
        verify(devices, never()).registerPending(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aKeyThatIsAlreadyACredentialEndsAsARefusalOnlyOnTheUniqueKey() {
        // No lookup across organizations (plan §5): the UNIQUE fingerprint (23505) is the only guard, also in parallel.
        org.mockito.Mockito.doThrow(new StorageException.Conflict("23505")).when(devices)
                .registerPending(any(), any(), any(), any(), any(), any());
        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("key_in_use");
        // A deadlock is not a refusal: it stays a storage failure.
        org.mockito.Mockito.doThrow(new StorageException.Conflict("40P01")).when(devices)
                .registerPending(any(), any(), any(), any(), any(), any());
        assertThatThrownBy(() -> redeem(TOKEN, key, key)).isInstanceOf(StorageException.Conflict.class);
    }

    @Test
    void aRepeatWithTheSameKeyWithin24HoursGivesTheSameDevice() {
        tokenRow = token("used", NOW.minus(Duration.ofHours(2)), deviceId);
        when(devices.present(organization, deviceId, fingerprint(key), NOW)).thenReturn(Optional.of(
                new DeviceRegistration.Present(deviceId, "pending", true, NOW.plus(Duration.ofDays(89)))));

        EnrollmentRedemption.Outcome outcome = redeem(TOKEN, key, key);

        assertThat(outcome).isEqualTo(new EnrollmentRedemption.Outcome.Enrolled(deviceId, fingerprint(key),
                NOW.plus(Duration.ofDays(89)), true));
        // D-160 proposal (plan §7 item 4): a repeat creates no audit record.
        assertThat(records).isEmpty();
        verify(devices, never()).registerPending(any(), any(), any(), any(), any(), any());
        assertThat(updates).isEmpty();
    }

    @Test
    void anotherKeyALateRepeatAndARevokedDeviceAreRefused() {
        tokenRow = token("used", NOW.minus(Duration.ofHours(2)), deviceId);
        // FR-DEV-002/5: the same token with another key.
        when(devices.present(organization, deviceId, fingerprint(otherKey), NOW)).thenReturn(Optional.of(
                new DeviceRegistration.Present(deviceId, "pending", false, null)));
        assertThat(redeem(TOKEN, otherKey, otherKey)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("used");

        // After 24 hours (D-160): refused as used.
        failures.clear();
        tokenRow = token("used", NOW.minus(Duration.ofHours(24)), deviceId);
        when(devices.present(organization, deviceId, fingerprint(key), NOW)).thenReturn(Optional.of(
                new DeviceRegistration.Present(deviceId, "active", true, NOW.plus(Duration.ofDays(89)))));
        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("used");

        // PA-11: a revoked (or retired) device never gets its credential back by repeating.
        for (String state : List.of("revoked", "retired")) {
            failures.clear();
            tokenRow = token("used", NOW.minus(Duration.ofHours(1)), deviceId);
            when(devices.present(organization, deviceId, fingerprint(key), NOW)).thenReturn(Optional.of(
                    new DeviceRegistration.Present(deviceId, state, false, null)));
            assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
            assertThat(onlyRefusalReason()).isEqualTo("revoked");
        }
        assertThat(records).isEmpty();
    }

    @Test
    void theEleventhFailureFromOneNetworkIsLimitedBeforeAnyWork() {
        for (int i = 0; i < EnrollmentRedemption.FAILURES; i++) {
            assertThat(redeem("y".repeat(43), key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        }
        EnrollmentRedemption.Outcome limited = redeem(TOKEN, key, key);
        assertThat(limited).isInstanceOf(EnrollmentRedemption.Outcome.Limited.class);
        assertThat(((EnrollmentRedemption.Outcome.Limited) limited).waitingTime()).isEqualTo(Duration.ofMinutes(15));
        assertThat(failures).hasSize(EnrollmentRedemption.FAILURES);
        verify(devices, never()).registerPending(any(), any(), any(), any(), any(), any());
        // D-160 Q7: the limited attempt is only counted, in the platform window (audit 2026-12-26).
        verify(audit).count(platform, CountedKind.ENROLLMENT_REFUSED, null);
        // Another network is not affected.
        assertThat(redemption.redeem(request(TOKEN, key), new X509Certificate[] {key.certificate()}, "198.51.100.1",
                "r-2")).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
    }

    /** Plan §6 (audit 2026-12-26): a full limit table answers 503 before any lookup or record. */
    @Test
    void aFullLimitTableIsOverloadedNotLimited() {
        EnrollmentRedemption small = new EnrollmentRedemption(storage, audit, () -> storageState, devices,
                new SlidingWindowLimit(EnrollmentRedemption.FAILURES, EnrollmentRedemption.FAILURE_WINDOW, 1,
                        Clock.fixed(NOW, ZoneOffset.UTC)), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(small.redeem(request("y".repeat(43), key), new X509Certificate[] {key.certificate()}, ADDRESS,
                "r-1")).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        EnrollmentRedemption.Outcome full = small.redeem(request(TOKEN, key), new X509Certificate[] {
            key.certificate()}, "198.51.100.7", "r-2");
        assertThat(full).isEqualTo(new EnrollmentRedemption.Outcome.Overloaded(EnrollmentRedemption.FAILURE_WINDOW));
        verify(devices, never()).registerPending(any(), any(), any(), any(), any(), any());
    }

    @Test
    void successesAndInvalidFactsDoNotCountForTheLimit() {
        for (int i = 0; i < 15; i++) {
            assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
            assertThat(redemption.redeem(new EnrollmentRedemption.Request(TOKEN, "bad", "PC", "linux", null, "1",
                    null), null, ADDRESS, "r")).isEqualTo(new EnrollmentRedemption.Outcome.Invalid("publicKey"));
        }
    }

    @Test
    void aRepeatIsASuccessAndDoesNotCountForTheLimit() {
        // Found in the M4-1 end-to-end run: an agent that repeats after a lost answer must not use up its limit.
        tokenRow = token("used", NOW.minus(Duration.ofHours(2)), deviceId);
        when(devices.present(organization, deviceId, fingerprint(key), NOW)).thenReturn(Optional.of(
                new DeviceRegistration.Present(deviceId, "pending", true, NOW.plus(Duration.ofDays(89)))));
        for (int i = 0; i < 15; i++) {
            assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Enrolled.class);
        }
        assertThat(failures).isEmpty();
    }

    /** D-163 condition 2 (register §1.25): the address limit stays in force for a repeat. */
    @Test
    void aRepeatFromALimitedNetworkIsLimitedBeforeAnyWork() {
        for (int i = 0; i < EnrollmentRedemption.FAILURES; i++) {
            assertThat(redeem("y".repeat(43), key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        }
        tokenRow = token("used", NOW.minus(Duration.ofHours(2)), deviceId);
        when(devices.present(organization, deviceId, fingerprint(key), NOW)).thenReturn(Optional.of(
                new DeviceRegistration.Present(deviceId, "pending", true, NOW.plus(Duration.ofDays(89)))));

        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Limited.class);
        verify(devices, never()).present(any(), any(), any(), any());
    }

    @Test
    void invalidFactsAre422BeforeTheTokenIsLookedUp() {
        when(devices.check(any())).thenThrow(new DeviceRegistration.InvalidFact("os"));
        assertThat(redeem(TOKEN, key, key)).isEqualTo(new EnrollmentRedemption.Outcome.Invalid("os"));
        verify(storage, never()).inPlatform(any(), any());
        assertThat(redemption.redeem(new EnrollmentRedemption.Request(TOKEN, otherKey.publicKeyBase64() + "x", "PC",
                "linux", null, "1", null), null, ADDRESS, "r")).isInstanceOf(EnrollmentRedemption.Outcome.Invalid.class);
    }

    @Test
    void theStorageStateRefusesEnrollmentBeforeAnyCheck() {
        storageState = true;
        assertThatThrownBy(() -> redeem(TOKEN, key, key)).isInstanceOf(StorageException.StorageFull.class);
        verify(storage, never()).inPlatform(any(), any());
        verify(storage, never()).inOrganization(any(), any(), any());
    }

    @Test
    void refusalsAboveTheRecordLimitAreCountedIntoTheSummary() {
        overLimit = true;
        tokenRow = token("cancelled", null, null);
        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        verify(audit).count(organization, CountedKind.ENROLLMENT_REFUSED, null);
        assertThat(redeem("z".repeat(43), key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        verify(audit).count(platform, CountedKind.ENROLLMENT_REFUSED, null);
    }

    @Test
    void aTokenDeletedAfterTheLookupIsUnknown() {
        tokenRow = null;
        assertThat(redeem(TOKEN, key, key)).isInstanceOf(EnrollmentRedemption.Outcome.Refused.class);
        assertThat(onlyRefusalReason()).isEqualTo("unknown");
    }

    @Test
    void theRequestNeverShowsTheTokenOrTheKey() {
        assertThat(request(TOKEN, key).toString()).doesNotContain(TOKEN).doesNotContain(key.publicKeyBase64());
    }
}
