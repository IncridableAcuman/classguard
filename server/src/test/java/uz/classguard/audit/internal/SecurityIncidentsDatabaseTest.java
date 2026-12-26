package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Security incidents (device map 13.15, change file 0047) against PostgreSQL as the application account. */
class SecurityIncidentsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SecurityIncidents incidents;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        incidents = new SecurityIncidents(storage, audit, () -> false, java.time.Clock.systemUTC());
        a = organization("inc-a");
        b = organization("inc-b");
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

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static ConsolePrincipal user(OrganizationId org, String... permissions) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Sevara Security", UUID.randomUUID(),
                Set.of(permissions), Instant.now().plusSeconds(600), Instant.now());
    }

    private static SecurityIncidents.Detail done(SecurityIncidents.Result r) {
        assertThat(r).isInstanceOf(SecurityIncidents.Result.Done.class);
        return ((SecurityIncidents.Result.Done) r).detail();
    }

    private static String actions(OrganizationId org, UUID target) {
        return sql("SELECT coalesce(string_agg(action, ',' ORDER BY position), '-') FROM audit.organization_record"
                + " WHERE organization_id = '" + org.value() + "' AND target_id = '" + target + "';");
    }

    @Test
    void anIncidentIsOpenedFromASecurityEventHandledAndClosedWithEveryStepRecorded() {
        ConsolePrincipal admin = user(a, "audit.read");
        String event = sql("SELECT id FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' ORDER BY position LIMIT 1;");
        String eventAction = sql("SELECT action FROM audit.organization_record WHERE id = '" + event + "';");

        SecurityIncidents.Detail opened = done(incidents.open(admin, "  Many failed sign-ins  ", "From one network",
                "high", UUID.fromString(event), "r1", "10.0.0.5"));
        SecurityIncidents.Incident i = opened.incident();
        assertThat(i.title()).isEqualTo("Many failed sign-ins");
        assertThat(i.state()).isEqualTo("open");
        assertThat(i.severity()).isEqualTo("high");
        assertThat(i.sourceAction()).isEqualTo(eventAction);
        assertThat(i.sourceTime()).isNotNull();
        assertThat(i.openedByName()).isEqualTo("Sevara Security");
        assertThat(i.revision()).isEqualTo(1);

        SecurityIncidents.Detail investigating = done(incidents.change(admin, i.id(), "investigating", null, 1, "r2",
                null));
        assertThat(investigating.incident().state()).isEqualTo("investigating");
        assertThat(investigating.incident().revision()).isEqualTo(2);

        SecurityIncidents.Detail noted = done(incidents.addNote(admin, i.id(), "Password reset for the account.", "r3",
                null));
        assertThat(noted.notes()).extracting(SecurityIncidents.Note::text)
                .containsExactly("Password reset for the account.");

        SecurityIncidents.Detail closed = done(incidents.change(admin, i.id(), "closed", "medium", 2, "r4", null));
        assertThat(closed.incident().state()).isEqualTo("closed");
        assertThat(closed.incident().severity()).isEqualTo("medium");
        assertThat(closed.incident().closedAt()).isNotNull();

        // Opened again: closedAt is cleared.
        SecurityIncidents.Detail reopened = done(incidents.change(admin, i.id(), "open", null, 3, "r5", null));
        assertThat(reopened.incident().closedAt()).isNull();

        assertThat(actions(a, i.id())).isEqualTo(
                "incident.opened,incident.changed,incident.note_added,incident.changed,incident.changed");
        assertThat(sql("SELECT details::text FROM audit.organization_record WHERE target_id = '" + i.id()
                + "' AND request_id = 'r4';")).contains("\"state_to\": \"closed\"").contains("\"severity_to\": \"medium\"");
    }

    @Test
    void aStaleRevisionIsRefusedAndNothingChanges() {
        ConsolePrincipal admin = user(a, "audit.read");
        UUID id = done(incidents.open(admin, "Stale", null, null, null, "s1", null)).incident().id();
        done(incidents.change(admin, id, "investigating", null, 1, "s2", null));
        assertThat(incidents.change(admin, id, "closed", null, 1, "s3", null))
                .isEqualTo(new SecurityIncidents.Result.Stale(2));
        assertThat(incidents.get(admin, id).orElseThrow().incident().state()).isEqualTo("investigating");
        // The same values again: no record, no new revision.
        assertThat(done(incidents.change(admin, id, "investigating", null, 2, "s4", null)).incident().revision())
                .isEqualTo(2);
        assertThat(actions(a, id)).isEqualTo("incident.opened,incident.changed");
    }

    @Test
    void wrongValuesAreRefused() {
        ConsolePrincipal admin = user(a, "audit.read");
        assertThat(incidents.open(admin, " ", null, null, null, "v1", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("title"));
        assertThat(incidents.open(admin, "x".repeat(201), null, null, null, "v1", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("title"));
        assertThat(incidents.open(admin, "T", null, "critical", null, "v1", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("severity"));
        assertThat(incidents.open(admin, "T\u0007", null, null, null, "v1", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("title"));
        assertThat(incidents.open(admin, "T", null, null, UUID.randomUUID(), "v1", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("sourceEventId"));
        UUID id = done(incidents.open(admin, "Valid", null, null, null, "v2", null)).incident().id();
        assertThat(incidents.change(admin, id, "done", null, 1, "v3", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("state"));
        assertThat(incidents.addNote(admin, id, "", "v3", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("text"));
        assertThat(incidents.addNote(admin, UUID.randomUUID(), "Note", "v3", null))
                .isEqualTo(new SecurityIncidents.Result.NotFound());
        assertThat(incidents.list(admin, "nonsense")).isEmpty();
    }

    @Test
    void anotherOrganizationSeesNothingAndCannotUseItsEvents() {
        ConsolePrincipal adminA = user(a, "audit.read");
        ConsolePrincipal adminB = user(b, "audit.read");
        UUID id = done(incidents.open(adminA, "Only A", null, null, null, "o1", null)).incident().id();
        assertThat(incidents.get(adminB, id)).isEmpty();
        assertThat(incidents.change(adminB, id, "closed", null, 1, "o2", null))
                .isEqualTo(new SecurityIncidents.Result.NotFound());
        assertThat(incidents.list(adminB, null).orElseThrow().items()).extracting(SecurityIncidents.Incident::id)
                .doesNotContain(id);
        String eventOfA = sql("SELECT id FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' ORDER BY position LIMIT 1;");
        assertThat(incidents.open(adminB, "Steal", null, null, UUID.fromString(eventOfA), "o3", null))
                .isEqualTo(new SecurityIncidents.Result.Invalid("sourceEventId"));
    }

    @Test
    void theListFiltersByStateAndCountsUnresolved() {
        OrganizationId org = organization("inc-list");
        ConsolePrincipal admin = user(org, "audit.read");
        UUID first = done(incidents.open(admin, "First", null, "low", null, "l1", null)).incident().id();
        UUID second = done(incidents.open(admin, "Second", null, "low", null, "l2", null)).incident().id();
        done(incidents.change(admin, first, "closed", null, 1, "l3", null));
        SecurityIncidents.Listing all = incidents.list(admin, null).orElseThrow();
        assertThat(all.items()).extracting(SecurityIncidents.Incident::id).containsExactly(second, first);
        assertThat(all.unresolved()).isEqualTo(1);
        assertThat(incidents.list(admin, "unresolved").orElseThrow().items())
                .extracting(SecurityIncidents.Incident::id).containsExactly(second);
        assertThat(incidents.list(admin, "closed").orElseThrow().items())
                .extracting(SecurityIncidents.Incident::id).containsExactly(first);
    }

    @Test
    void withoutAuditReadNothingIsReachable() {
        ConsolePrincipal itOnly = user(a, "device.read");
        assertThatThrownBy(() -> incidents.list(itOnly, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> incidents.open(itOnly, "T", null, null, null, "p1", null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void notesCannotBeChangedOrRemovedByTheApplication() {
        ConsolePrincipal admin = user(a, "audit.read");
        UUID id = done(incidents.open(admin, "Notes", null, null, null, "n1", null)).incident().id();
        done(incidents.addNote(admin, id, "First finding", "n2", null));
        assertThatThrownBy(() -> storage.inOrganization(a, uz.classguard.platform.api.Access.READ_WRITE,
                s -> s.update("UPDATE app.security_incident_note SET text = 'x' WHERE incident_id = ?", id)))
                .isInstanceOf(uz.classguard.platform.api.StorageException.class);
        assertThatThrownBy(() -> storage.inOrganization(a, uz.classguard.platform.api.Access.READ_WRITE,
                s -> s.update("DELETE FROM app.security_incident WHERE id = ?", id)))
                .isInstanceOf(uz.classguard.platform.api.StorageException.class);
    }
}
