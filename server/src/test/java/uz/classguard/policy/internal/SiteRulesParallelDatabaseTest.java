package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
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
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Parallel assignments of website rule sets against PostgreSQL (audit of 4c6c7a7, C-2 LOW): the rooms are locked
 * FOR UPDATE, so assignments of one room wait for each other instead of failing on its primary key; the room ends in
 * exactly one set.
 */
class SiteRulesParallelDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static OrganizationId org;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rules = new SiteRules(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org parallel", "sites-parallel", "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static ConsolePrincipal admin() {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID room(String name) {
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'Branch " + room + "', now(), 1); INSERT INTO app.room (organization_id, id, branch_id,"
                + " name, created_at, revision) VALUES ('" + org.value() + "', '" + room + "', '" + branch + "', '"
                + name + "', now(), 1);");
        return room;
    }

    /** A published set (assignable). */
    private static UUID published(String name) {
        SiteRules.Details d = ((SiteRules.Result.Done) rules.create(admin(), name, "block", "r", "192.0.2.1")).rules();
        d = ((SiteRules.Result.Done) rules.change(admin(), d.id(), null, null, List.of("games.example"), null,
                d.revision(), "r", "192.0.2.1")).rules();
        assertThat(rules.publish(admin(), d.id(), d.revision(), "r", "192.0.2.1"))
                .isInstanceOf(SiteRules.Result.Published.class);
        return d.id();
    }

    @Test
    void parallelFirstAssignmentsOfOneRoomWaitAndTheRoomEndsInOneSet() throws Exception {
        List<UUID> sets = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sets.add(published("Parallel " + i));
        }
        UUID room = room("Room P");

        List<SiteRules.Result> results = parallel(6, i -> rules.assign(admin(), sets.get(i), List.of(room), "r",
                "192.0.2.1"));

        assertThat(results).allMatch(SiteRules.Result.Rooms.class::isInstance);
        assertThat(sql("SELECT count(*) FROM app.room_site_rules WHERE room_id = '" + room + "';")).isEqualTo("1");
    }

    /** Runs the work n times at once (all start together); any exception fails the test. */
    private static List<SiteRules.Result> parallel(int n, IntFunction<SiteRules.Result> work) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            CyclicBarrier start = new CyclicBarrier(n);
            List<Future<SiteRules.Result>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return work.apply(index);
                }));
            }
            List<SiteRules.Result> results = new ArrayList<>();
            for (Future<SiteRules.Result> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
