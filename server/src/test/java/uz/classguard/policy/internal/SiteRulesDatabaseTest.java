package uz.classguard.policy.internal;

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
import uz.classguard.device.internal.DeviceRoomReach;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Website rules against PostgreSQL as the application account, with the real audit log and room access (classroom
 * track C-2, D-165). Nothing is mocked.
 */
class SiteRulesDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static final Set<String> READER = Set.of("policy.read");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static OrganizationId a;
    private static OrganizationId b;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rules = new SiteRules(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        a = organization("sites-a");
        b = organization("sites-b");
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

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID room(OrganizationId org, String name) {
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'Branch " + room + "', now(), 1); INSERT INTO app.room (organization_id, id, branch_id,"
                + " name, created_at, revision) VALUES ('" + org.value() + "', '" + room + "', '" + branch + "', '"
                + name + "', now(), 1);");
        return room;
    }

    private static SiteRules.Details create(OrganizationId org, String name, String mode) {
        return ((SiteRules.Result.Done) rules.create(user(org, ADMIN), name, mode, "r", "192.0.2.1")).rules();
    }

    private static SiteRules.Details change(SiteRules.Details d, List<String> domains, List<String> pages) {
        return ((SiteRules.Result.Done) rules.change(user(a, ADMIN), d.id(), null, null, domains, pages, d.revision(),
                "r", "192.0.2.1")).rules();
    }

    private static long records(String action, UUID target) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE action = '" + action
                + "' AND target_id = '" + target + "';"));
    }

    @Test
    void aDraftIsNormalizedPublishedAsAnUnchangeableVersionAndAssignedToRooms() {
        SiteRules.Details lab = create(a, "Lessons only", "allow_only");
        // An empty "allow only" set would close the whole internet: it cannot be published.
        assertThat(rules.publish(user(a, ADMIN), lab.id(), lab.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Invalid("entries"));
        SiteRules.Details edited = change(lab, List.of("Kundalik.com", "https://www.Google.com/", "kundalik.com"),
                List.of("https://YouTube.com/watch?v=lesson1#t=5"));
        assertThat(edited.draft()).isEqualTo(new SiteRules.Content("allow_only", List.of("kundalik.com",
                "www.google.com"), List.of("youtube.com/watch?v=lesson1")));
        assertThat(edited.draftPublished()).isFalse();

        UUID room3 = room(a, "Room 3");
        assertThat(rules.assign(user(a, ADMIN), lab.id(), List.of(room3), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.StateConflict("not_published"));
        assertThat(rules.publish(user(a, ADMIN), lab.id(), edited.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Published(1, edited.revision() + 1));
        SiteRules.Details published = rules.details(user(a, READER), lab.id()).orElseThrow();
        assertThat(published.draftPublished()).isTrue();
        assertThat(rules.publish(user(a, ADMIN), lab.id(), published.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.StateConflict("unchanged"));
        assertThat(rules.assign(user(a, ADMIN), lab.id(), List.of(room3), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Rooms(List.of(new SiteRules.RoomRef(room3, "Room 3")), List.of()));

        // A published version can never be changed or removed by the application account.
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "UPDATE app.site_rule_version SET mode = 'block' WHERE rule_set_id = ?", lab.id())))
                .isInstanceOf(StorageException.NotPermitted.class);
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "DELETE FROM app.site_rule_version WHERE rule_set_id = ?", lab.id())))
                .isInstanceOf(StorageException.NotPermitted.class);

        assertThat(records("siterules.created", lab.id())).isEqualTo(1);
        assertThat(records("siterules.changed", lab.id())).isEqualTo(1);
        assertThat(records("siterules.version_published", lab.id())).isEqualTo(1);
        assertThat(records("siterules.assignment_changed", lab.id())).isEqualTo(1);
        assertThat(rules.list(user(a, READER))).filteredOn(l -> l.id().equals(lab.id())).singleElement()
                .isEqualTo(new SiteRules.Listed(lab.id(), "Lessons only", "allow_only", 3, 1,
                        List.of(new SiteRules.RoomRef(room3, "Room 3"))));
    }

    @Test
    void aRoomHasOneRuleSetAndMovesWhenAnotherClaimsIt() {
        SiteRules.Details first = create(a, "First", "block");
        SiteRules.Details second = create(a, "Second", "block");
        first = change(first, List.of("games.example"), List.of());
        second = change(second, List.of("video.example"), List.of());
        rules.publish(user(a, ADMIN), first.id(), first.revision(), "r", "192.0.2.1");
        rules.publish(user(a, ADMIN), second.id(), second.revision(), "r", "192.0.2.1");
        UUID room = room(a, "Room 5");
        rules.assign(user(a, ADMIN), first.id(), List.of(room), "r", "192.0.2.1");
        assertThat(rules.assign(user(a, ADMIN), second.id(), List.of(room), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Rooms(List.of(new SiteRules.RoomRef(room, "Room 5")),
                        List.of(new SiteRules.RoomRef(room, "Room 5"))));
        assertThat(rules.details(user(a, READER), first.id()).orElseThrow().rooms()).isEmpty();
        // The set the room left records the move and gets a new revision.
        assertThat(records("siterules.assignment_changed", first.id())).isEqualTo(2);
        assertThat(rules.details(user(a, READER), first.id()).orElseThrow().revision())
                .isGreaterThan(first.revision() + 2);
        assertThat(sql("SELECT count(*) FROM app.room_site_rules WHERE room_id = '" + room + "';")).isEqualTo("1");

        // A set with rooms cannot be archived; deleting the room frees it.
        assertThat(rules.archive(user(a, ADMIN), second.id(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.StateConflict("assigned"));
        storage.inOrganization(a, Access.READ_WRITE, s -> s.update("DELETE FROM app.room WHERE id = ?", room));
        assertThat(rules.archive(user(a, ADMIN), second.id(), "r", "192.0.2.1"))
                .isInstanceOf(SiteRules.Result.Done.class);
        assertThat(rules.list(user(a, READER))).extracting(SiteRules.Listed::name).doesNotContain("Second");
        // An archived name can be used again.
        assertThat(rules.create(user(a, ADMIN), "SECOND", "block", "r", "192.0.2.1"))
                .isInstanceOf(SiteRules.Result.Done.class);
        assertThat(rules.create(user(a, ADMIN), "first", "block", "r", "192.0.2.1"))
                .isInstanceOf(SiteRules.Result.NameUsed.class);
    }

    @Test
    void secondEditorAndBadValuesChangeNothing() {
        SiteRules.Details set = create(a, "Editors", "block");
        change(set, List.of("one.example"), List.of());
        assertThat(rules.change(user(a, ADMIN), set.id(), null, null, List.of("two.example"), null, set.revision(),
                "r", "192.0.2.1")).isInstanceOf(SiteRules.Result.OldRevision.class);
        assertThatThrownBy(() -> rules.change(user(a, ADMIN), set.id(), null, "whitelist", null, null, 2L, "r",
                "192.0.2.1")).isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("mode");
        assertThatThrownBy(() -> rules.change(user(a, ADMIN), set.id(), null, null, null, List.of("only-host.com"),
                2L, "r", "192.0.2.1")).isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("pages[1]");
        assertThat(rules.details(user(a, READER), set.id()).orElseThrow().draft().domains())
                .containsExactly("one.example");
    }

    @Test
    void anotherOrganizationNeitherSeesNorUsesTheRulesOrRooms() {
        SiteRules.Details set = create(a, "Private rules", "block");
        set = change(set, List.of("secret.example"), List.of());
        rules.publish(user(a, ADMIN), set.id(), set.revision(), "r", "192.0.2.1");
        assertThat(rules.details(user(b, READER), set.id())).isEmpty();
        assertThat(rules.list(user(b, READER))).extracting(SiteRules.Listed::name).doesNotContain("Private rules");
        assertThat(rules.publish(user(b, ADMIN), set.id(), 3L, "r", "192.0.2.1"))
                .isInstanceOf(SiteRules.Result.NotFound.class);
        // A room of organization B cannot be assigned to a set of A: it looks unknown.
        UUID foreign = room(b, "Foreign room");
        assertThat(rules.assign(user(a, ADMIN), set.id(), List.of(foreign), "r", "192.0.2.1"))
                .isInstanceOf(SiteRules.Result.NotFound.class);
    }

    @Test
    void aDraftChangeRecordsTheAddedAndRemovedEntries() {
        SiteRules.Details set = create(a, "Traced", "block");
        set = change(set, List.of("one.example", "two.example"), List.of());
        change(set, List.of("two.example", "three.example"), List.of("three.example/page"));
        String details = sql("SELECT details::text FROM audit.organization_record WHERE action = 'siterules.changed'"
                + " AND target_id = '" + set.id() + "' ORDER BY position DESC LIMIT 1;");
        assertThat(details).contains("\"domains_added\": \"three.example\"", "\"domains_removed\": \"one.example\"",
                "\"pages_added\": \"three.example/page\"");
    }

    @Test
    void deletingARoomEndsItsAssignmentWithARecordOnTheRuleSet() {
        SiteRules.Details set = create(a, "Room ends", "block");
        set = change(set, List.of("games.example"), List.of());
        rules.publish(user(a, ADMIN), set.id(), set.revision(), "r", "192.0.2.1");
        UUID room = room(a, "Room 9");
        rules.assign(user(a, ADMIN), set.id(), List.of(room), "r", "192.0.2.1");
        ConsolePrincipal admin = user(a, Set.of("group.manage", "device.read"));
        new uz.classguard.device.internal.DeviceRooms(storage, audit, () -> false, rules, Clock.systemUTC())
                .deleteRoom(admin, room, "r", "192.0.2.1");
        assertThat(rules.details(user(a, READER), set.id()).orElseThrow().rooms()).isEmpty();
        assertThat(records("siterules.assignment_changed", set.id())).isEqualTo(2);
        assertThat(sql("SELECT details->>'site_rules_ended' FROM audit.organization_record WHERE action ="
                + " 'room.deleted' AND target_id = '" + room + "';")).isEqualTo("Room ends");
        // Without rooms the set can now be archived.
        assertThat(rules.archive(user(a, ADMIN), set.id(), "r", "192.0.2.1")).isInstanceOf(SiteRules.Result.Done.class);
    }

    @Test
    void aSetCanBlockProgramsAloneAndAProgramModeNeedsAProgram() {
        SiteRules.Details set = create(a, "No games", "block");
        SiteRules.Details blocking = ((SiteRules.Result.Done) rules.change(user(a, ADMIN), set.id(),
                null, null, null, null, "block", List.of(), set.revision(), "r", "192.0.2.1")).rules();
        // A program mode without a program is refused when publishing.
        assertThat(rules.publish(user(a, ADMIN), set.id(), blocking.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Invalid("apps"));
        SiteRules.Details games = ((SiteRules.Result.Done) rules.change(user(a, ADMIN), set.id(), null, null, null,
                null, null, List.of("Steam.exe", "C:/Games"), blocking.revision(), "r", "192.0.2.1")).rules();
        assertThat(games.draft()).isEqualTo(new SiteRules.Content("block", List.of(), List.of(), "block",
                List.of("steam.exe", "c:\\games\\")));
        // Programs only, no site: publishable.
        assertThat(rules.publish(user(a, ADMIN), set.id(), games.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Published(1, games.revision() + 1));
        SiteRules.Details published = rules.details(user(a, READER), set.id()).orElseThrow();
        assertThat(published.versions().get(0).content().apps()).containsExactly("steam.exe", "c:\\games\\");
        assertThat(published.draftPublished()).isTrue();

        // Sites "allow only" still need a site even with programs.
        SiteRules.Details lab = create(a, "Allow only programs", "allow_only");
        SiteRules.Details labApps = ((SiteRules.Result.Done) rules.change(user(a, ADMIN), lab.id(), null, null, null,
                null, "allow_only", List.of("word.exe"), lab.revision(), "r", "192.0.2.1")).rules();
        assertThat(rules.publish(user(a, ADMIN), lab.id(), labApps.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Invalid("entries"));

        // Turning programs off again needs a site to publish.
        SiteRules.Details off = ((SiteRules.Result.Done) rules.change(user(a, ADMIN), set.id(), null, null, null,
                null, "off", List.of(), published.revision(), "r", "192.0.2.1")).rules();
        assertThat(rules.publish(user(a, ADMIN), set.id(), off.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Invalid("entries"));
        assertThat(records("siterules.changed", set.id())).isEqualTo(3);

        // The tables keep a program mode without programs and upper-case entries out.
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "UPDATE app.site_rule_set SET draft_apps = '{\"Steam.exe\"}' WHERE id = ?", set.id())))
                .isInstanceOf(StorageException.class);
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.site_rule_version (organization_id, rule_set_id, version, mode, domains, pages,"
                        + " app_mode, apps, published_at, published_by, published_by_name)"
                        + " VALUES (?, ?, 9, 'block', '{}', '{}', 'block', '{}', now(), ?, 'x')", a, set.id(),
                UUID.randomUUID()))).isInstanceOf(StorageException.class);
    }

    @Test
    void theTablesRefuseEntriesTheApplicationWouldNeverWrite() {
        SiteRules.Details set = create(a, "Bounds", "block");
        for (String bad : new String[] {"'{\"Upper.example\"}'", "'{\"a b.example\"}'", "'{\"\"}'", "ARRAY[NULL]::text[]",
                "ARRAY['a.example' || chr(10) || 'b.example']", "ARRAY[repeat('a', 254)]"}) {
            assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                    "UPDATE app.site_rule_set SET draft_domains = " + bad + " WHERE id = ?", set.id())))
                    .as(bad).isInstanceOf(StorageException.class);
        }
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "UPDATE app.site_rule_set SET draft_pages = ARRAY['a.example/' || repeat('x', 2000)] WHERE id = ?",
                set.id()))).isInstanceOf(StorageException.class);
        // A page of 2,000 characters fits; a current version must exist.
        storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "UPDATE app.site_rule_set SET draft_pages = ARRAY['a.example/' || repeat('x', 1990)] WHERE id = ?",
                set.id()));
        assertThatThrownBy(() -> storage.inOrganization(a, Access.READ_WRITE, s -> s.update(
                "UPDATE app.site_rule_set SET current_version = 7 WHERE id = ?", set.id())))
                .isInstanceOf(StorageException.class);
    }

    @Test
    void longAuditListsAreCutWithTheNumberLeftOut() {
        List<String> many = new java.util.ArrayList<>();
        for (int i = 0; i < 100; i++) {
            many.add("site-number-" + i + ".example");
        }
        String text = SiteRules.list(many);
        assertThat(text.length()).isLessThanOrEqualTo(500);
        assertThat(text).startsWith("site-number-0.example, site-number-1.example").matches(".* \\(\\+\\d+ more\\)");
        assertThat(SiteRules.list(List.of("a.example", "b.example"))).isEqualTo("a.example, b.example");
    }

    /** POL-01: a template fills the draft of a new block rule set; nothing is published by it. */
    @Test
    void aTemplateStartsTheDraftWithItsDomains() {
        SiteRules.Details games = ((SiteRules.Result.Done) rules.create(user(a, ADMIN), "Games from template", null,
                "games", "r", "192.0.2.1")).rules();
        assertThat(games.draft().mode()).isEqualTo("block");
        assertThat(games.draft().domains()).isEqualTo(SiteTemplates.find("games").orElseThrow().domains());
        assertThat(games.currentVersion()).isNull();
        assertThat(sql("SELECT (details->>'template') || '|' || (details->>'domains') FROM audit.organization_record"
                + " WHERE organization_id = '" + a.value() + "' AND action = 'siterules.created' AND target_id = '"
                + games.id() + "';")).isEqualTo("games|" + games.draft().domains().size());
        assertThatThrownBy(() -> rules.create(user(a, ADMIN), "Unknown template", null, "weather", "r", "192.0.2.1"))
                .isInstanceOf(PolicyInvalid.class);
        assertThatThrownBy(() -> rules.create(user(a, ADMIN), "Allow template", "allow_only", "games", "r",
                "192.0.2.1")).isInstanceOf(PolicyInvalid.class);
    }
}
