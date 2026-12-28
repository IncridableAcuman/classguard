package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.device.internal.DeviceGroupReach;
import uz.classguard.device.internal.DeviceRoomReach;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * DNS filtering against PostgreSQL as the application account (map 8.13 to 8.15, D-261, D-262): the switch and its
 * place in the signed rules, storing the counts of an agent (largest value of a day kept, unknown rule sets skipped,
 * only active devices), and the statistics with a limited reader. The agent's key is replaced by a fixed claim.
 */
class WebBlocksDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static EffectiveRules effective;
    private static ClaimedIdentity identity;
    private static WebBlocks blocks;

    /** Claims the device given in {@link #claim}; the state comes from the database like the real identity. */
    static final class ClaimedIdentity implements AgentIdentity {
        volatile Claim claim;

        @Override
        public Optional<Claim> claim(Object connectionCertificates) {
            return Optional.ofNullable(claim);
        }

        @Override
        public Check check(StorageSession session, Claim claim, boolean forUpdate) {
            return session.queryOne("SELECT name, state FROM app.device WHERE id = ?", claim.device())
                    .<Check>map(r -> new Check.Valid(claim.device(), r.getString("name"), r.getString("state"), false))
                    .orElse(new Check.Refused());
        }
    }

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rules = new SiteRules(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        effective = new EffectiveRules(storage, new DeviceRoomReach(), new DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage), new EffectiveRulesDatabaseTest.TestKey(),
                Clock.systemUTC());
        identity = new ClaimedIdentity();
        blocks = new WebBlocks(storage, identity, audit, () -> false, Clock.systemUTC());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization() {
        String name = "wb-" + UUID.randomUUID().toString().substring(0, 8);
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal admin(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static ConsolePrincipal limited(OrganizationId org, Set<UUID> rooms) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Teacher", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now(), AccessScope.limited(Set.of(), rooms));
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID room(OrganizationId org) {
        UUID branch = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'Branch " + branch + "', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + id + "', '" + branch + "', 'Room " + id + "', now(), 1);");
        return id;
    }

    private static UUID device(OrganizationId org, UUID room, String state) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + ("active".equals(state) ? ", activated_at" : "") + ") VALUES ('" + org.value() + "', '"
                + id + "', 'PC-" + id + "', 'windows', '" + state + "', 'corporate', now(), false, 1"
                + ("active".equals(state) ? ", now()" : "") + ");"
                + (room == null ? "" : " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                        + " VALUES ('" + org.value() + "', '" + id + "', '" + room + "', now());"));
        return id;
    }

    private static UUID ruleSet(OrganizationId org) {
        return ((SiteRules.Result.Done) rules.create(admin(org), "Set " + UUID.randomUUID(), "block", "r",
                "192.0.2.1")).rules().id();
    }

    private static String today() {
        return LocalDate.now(ZoneId.of("Asia/Tashkent")).toString();
    }

    private static WebBlocks.Outcome send(OrganizationId org, UUID device, WebBlocks.Count... counts) {
        identity.claim = new AgentIdentity.Claim(org, device, "f");
        return blocks.report(List.of(counts), null);
    }

    @Test
    void theSwitchIsOffUntilTurnedOnAndThenTravelsInTheSignedRules() {
        OrganizationId org = organization();
        UUID device = device(org, room(org), "active");
        assertThat(blocks.setting(admin(org)).dnsFilter()).isFalse();
        String before = effective.preview(admin(org), device).orElseThrow().checksum();
        assertThat(effective.preview(admin(org), device).orElseThrow().content()).doesNotContainKey("dnsFilter");

        WebBlocks.Setting on = ((WebBlocks.Change.Done) blocks.change(admin(org), true, 0L, "r", "192.0.2.1"))
                .setting();
        assertThat(on.dnsFilter()).isTrue();
        assertThat(on.revision()).isEqualTo(1);
        assertThat(effective.preview(admin(org), device).orElseThrow().content()).containsEntry("dnsFilter", true);
        assertThat(effective.preview(admin(org), device).orElseThrow().checksum()).isNotEqualTo(before);
        assertThat(blocks.change(admin(org), false, 0L, "r", "192.0.2.1"))
                .isInstanceOf(WebBlocks.Change.OldRevision.class);
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'siterules.dns_filter_changed';").strip()).isEqualTo("1");

        blocks.change(admin(org), false, 1L, "r", "192.0.2.1");
        assertThat(effective.preview(admin(org), device).orElseThrow().checksum()).isEqualTo(before);
        assertThatThrownBy(() -> blocks.change(limited(org, Set.of()), true, 2L, "r", "192.0.2.1"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void countsKeepTheLargestValueOfADaySkipUnknownSetsAndComeOnlyFromActiveDevices() {
        OrganizationId org = organization();
        UUID room = room(org);
        UUID device = device(org, room, "active");
        UUID set = ruleSet(org);
        String day = today();

        assertThat(send(org, device, new WebBlocks.Count(day, set.toString(), 5L),
                new WebBlocks.Count(day, UUID.randomUUID().toString(), 9L)))
                .isEqualTo(new WebBlocks.Outcome.Stored(1));
        send(org, device, new WebBlocks.Count(day, set.toString(), 3L)); // a lost file on the computer
        send(org, device, new WebBlocks.Count(day, set.toString(), 5L)); // a repeat
        assertThat(sql("SELECT count FROM app.web_block_count WHERE device_id = '" + device + "';").strip())
                .isEqualTo("5");
        send(org, device, new WebBlocks.Count(day, set.toString(), 8L));
        assertThat(sql("SELECT count FROM app.web_block_count WHERE device_id = '" + device + "';").strip())
                .isEqualTo("8");

        UUID pending = device(org, room, "pending");
        assertThat(send(org, pending, new WebBlocks.Count(day, set.toString(), 1L)))
                .isInstanceOf(WebBlocks.Outcome.NotActive.class);
        assertThat(send(org, device, new WebBlocks.Count("2020-01-01", set.toString(), 1L)))
                .isEqualTo(new WebBlocks.Outcome.Invalid("day"));
    }

    @Test
    void statisticsAddUpByDayRuleSetAndRoomWithinTheReadersScope() {
        OrganizationId org = organization();
        UUID roomA = room(org);
        UUID roomB = room(org);
        UUID a1 = device(org, roomA, "active");
        UUID a2 = device(org, roomA, "active");
        UUID b1 = device(org, roomB, "active");
        UUID games = ruleSet(org);
        UUID social = ruleSet(org);
        String day = today();
        send(org, a1, new WebBlocks.Count(day, games.toString(), 4L), new WebBlocks.Count(day, social.toString(), 1L));
        send(org, a2, new WebBlocks.Count(day, games.toString(), 2L));
        send(org, b1, new WebBlocks.Count(day, social.toString(), 10L));

        WebBlocks.Statistics all = blocks.statistics(admin(org), 7, null, null);
        assertThat(all.total()).isEqualTo(17);
        assertThat(all.devices()).isEqualTo(3);
        assertThat(all.byDay()).hasSize(7);
        assertThat(all.byDay().getLast()).isEqualTo(new WebBlocks.DayTotal(day, 17));
        assertThat(all.byRuleSet()).extracting(WebBlocks.RuleSetTotal::id, WebBlocks.RuleSetTotal::count)
                .containsExactly(tuple(social, 11L),
                        tuple(games, 6L));
        assertThat(all.byRoom()).extracting(WebBlocks.RoomTotal::id).containsExactly(roomB, roomA);

        WebBlocks.Statistics teacher = blocks.statistics(limited(org, Set.of(roomA)), 7, null, null);
        assertThat(teacher.total()).isEqualTo(7);
        assertThat(teacher.byRoom()).extracting(WebBlocks.RoomTotal::id).containsExactly(roomA);
        assertThat(blocks.statistics(admin(org), 30, null, roomB).total()).isEqualTo(10);
        assertThatThrownBy(() -> blocks.statistics(admin(org), 5, null, null)).isInstanceOf(PolicyInvalid.class);

        OrganizationId other = organization();
        assertThat(blocks.statistics(admin(other), 7, null, null).total()).isZero();
    }

    @Test
    void theDashboardAndTheWebFilteringReportShowTheBlockedCounts() {
        OrganizationId org = organization();
        UUID roomA = room(org);
        UUID roomB = room(org);
        UUID a = device(org, roomA, "active");
        UUID b = device(org, roomB, "active");
        UUID set = ruleSet(org);
        String day = today();
        String tenDaysAgo = LocalDate.parse(day).minusDays(10).toString();
        send(org, a, new WebBlocks.Count(day, set.toString(), 4L), new WebBlocks.Count(tenDaysAgo, set.toString(), 6L));
        send(org, b, new WebBlocks.Count(day, set.toString(), 20L));

        Dashboard dashboard = new Dashboard(storage, audit, new uz.classguard.device.internal.DeviceFleetStatistics(),
                effective);
        Dashboard.WebFiltering all = dashboard.overview(admin(org)).webFiltering();
        assertThat(all.blockedLast7Days()).isEqualTo(24);
        assertThat(all.blockedLast30Days()).isEqualTo(30);
        Dashboard.WebFiltering teacher = dashboard.overview(limited(org, Set.of(roomA))).webFiltering();
        assertThat(teacher.blockedLast7Days()).isEqualTo(4);
        assertThat(teacher.blockedLast30Days()).isEqualTo(10);
        assertThat(dashboard.overview(admin(org), new uz.classguard.device.api.FleetStatistics.Place(null, roomB))
                .webFiltering().blockedLast30Days()).isEqualTo(20);
        assertThat(dashboard.export(admin(org), "web_filtering", 30, "req-wb", "192.0.2.1").orElseThrow().rows())
                .contains(List.of("blocked lookups", "last 30 days", "30"));

        List<uz.classguard.platform.api.ReportSource.Section> report = new PolicyReports.WebFiltering(rules, effective,
                blocks).build(admin(org), null, null, "en");
        assertThat(report).extracting(uz.classguard.platform.api.ReportSource.Section::title).contains(
                "Blocked lookups in the last 30 days", "Blocked lookups by room", "Blocked lookups by day");
        assertThat(report.get(2).rows().get(0)).containsExactly("All rule sets", "30");
        assertThat(report.get(3).rows()).hasSize(2);
        assertThat(report.get(4).rows()).hasSize(30);
        assertThat(report.get(4).rows().getLast()).containsExactly(day, "24");
    }
}
