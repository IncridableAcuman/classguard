package uz.classguard.identity.internal.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.DeviceDirectory;
import uz.classguard.device.internal.DeviceRooms;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.identity.internal.session.UserGrants;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Map section 2 against PostgreSQL as the application account (D-185 to D-188): scope resolution with inheritance,
 * no widening by a deletion, device reach, delegated user administration and custom roles. Nothing is mocked.
 */
class AccessScopeDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceRooms rooms;
    private static DeviceDirectory directory;
    private static UserAdministration users;
    private static CustomRoles roles;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rooms = new DeviceRooms(storage, audit, () -> false,
                (s, room, name, actor, request, address) -> Optional.empty(), Clock.systemUTC());
        directory = new DeviceDirectory(storage, Clock.systemUTC());
        users = new UserAdministration(storage, audit, TestOrganizations.invitations(), new PasswordHashing(),
                new PasswordGate(1, Duration.ofSeconds(2), 2), Clock.systemUTC(), () -> false);
        roles = new CustomRoles(storage, audit, Clock.systemUTC(), () -> false);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    /** An organization with an owner, two branches (two rooms in the first, one in the second) and a device per room. */
    private record School(OrganizationId id, ConsolePrincipal owner, UUID branchA, UUID branchB, UUID roomA1,
            UUID roomA2, UUID roomB1, UUID pcA1, UUID pcA2, UUID pcB1, UUID pcNone) {
    }

    private static int counter;

    private static School school() {
        String name = "scope-" + (++counter);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID ownerId = account(org, "owner@" + name + ".test", "owner", null, "organization");
        ConsolePrincipal owner = principal(org, ownerId, "owner", AccessScope.ORGANIZATION);
        UUID a = ((DeviceRooms.Result.BranchDone) rooms.createBranch(owner, "A", "r", null)).branch().id();
        UUID b = ((DeviceRooms.Result.BranchDone) rooms.createBranch(owner, "B", "r", null)).branch().id();
        UUID a1 = room(owner, a, "A1");
        UUID a2 = room(owner, a, "A2");
        UUID b1 = room(owner, b, "B1");
        UUID pcA1 = device(org, "PC-A1");
        UUID pcA2 = device(org, "PC-A2");
        UUID pcB1 = device(org, "PC-B1");
        UUID pcNone = device(org, "PC-NONE");
        rooms.devices(owner, a1, List.of(pcA1), null, "r", null);
        rooms.devices(owner, a2, List.of(pcA2), null, "r", null);
        rooms.devices(owner, b1, List.of(pcB1), null, "r", null);
        return new School(org, owner, a, b, a1, a2, b1, pcA1, pcA2, pcB1, pcNone);
    }

    private static UUID room(ConsolePrincipal owner, UUID branch, String name) {
        return ((DeviceRooms.Result.RoomDone) rooms.createRoom(owner, branch, name, "r", null)).room().id();
    }

    private static UUID device(OrganizationId org, String name) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at) VALUES ('" + org.value() + "', '" + id + "', '" + name + "', 'windows',"
                + " 'active', 'corporate', now(), false, 1, now());");
        return id;
    }

    private static UUID account(OrganizationId org, String email, String role, UUID customRole, String scope) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, custom_role_id, scope, state,"
                + " password_hash, created_at, revision) VALUES ('" + org.value() + "', '" + id + "', '" + email
                + "', 'N', '" + role + "', " + (customRole == null ? "NULL" : "'" + customRole + "'") + ", '" + scope
                + "', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return id;
    }

    private static void scopeRow(OrganizationId org, UUID user, UUID branch, UUID room) {
        sql("INSERT INTO app.user_scope (organization_id, id, user_id, branch_id, room_id) VALUES ('" + org.value()
                + "', gen_random_uuid(), '" + user + "', " + (branch == null ? "NULL" : "'" + branch + "'") + ", "
                + (room == null ? "NULL" : "'" + room + "'") + ");");
    }

    /** The principal as the session check builds it: permissions and reach read from the database. */
    private static ConsolePrincipal signedIn(OrganizationId org, UUID user) {
        return storage.inOrganization(org, Access.READ_ONLY, s -> {
            UserGrants.Grant grant = UserGrants.read(s, user).orElseThrow();
            return new ConsolePrincipal(org, user, "N", UUID.randomUUID(), grant.permissions(),
                    Instant.now().plusSeconds(600), Instant.now(), UserGrants.reach(s, user, grant));
        });
    }

    private static ConsolePrincipal principal(OrganizationId org, UUID user, String role, AccessScope scope) {
        return new ConsolePrincipal(org, user, "N", UUID.randomUUID(),
                uz.classguard.identity.internal.session.Permissions.of(role), Instant.now().plusSeconds(600),
                Instant.now(), scope);
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID customRole(School school, String name, List<String> permissions) {
        return ((CustomRoles.Result.Done) roles.create(school.owner(), name, permissions, "r", null)).role().id();
    }

    @Test
    void aBranchScopeReachesItsRoomsAlsoLaterOnesAndADeletionNeverWidensIt() {
        School school = school();
        UUID user = account(school.id(), "branch@x.test", "read_only", null, "limited");
        scopeRow(school.id(), user, school.branchA(), null);
        ConsolePrincipal p = signedIn(school.id(), user);
        assertThat(p.scope().organizationWide()).isFalse();
        assertThat(p.scope().rooms()).containsExactlyInAnyOrder(school.roomA1(), school.roomA2());
        UUID a3 = room(school.owner(), school.branchA(), "A3");
        assertThat(signedIn(school.id(), user).scope().rooms()).contains(a3).doesNotContain(school.roomB1());

        UUID roomUser = account(school.id(), "room@x.test", "read_only", null, "limited");
        scopeRow(school.id(), roomUser, null, school.roomB1());
        assertThat(rooms.deleteRoom(school.owner(), school.roomB1(), "r", null))
                .isInstanceOf(DeviceRooms.Result.Deleted.class);
        ConsolePrincipal after = signedIn(school.id(), roomUser);
        assertThat(after.scope().organizationWide()).isFalse();
        assertThat(after.scope().rooms()).isEmpty();
        assertThat(directory.list(after, new DeviceDirectory.Filter(null, null, null, null, null, null, null, null))
                .items()).isEmpty();
    }

    @Test
    void aLimitedReaderSeesAndChangesOnlyDevicesAndRoomsInReach() {
        School school = school();
        UUID user = account(school.id(), "it@x.test", "it_administrator", null, "limited");
        scopeRow(school.id(), user, null, school.roomA1());
        ConsolePrincipal p = signedIn(school.id(), user);
        assertThat(directory.list(p, new DeviceDirectory.Filter(null, null, null, null, null, null, null, null))
                .items()).extracting(DeviceDirectory.Listed::id).containsExactly(school.pcA1());
        assertThat(directory.details(p, school.pcA2())).isEmpty();
        assertThat(directory.details(p, school.pcNone())).isEmpty();
        assertThat(directory.details(p, school.pcA1())).isPresent();
        assertThat(rooms.room(p, school.roomA2())).isEmpty();
        assertThat(rooms.list(p)).singleElement().satisfies(branch -> {
            assertThat(branch.id()).isEqualTo(school.branchA());
            assertThat(branch.rooms()).extracting(DeviceRooms.Room::id).containsExactly(school.roomA1());
        });
        // A device in no room needs the whole organization; a room of the user may not be deleted without its branch.
        assertThat(rooms.devices(p, school.roomA1(), List.of(school.pcNone()), null, "r", null))
                .isInstanceOf(DeviceRooms.Result.NotFound.class);
        assertThat(rooms.deleteRoom(p, school.roomA1(), "r", null)).isInstanceOf(DeviceRooms.Result.NotFound.class);
        assertThat(rooms.createRoom(p, school.branchA(), "A9", "r", null))
                .isInstanceOf(DeviceRooms.Result.NotFound.class);
        // Adding devices revised the room (8b38862), so the change names the revision the reader sees.
        long revision = rooms.room(p, school.roomA1()).orElseThrow().revision();
        assertThat(rooms.renameRoom(p, school.roomA1(), "A1 new", revision, "r", null))
                .isInstanceOf(DeviceRooms.Result.RoomDone.class);
    }

    @Test
    void delegatedAdministrationStaysWithinTheActorsPermissionsAndScope() {
        School school = school();
        // D-187: a manager covers only users whose permissions it holds; read-only users hold policy.read too.
        UUID manager = customRole(school, "Branch manager", List.of("user.manage", "device.manage", "policy.read"));
        UUID admin = account(school.id(), "admin@x.test", "custom", manager, "limited");
        scopeRow(school.id(), admin, school.branchA(), null);
        UUID inA = account(school.id(), "in-a@x.test", "read_only", null, "limited");
        scopeRow(school.id(), inA, null, school.roomA2());
        UUID inB = account(school.id(), "in-b@x.test", "read_only", null, "limited");
        scopeRow(school.id(), inB, school.branchB(), null);
        UUID itInA = account(school.id(), "it-a@x.test", "it_administrator", null, "limited");
        scopeRow(school.id(), itInA, null, school.roomA1());
        ConsolePrincipal p = signedIn(school.id(), admin);
        assertThat(p.permissions()).contains("user.manage", "device.manage", "device.read").doesNotContain("audit.read");

        // D-243: the list says whose e-mail address is confirmed.
        sql("UPDATE app.user_account SET email_verified_at = now() WHERE id = '" + inA + "';");
        List<UserAdministration.UserView> seen = users.list(p, null, null).items();
        assertThat(seen).extracting(UserAdministration.UserView::id).containsExactlyInAnyOrder(admin, inA, itInA);
        assertThat(seen).filteredOn(UserAdministration.UserView::emailVerified)
                .extracting(UserAdministration.UserView::id).containsExactly(inA);
        assertThat(seen).filteredOn(u -> u.id().equals(itInA)).singleElement()
                .extracting(UserAdministration.UserView::manageable).isEqualTo(false);
        assertThat(seen).filteredOn(u -> u.id().equals(inA)).singleElement()
                .extracting(UserAdministration.UserView::manageable).isEqualTo(true);

        // Out of scope: not found; beyond the actor's permissions: refused.
        assertThat(users.change(p, inB, null, "disabled", 1L, "r", null))
                .isInstanceOf(UserAdministration.Change.NotFound.class);
        assertThat(users.change(p, itInA, null, "disabled", 1L, "r", null))
                .isInstanceOf(UserAdministration.Change.NotPermitted.class);
        assertThat(users.change(p, inA, new UserAdministration.ChangeRequest("it_administrator", null, 1L), "r",
                null)).isInstanceOf(UserAdministration.Change.NotPermitted.class);
        assertThat(users.change(p, inA, new UserAdministration.ChangeRequest(null, null, null,
                new UserAdministration.ScopeRequest(false, Set.of(school.branchB()), Set.of()), 1L), "r", null))
                .isInstanceOf(UserAdministration.Change.NotPermitted.class);
        assertThat(users.change(p, inA, new UserAdministration.ChangeRequest(null, null, null,
                new UserAdministration.ScopeRequest(true, Set.of(), Set.of()), 1L), "r", null))
                .isInstanceOf(UserAdministration.Change.NotPermitted.class);
        UserAdministration.Change widened = users.change(p, inA, new UserAdministration.ChangeRequest(null, null, null,
                new UserAdministration.ScopeRequest(false, Set.of(school.branchA()), Set.of()), 1L), "r", null);
        assertThat(widened).isInstanceOf(UserAdministration.Change.Changed.class);
        assertThat(signedIn(school.id(), inA).scope().rooms()).containsExactlyInAnyOrder(school.roomA1(),
                school.roomA2());

        // Invitations: within reach only, and never an owner or the whole organization.
        assertThat(users.invite(p, "new@x.test", "read_only_operator", null, null, "r", null))
                .isInstanceOf(UserAdministration.Invitation.NotPermitted.class);
        assertThat(users.invite(p, "new@x.test", "read_only_operator", null,
                new UserAdministration.ScopeRequest(false, Set.of(), Set.of(school.roomB1())), "r", null))
                .isInstanceOf(UserAdministration.Invitation.NotPermitted.class);
        assertThatThrownBy(() -> users.invite(p, "new@x.test", "owner", null,
                new UserAdministration.ScopeRequest(false, Set.of(), Set.of(school.roomA1())), "r", null))
                .isInstanceOf(InvalidInput.class);
        assertThat(users.invite(p, "new@x.test", "read_only_operator", null,
                new UserAdministration.ScopeRequest(false, Set.of(), Set.of(school.roomA1())), "r", null))
                .isInstanceOf(UserAdministration.Invitation.Invited.class);
        assertThat(sql("SELECT count(*) FROM app.invitation_scope WHERE organization_id = '" + school.id().value()
                + "';")).isEqualTo("1");

        // An organization-wide owner still covers everyone; only an owner covers an owner.
        ConsolePrincipal wide = signedIn(school.id(), account(school.id(), "wide@x.test", "custom", manager,
                "organization"));
        assertThat(users.list(wide, null, null).items()).filteredOn(u -> "owner".equals(u.role()))
                .allSatisfy(u -> assertThat(u.manageable()).isFalse());
    }

    @Test
    void customRolesGiveOnlyHeldPermissionsBringTheirReadingAndCannotBeDeletedInUse() {
        School school = school();
        CustomRoles.Result created = roles.create(school.owner(), "Teacher", List.of("device.manage"), "r", null);
        CustomRoles.View teacher = ((CustomRoles.Result.Done) created).role();
        assertThat(teacher.permissions()).containsExactlyInAnyOrder("device.manage", "device.read");
        assertThat(roles.create(school.owner(), "teacher", List.of("device.read"), "r", null))
                .isInstanceOf(CustomRoles.Result.AlreadyExists.class);
        assertThatThrownBy(() -> roles.create(school.owner(), "X", List.of("org.manage"), "r", null))
                .isInstanceOf(InvalidInput.class);

        UUID user = account(school.id(), "teacher@x.test", "custom", teacher.id(), "organization");
        assertThat(signedIn(school.id(), user).permissions()).containsExactlyInAnyOrder("device.manage",
                "device.read");
        assertThat(roles.change(school.owner(), teacher.id(), null, List.of("policy.manage"), 1L, "r", null))
                .isInstanceOf(CustomRoles.Result.Done.class);
        assertThat(signedIn(school.id(), user).permissions()).containsExactlyInAnyOrder("policy.manage",
                "policy.read");
        assertThat(roles.delete(school.owner(), teacher.id(), "r", null)).isInstanceOf(CustomRoles.Result.InUse.class);

        ConsolePrincipal small = signedIn(school.id(), account(school.id(), "small@x.test", "custom",
                customRole(school, "Users only", List.of("user.manage", "device.read")), "organization"));
        assertThat(roles.create(small, "Bigger", List.of("audit.read"), "r", null))
                .isInstanceOf(CustomRoles.Result.NotPermitted.class);
        assertThat(roles.change(small, teacher.id(), "Renamed", null, 2L, "r", null))
                .isInstanceOf(CustomRoles.Result.NotPermitted.class);
        assertThat(Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + school.id().value() + "' AND action LIKE 'role.%';"))).isEqualTo(3);
    }
}
