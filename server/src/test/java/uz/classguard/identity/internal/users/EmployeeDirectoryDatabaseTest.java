package uz.classguard.identity.internal.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.DeviceRooms;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.identity.internal.users.EmployeeDirectory.Filter;
import uz.classguard.identity.internal.users.EmployeeDirectory.Person;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Map 4.12 (register §1.35) against PostgreSQL as the application account: the directory lists the active people of
 * the own organization only, with department and scope, for every role, with filters and name-ordered pages.
 */
class EmployeeDirectoryDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceRooms rooms;
    private static EmployeeDirectory directory;
    private static WorkDetails details;
    private static int counter;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rooms = new DeviceRooms(storage, audit, () -> false,
                (s, room, name, actor, request, address) -> Optional.empty(), Clock.systemUTC());
        directory = new EmployeeDirectory(storage);
        details = new WorkDetails(storage, audit, () -> false);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private record School(OrganizationId id, ConsolePrincipal owner, UUID branchA, UUID branchB, UUID roomA1,
            UUID roomB1) {
    }

    private static School school() {
        String name = "dir-" + (++counter);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID ownerId = account(org, "owner@" + name + ".test", "Zara Owner", "owner", "organization", "active");
        ConsolePrincipal owner = principal(org, ownerId, "owner");
        UUID a = ((DeviceRooms.Result.BranchDone) rooms.createBranch(owner, "Chilonzor", "r", null)).branch().id();
        UUID b = ((DeviceRooms.Result.BranchDone) rooms.createBranch(owner, "Yunusobod", "r", null)).branch().id();
        UUID a1 = ((DeviceRooms.Result.RoomDone) rooms.createRoom(owner, a, "101", "r", null)).room().id();
        UUID b1 = ((DeviceRooms.Result.RoomDone) rooms.createRoom(owner, b, "201", "r", null)).room().id();
        return new School(org, owner, a, b, a1, b1);
    }

    private static UUID account(OrganizationId org, String email, String name, String role, String scope,
            String state) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, disabled_at, revision) VALUES ('" + org.value() + "', '" + id + "', '" + email
                + "', '" + name + "', '" + role + "', '" + scope + "', '" + state
                + "', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), "
                + ("disabled".equals(state) ? "now()" : "NULL") + ", 1);");
        return id;
    }

    private static void scopeRow(OrganizationId org, UUID user, UUID branch, UUID room) {
        sql("INSERT INTO app.user_scope (organization_id, id, user_id, branch_id, room_id) VALUES ('" + org.value()
                + "', gen_random_uuid(), '" + user + "', " + (branch == null ? "NULL" : "'" + branch + "'") + ", "
                + (room == null ? "NULL" : "'" + room + "'") + ");");
    }

    private static UUID department(OrganizationId org, String name, UUID... members) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.department (organization_id, id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + id + "', '" + name + "', now(), 1);");
        for (UUID member : members) {
            sql("INSERT INTO app.department_member (organization_id, user_id, department_id) VALUES ('"
                    + org.value() + "', '" + member + "', '" + id + "');");
        }
        return id;
    }

    private static ConsolePrincipal principal(OrganizationId org, UUID user, String role) {
        return new ConsolePrincipal(org, user, "N", UUID.randomUUID(), Permissions.of(role),
                Instant.now().plusSeconds(600), Instant.now(), AccessScope.ORGANIZATION);
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static List<String> names(EmployeeDirectory.Page page) {
        return page.items().stream().map(Person::name).toList();
    }

    @Test
    void everyRoleReadsTheActivePeopleOfItsOwnOrganizationWithDepartmentAndScope() {
        School school = school();
        UUID teacher = account(school.id(), "aziz@s.test", "aziz Teacher", "read_only", "limited", "active");
        scopeRow(school.id(), teacher, null, school.roomA1());
        scopeRow(school.id(), teacher, school.branchB(), null);
        UUID admin = account(school.id(), "bek@s.test", "Bek Admin", "it_administrator", "organization", "active");
        account(school.id(), "gone@s.test", "Ali Gone", "read_only", "organization", "disabled");
        UUID informatics = department(school.id(), "Informatika", teacher);
        School other = school();
        account(other.id(), "x@o.test", "Abbos Other", "read_only", "organization", "active");

        ConsolePrincipal reader = principal(school.id(), teacher, "read_only");
        EmployeeDirectory.Page page = directory.list(reader, Filter.NONE, null, null);
        assertThat(names(page)).containsExactly("aziz Teacher", "Bek Admin", "Zara Owner");
        assertThat(page.nextCursor()).isNull();
        Person aziz = page.items().get(0);
        assertThat(aziz.email()).isEqualTo("aziz@s.test");
        assertThat(aziz.role()).isEqualTo("read_only_operator");
        assertThat(aziz.departmentId()).isEqualTo(informatics);
        assertThat(aziz.departmentName()).isEqualTo("Informatika");
        assertThat(aziz.scope().organizationWide()).isFalse();
        assertThat(aziz.scope().branches()).singleElement().satisfies(b -> assertThat(b.name()).isEqualTo("Yunusobod"));
        assertThat(aziz.scope().rooms()).singleElement().satisfies(r -> {
            assertThat(r.name()).isEqualTo("101");
            assertThat(r.branchId()).isEqualTo(school.branchA());
        });
        Person bek = page.items().get(1);
        assertThat(bek.departmentId()).isNull();
        assertThat(bek.scope().organizationWide()).isTrue();
        assertThat(names(directory.list(principal(school.id(), admin, "it_administrator"), Filter.NONE, null, null)))
                .containsExactly("aziz Teacher", "Bek Admin", "Zara Owner");
    }

    @Test
    void filtersAndPagesByName() {
        School school = school();
        UUID a = account(school.id(), "a@s.test", "Anvar", "read_only", "limited", "active");
        scopeRow(school.id(), a, null, school.roomA1());
        UUID b = account(school.id(), "b@s.test", "Botir", "read_only", "limited", "active");
        scopeRow(school.id(), b, school.branchA(), null);
        UUID c = account(school.id(), "dilnoza@s.test", "Charos", "read_only", "limited", "active");
        scopeRow(school.id(), c, null, school.roomB1());
        UUID math = department(school.id(), "Matematika", a, c);
        ConsolePrincipal reader = principal(school.id(), a, "read_only");

        assertThat(names(directory.list(reader, new Filter("  DILNOZA ", null, null), null, null)))
                .containsExactly("Charos");
        assertThat(names(directory.list(reader, new Filter("bot", null, null), null, null))).containsExactly("Botir");
        assertThat(names(directory.list(reader, new Filter(null, math, null), null, null)))
                .containsExactly("Anvar", "Charos");
        // A branch: people whose scope names the branch or one of its rooms; the owner (whole organization) is not.
        assertThat(names(directory.list(reader, new Filter(null, null, school.branchA()), null, null)))
                .containsExactly("Anvar", "Botir");
        assertThat(names(directory.list(reader, new Filter(null, math, school.branchB()), null, null)))
                .containsExactly("Charos");
        assertThat(directory.list(reader, new Filter(null, UUID.randomUUID(), null), null, null).items()).isEmpty();

        List<String> all = new ArrayList<>();
        UUID cursor = null;
        do {
            EmployeeDirectory.Page page = directory.list(reader, Filter.NONE, cursor, 2);
            assertThat(page.items()).hasSizeLessThanOrEqualTo(2);
            all.addAll(names(page));
            cursor = page.nextCursor();
        } while (cursor != null);
        assertThat(all).containsExactly("Anvar", "Botir", "Charos", "Zara Owner");
    }

    @Test
    void wrongInputIsRefusedAndAnOperatorGetsNothing() {
        School school = school();
        assertThatThrownBy(() -> directory.list(school.owner(), new Filter("x".repeat(101), null, null), null, null))
                .isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> directory.list(school.owner(), Filter.NONE, null, 0)).isInstanceOf(InvalidInput.class);
        ConsolePrincipal operator = new ConsolePrincipal(null, UUID.randomUUID(), "Op", UUID.randomUUID(),
                Permissions.PLATFORM_OPERATOR, Instant.now().plusSeconds(600), Instant.now(), AccessScope.ORGANIZATION);
        assertThat(directory.list(operator, Filter.NONE, null, null).items()).isEmpty();
    }

    @Test
    void workDetailsAreChangedByTheUserOrAnAdministratorWithinReachAndShownInTheDirectory() {
        School school = school();
        UUID teacher = account(school.id(), "t@s.test", "Teacher", "read_only", "limited", "active");
        scopeRow(school.id(), teacher, null, school.roomA1());
        ConsolePrincipal self = principal(school.id(), teacher, "read_only");

        assertThat(details.own(self)).isEqualTo(new WorkDetails.Details(null, null, 1));
        assertThat(details.changeOwn(self, " Informatika o'qituvchisi ", "+998 90 123-45-67", "r1", "192.0.2.1"))
                .isEqualTo(new WorkDetails.Change.Changed(
                        new WorkDetails.Details("Informatika o'qituvchisi", "+998 90 123-45-67", 2)));
        // The same values again change nothing and write no second record.
        assertThat(details.changeOwn(self, "Informatika o'qituvchisi", "+998 90 123-45-67", "r2", null))
                .isEqualTo(new WorkDetails.Change.Changed(
                        new WorkDetails.Details("Informatika o'qituvchisi", "+998 90 123-45-67", 2)));
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE action = 'user.details_changed'"
                + " AND target_id = '" + teacher + "';").strip()).isEqualTo("1");

        Person shown = directory.list(self, new Filter("informatika", null, null), null, null).items().get(0);
        assertThat(shown.jobTitle()).isEqualTo("Informatika o'qituvchisi");
        assertThat(shown.workPhone()).isEqualTo("+998 90 123-45-67");

        // The owner changes it with the last revision; an old revision is refused.
        assertThat(details.changeOf(school.owner(), teacher, "Direktor o'rinbosari", "", 1L, "r3", null))
                .isInstanceOf(WorkDetails.Change.OldRevision.class);
        assertThat(details.changeOf(school.owner(), teacher, "Direktor o'rinbosari", "", 2L, "r3", null))
                .isEqualTo(new WorkDetails.Change.Changed(new WorkDetails.Details("Direktor o'rinbosari", null, 3)));
        assertThat(details.of(school.owner(), teacher)).contains(new WorkDetails.Details("Direktor o'rinbosari", null,
                3));

        // A limited administrator of branch B does not reach a user of room A1, nor an owner.
        UUID admin = account(school.id(), "adm@s.test", "Admin B", "it_administrator", "limited", "active");
        ConsolePrincipal limited = new ConsolePrincipal(school.id(), admin, "Admin B", UUID.randomUUID(),
                Permissions.of("owner"), Instant.now().plusSeconds(600), Instant.now(),
                new AccessScope(false, Set.of(school.branchB()), Set.of(school.roomB1())));
        assertThat(details.changeOf(limited, teacher, "x", null, 3L, "r4", null))
                .isInstanceOf(WorkDetails.Change.NotFound.class);
        assertThat(details.of(limited, teacher)).isEmpty();
        // A holder of user.manage whose stored role is not owner does not cover an owner (D-187).
        assertThat(details.changeOf(principal(school.id(), admin, "owner"), school.owner().actor(), "x", null, 1L,
                "r5", null)).isInstanceOf(WorkDetails.Change.NotPermitted.class);
        // Another organization's user is not found.
        School other = school();
        assertThat(details.changeOf(other.owner(), teacher, "x", null, 3L, "r6", null))
                .isInstanceOf(WorkDetails.Change.NotFound.class);
        assertThatThrownBy(() -> details.changeOwn(self, null, "abc", "r7", null)).isInstanceOf(InvalidInput.class);
    }
}
