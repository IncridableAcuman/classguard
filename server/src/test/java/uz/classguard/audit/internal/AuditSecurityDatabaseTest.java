package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Device map 13.7 and 13.9 against PostgreSQL: refusal records, security events, audit export. */
class AuditSecurityDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static AuditReading reading;
    private static AccessRefusalLog refusals;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        reading = new AuditReading(storage, audit);
        refusals = new AccessRefusalLog(storage, audit);
        a = organization("sec-a");
        b = organization("sec-b");
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal user(OrganizationId org, Set<String> permissions) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Aziza", UUID.randomUUID(), permissions,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static void record(OrganizationId org, String action, String targetName) {
        storage.inOrganization(org, Access.READ_WRITE, s -> {
            audit.recordInOrganization(s, new AuditRecord("r", ActorKind.USER, UUID.randomUUID(), "=cmd|' /C calc'!A0",
                    "192.0.2.9", action, AuditResult.SUCCESS, "user", UUID.randomUUID(), targetName,
                    new TreeMap<>()));
            return null;
        });
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void aRefusalIsRecordedOncePerUserRouteAndReasonInAnHour() {
        ConsolePrincipal reader = user(a, Set.of("device.read"));
        refusals.refused(reader, "GET /api/v1/audit-events", "permission_missing", "192.0.2.1", "r1");
        refusals.refused(reader, "GET /api/v1/audit-events", "permission_missing", "192.0.2.1", "r2");
        refusals.refused(reader, "GET /api/v1/groups", "scope_insufficient", "192.0.2.1", "r3");
        assertThat(sql("SELECT string_agg(result || ':' || (details ->> 'route') || ':' || (details ->> 'reason'),"
                + " ' / ' ORDER BY position) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action = 'access.refused' AND actor_id = '" + reader.actor() + "';"))
                .isEqualTo("refused:GET /api/v1/audit-events:permission_missing"
                        + " / refused:GET /api/v1/groups:scope_insufficient");
    }

    @Test
    void securityEventsCountTheirActionsOfTheOwnOrganizationOnly() {
        OrganizationId org = organization("sec-c");
        record(org, "signin.failed", "a@x.org");
        record(org, "signin.failed", "a@x.org");
        record(org, "device.suspected_copy", "PC-1");
        record(org, "user.changed", "b@x.org");
        record(b, "signin.failed", "z@x.org");

        AuditReading.SecuritySummary summary = reading.security(user(org, Set.of("audit.read")), 7, "r", null);
        assertThat(summary.counts()).containsEntry("signin.failed", 2L).containsEntry("device.suspected_copy", 1L)
                .containsEntry("access.refused", 0L).doesNotContainKey("user.changed");
        assertThat(summary.recent()).extracting(AuditReading.Entry::action)
                .containsExactly("device.suspected_copy", "signin.failed", "signin.failed");
        assertThatThrownBy(() -> reading.security(user(org, Set.of("audit.read")), 91, "r", null))
                .isInstanceOf(AuditReading.InvalidFilter.class);
    }

    @Test
    void anExportHoldsTheFilteredRecordsAndIsRecordedFirst() {
        OrganizationId org = organization("sec-d");
        record(org, "user.invited", "one@x.org");
        record(org, "user.invited", "two@x.org");
        record(org, "group.created", "G");
        ConsolePrincipal owner = user(org, Set.of("audit.read", "data.export"));

        List<AuditReading.Entry> rows = reading.export(owner, new AuditReading.Filter(null, null, null, "user.invited",
                null, null, null), "r-exp", "192.0.2.4");
        assertThat(rows).extracting(AuditReading.Entry::targetName).containsExactly("two@x.org", "one@x.org");
        assertThat(sql("SELECT (details ->> 'records') || '|' || (details ->> 'action') FROM audit.organization_record"
                + " WHERE organization_id = '" + org.value() + "' AND action = 'audit.exported';"))
                .isEqualTo("2|user.invited");
        // Without data.export no export.
        assertThatThrownBy(() -> reading.export(user(org, Set.of("audit.read")), new AuditReading.Filter(null, null,
                null, null, null, null, null), "r", null)).isInstanceOf(IllegalStateException.class);
    }
}
