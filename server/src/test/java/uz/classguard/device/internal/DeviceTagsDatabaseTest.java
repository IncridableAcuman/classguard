package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Device tags (map 5.16, D-248) against PostgreSQL as the application account with its row rules and the real audit
 * log: change with revision, filter, export column, the list of tags, other organizations never seen.
 */
class DeviceTagsDatabaseTest {

    private static final Set<String> MANAGER = Set.of("device.read", "device.manage", "data.export");
    private static final Set<String> READER = Set.of("device.read");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceLifecycle lifecycle;
    private static DeviceDirectory directory;
    private static DeviceExport export;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        lifecycle = new DeviceLifecycle(storage, audit, () -> false, Clock.systemUTC());
        directory = new DeviceDirectory(storage, Clock.systemUTC());
        export = new DeviceExport(storage, audit, Clock.systemUTC());
        a = organization("tags-a");
        b = organization("tags-b");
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
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), permissions,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static UUID device(OrganizationId org, String name, String state) {
        UUID id = UUID.randomUUID();
        String columns = switch (state) {
            case "active" -> ", activated_at";
            case "retired" -> ", revoked_at, retired_at, removal_confirmed";
            default -> "";
        };
        String values = switch (state) {
            case "active" -> ", now()";
            case "retired" -> ", now(), now(), true";
            default -> "";
        };
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + columns + ") VALUES ('" + org.value() + "', '" + id + "', '" + name + "', 'windows', '"
                + state + "', 'corporate', now(), false, 1" + values + ");");
        return id;
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static DeviceLifecycle.Change tag(OrganizationId org, UUID device, long revision, String... tags) {
        return lifecycle.changeTags(user(org, MANAGER), device, List.of(tags), revision, "r", "192.0.2.1");
    }

    private static List<String> names(OrganizationId org, String tag) {
        return directory.list(user(org, READER), new DeviceDirectory.Filter(null, null, null, null, null, null, tag,
                null, null, null)).items().stream().map(DeviceDirectory.Listed::name).toList();
    }

    /** Map 20.2 (D-250): the dashboard links to the list of one branch, so the list filters by branch too. */
    @Test
    void theListAndTheExportFilterByBranch() throws Exception {
        UUID north = UUID.randomUUID();
        UUID south = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + a.value() + "', '"
                + north + "', 'North " + north + "', now(), 1), ('" + a.value() + "', '" + south + "', 'South " + south
                + "', now(), 1); INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision)"
                + " VALUES ('" + a.value() + "', '" + room + "', '" + north + "', 'N1', now(), 1), ('" + a.value()
                + "', '" + other + "', '" + south + "', 'S1', now(), 1);");
        UUID inNorth = device(a, "BR-NORTH", "active");
        UUID inSouth = device(a, "BR-SOUTH", "active");
        sql("INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('" + a.value() + "', '"
                + inNorth + "', '" + room + "', now()), ('" + a.value() + "', '" + inSouth + "', '" + other + "', now());");
        DeviceDirectory.Filter byBranch = new DeviceDirectory.Filter(null, null, null, null, null, null, null, null,
                null, null, north);
        assertThat(directory.list(user(a, READER), byBranch).items()).extracting(DeviceDirectory.Listed::name)
                .containsExactly("BR-NORTH");
        DeviceExport.Table table = export.export(user(a, MANAGER), byBranch, "req-branch", "192.0.2.1").orElseThrow();
        assertThat(table.rows()).hasSize(1);
        assertThat(sql("SELECT details ->> 'branch_id' FROM audit.organization_record WHERE request_id = 'req-branch';"))
                .isEqualTo(north.toString());
    }

    @Test
    void tagsAreChangedWithTheRevisionRecordedAndShownOnTheDevice() {
        UUID pc = device(a, "TAG-PC-1", "active");
        assertThat(tag(a, pc, 1, "Lab 3", "Projector")).isInstanceOf(DeviceLifecycle.Change.Done.class);
        assertThat(directory.details(user(a, READER), pc).orElseThrow().device().tags())
                .containsExactly("Lab 3", "Projector");
        assertThat(directory.details(user(a, READER), pc).orElseThrow().revision()).isEqualTo(2);

        // An old revision is refused; the same list again changes nothing.
        assertThat(tag(a, pc, 1, "Other")).isInstanceOf(DeviceLifecycle.Change.OldRevision.class);
        assertThat(tag(a, pc, 2, "Lab 3", "Projector")).isEqualTo(
                new DeviceLifecycle.Change.Done("active", null, 2));
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE target_id = '" + pc
                + "' AND action = 'device.tags_changed';")).isEqualTo("1");
        assertThat(sql("SELECT details->>'tags_after' FROM audit.organization_record WHERE target_id = '" + pc
                + "' AND action = 'device.tags_changed';")).isEqualTo("Lab 3|Projector");
        assertThat(sql("SELECT summary FROM app.device_event WHERE device_id = '" + pc
                + "' AND type = 'tags_changed';")).isEqualTo("Tags: Lab 3, Projector");

        // All tags removed.
        assertThat(tag(a, pc, 2)).isInstanceOf(DeviceLifecycle.Change.Done.class);
        assertThat(sql("SELECT cardinality(tags) FROM app.device WHERE id = '" + pc + "';")).isEqualTo("0");
    }

    @Test
    void invalidTagsARetiredDeviceAndAForeignDeviceAreRefused() {
        UUID pc = device(a, "TAG-PC-2", "active");
        assertThatThrownBy(() -> tag(a, pc, 1, "Lab", "LAB")).isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> tag(a, pc, 1, "a|b")).isInstanceOf(InvalidInput.class);
        UUID retired = device(a, "TAG-PC-3", "retired");
        assertThat(tag(a, retired, 1, "Lab")).isEqualTo(new DeviceLifecycle.Change.StateConflict("retired"));
        UUID foreign = device(b, "TAG-PC-B", "active");
        assertThat(tag(a, foreign, 1, "Lab")).isInstanceOf(DeviceLifecycle.Change.NotFound.class);
        // The database keeps the count even without the server's check.
        assertThatThrownBy(() -> sql("UPDATE app.device SET tags = array_fill('x'::text, ARRAY[11]) WHERE id = '"
                + pc + "';")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theFilterTheTagListAndTheExportFollowTheTagsRegardlessOfCapitalLetters() throws Exception {
        UUID one = device(a, "FILTER-PC-1", "active");
        UUID two = device(a, "FILTER-PC-2", "pending");
        UUID three = device(a, "FILTER-PC-3", "active");
        UUID gone = device(a, "FILTER-PC-4", "active");
        UUID other = device(b, "FILTER-PC-B", "active");
        tag(a, one, 1, "Physics", "Upstairs");
        tag(a, two, 1, "physics");
        tag(a, three, 1, "Chemistry");
        tag(a, gone, 1, "Physics");
        sql("UPDATE app.device SET state = 'retired', revoked_at = now(), retired_at = now(),"
                + " removal_confirmed = true WHERE id = '" + gone
                + "';");
        tag(b, other, 1, "Physics");

        assertThat(names(a, "PHYSICS")).containsExactly("FILTER-PC-1", "FILTER-PC-2", "FILTER-PC-4");
        assertThat(names(a, "upstairs")).containsExactly("FILTER-PC-1");
        assertThat(names(a, "nothing")).isEmpty();
        assertThat(names(b, "physics")).containsExactly("FILTER-PC-B");

        // Retired devices do not count; other organizations are never seen.
        List<DeviceDirectory.TagUse> uses = directory.tags(user(a, READER)).stream()
                .filter(t -> List.of("physics", "upstairs", "chemistry").contains(t.tag().toLowerCase())).toList();
        assertThat(uses).extracting(DeviceDirectory.TagUse::devices).containsExactly(1L, 2L, 1L);
        assertThat(uses.get(1).tag().toLowerCase()).isEqualTo("physics");

        DeviceExport.Table table = export.export(user(a, MANAGER), new DeviceDirectory.Filter(null, null, null, null,
                null, null, "physics", null, null, null), "r", "192.0.2.1").orElseThrow();
        assertThat(table.rows()).extracting(r -> r.get(1)).containsExactly("FILTER-PC-1", "FILTER-PC-2",
                "FILTER-PC-4");
        assertThat(table.rows().get(0).get(DeviceExport.COLUMNS.indexOf("tags"))).isEqualTo("Physics, Upstairs");
    }
}
