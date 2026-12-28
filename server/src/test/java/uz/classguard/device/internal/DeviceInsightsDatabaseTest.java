package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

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
 * AI IT operations part 1 (D-278) on stored numbers: health, the causes of a slow room, questions, capacity, the
 * reach of a limited user, and a confirmed fix that becomes device tasks with one audit record.
 */
class DeviceInsightsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceInsights insights;
    private static int counter;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        DeviceTasks tasks = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC());
        insights = new DeviceInsights(storage, audit, () -> false, tasks);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private record School(OrganizationId id, ConsolePrincipal admin, UUID room, UUID otherRoom) {
    }

    private static School school() {
        String name = "insight-" + (++counter);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID user = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, revision) VALUES ('" + org.value() + "', '" + user + "', 'it@" + name + ".test', 'IT',"
                + " 'it_administrator', 'organization', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);"
                + " INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + branch + "', 'B', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + room + "', '" + branch + "', '203', now(), 1), ('" + org.value() + "', '"
                + other + "', '" + branch + "', '204', now(), 1);");
        return new School(org, principal(org, user, AccessScope.ORGANIZATION), room, other);
    }

    private static ConsolePrincipal principal(OrganizationId org, UUID user, AccessScope scope) {
        return new ConsolePrincipal(org, user, "IT", UUID.randomUUID(), Set.of("device.read", "device.manage"),
                Instant.now().plusSeconds(600), Instant.now(), scope);
    }

    /**
     * An active computer in a room with 8 days of hourly numbers: processor at {@code cpu} percent (the last 6 hours at
     * {@code recentCpu}), memory at {@code memory} percent of 4 GiB, a 100 GiB disk at {@code diskUsedGb}.
     */
    private static UUID device(School school, UUID room, String name, double cpu, double recentCpu, double memory,
            int diskUsedGb) {
        UUID id = UUID.randomUUID();
        String org = school.id().value().toString();
        long total = 4L << 30;
        long used = (long) (total * memory / 100);
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at) VALUES ('" + org + "', '" + id + "', '" + name + "', 'windows', 'active',"
                + " 'corporate', now() - interval '9 days', false, 1, now() - interval '9 days');"
                + " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('" + org
                + "', '" + id + "', '" + room + "', now());"
                + " INSERT INTO app.device_metric_hour (organization_id, device_id, hour_start, samples, cpu_sum,"
                + " cpu_count, cpu_max, memory_used_sum, memory_count, memory_used_max, memory_total_bytes,"
                + " disk_used_max, disk_total_bytes, net_sent_bytes, net_received_bytes)"
                + " SELECT '" + org + "', '" + id + "', h, 12,"
                + " 12 * (CASE WHEN h >= now() - interval '6 hours' THEN " + recentCpu + " ELSE " + cpu
                + " + (extract(hour FROM h)::int % 3) END), 12, 99, 12::numeric * " + used + ", 12, " + used + ", "
                + total + ", " + ((long) diskUsedGb << 30) + ", " + (100L << 30) + ", 1000000, 1000000"
                + " FROM generate_series(date_trunc('hour', now()) - interval '192 hours', date_trunc('hour', now()),"
                + " interval '1 hour') AS h;");
        return id;
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void aSlowRoomIsExplainedAndAConfirmedFixBecomesDeviceTasks() {
        School school = school();
        UUID slow1 = device(school, school.room(), "PC-203-01", 20, 90, 92, 40);
        UUID slow2 = device(school, school.room(), "PC-203-02", 20, 90, 91, 40);
        UUID calm = device(school, school.room(), "PC-203-03", 20, 20, 40, 40);
        UUID other = device(school, school.otherRoom(), "PC-204-01", 20, 20, 40, 97);
        // A failing disk and an open problem on the calm computer.
        String org = school.id().value().toString();
        sql("INSERT INTO app.device_health (organization_id, device_id, read_at) VALUES ('" + org + "', '" + calm
                + "', now()); INSERT INTO app.device_disk_health (organization_id, device_id, position, name, status)"
                + " VALUES ('" + org + "', '" + calm + "', 0, 'Disk 0', 'failing');"
                + " INSERT INTO app.device_alert (organization_id, id, device_id, kind, level, opened_at, seen_at)"
                + " VALUES ('" + org + "', gen_random_uuid(), '" + calm + "', 'rules_failing', 'warning', now(), now());");

        DeviceInsights.Overview all = insights.overview(school.admin(), null);
        assertThat(all.devices()).hasSize(4);
        InsightRules.DeviceHealth worst = all.devices().get(0);
        assertThat(worst.id()).isEqualTo(calm);
        assertThat(worst.findings()).extracting(InsightRules.Finding::kind).containsExactly("disk_failing",
                "rules_failing");
        InsightRules.DeviceHealth s1 = all.devices().stream().filter(d -> d.id().equals(slow1)).findFirst().orElseThrow();
        assertThat(s1.findings()).extracting(InsightRules.Finding::kind).contains("memory_pressure", "anomaly_cpu");
        assertThat(all.devices().stream().filter(d -> d.id().equals(other)).findFirst().orElseThrow().findings())
                .extracting(InsightRules.Finding::kind).containsExactly("disk_low");

        // The question of the PO's example.
        DeviceInsights.Answer answer = insights.ask(school.admin(),
                "Nima sababdan 203-xonadagi kompyuterlar sekin ishlayapti?");
        assertThat(answer.intent()).isEqualTo("causes");
        assertThat(answer.scope()).isEqualTo("room");
        assertThat(answer.id()).isEqualTo(school.room());
        assertThat(answer.causes().devices()).isEqualTo(3);
        assertThat(answer.causes().causes()).extracting(InsightRules.Cause::kind)
                .startsWith("disk_failing").contains("memory_pressure", "anomaly_cpu", "room_memory_short");
        assertThat(answer.causes().notCollected()).isEmpty();
        InsightRules.Cause memory = answer.causes().causes().stream().filter(c -> c.kind().equals("memory_pressure"))
                .findFirst().orElseThrow();
        assertThat(memory.deviceIds()).containsExactlyInAnyOrder(slow1, slow2);
        assertThat(memory.fixes()).containsExactly("restart");

        assertThat(insights.roomCauses(school.admin(), school.room())).hasValueSatisfying(c ->
                assertThat(c.name()).isEqualTo("203"));
        assertThat(insights.capacity(school.admin())).filteredOn(c -> c.roomId().equals(school.room()))
                .singleElement().satisfies(c -> assertThat(c.needs()).contains("memory").doesNotContain("computers"));
        // Map 23.7: room 203 is meant for 5 people and has 3 computers.
        sql("INSERT INTO app.room_condition (organization_id, room_id, capacity) VALUES ('" + school.id().value()
                + "', '" + school.room() + "', 5);");
        assertThat(insights.capacity(school.admin())).filteredOn(c -> c.roomId().equals(school.room()))
                .singleElement().satisfies(c -> {
                    assertThat(c.needs()).contains("computers");
                    assertThat(c.seats()).isEqualTo(5);
                    assertThat(c.missingComputers()).isEqualTo(2);
                });

        // A user limited to room 204 sees nothing of room 203.
        UUID teacher = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, revision) VALUES ('" + org + "', '" + teacher + "', 'lab-" + counter + "@example.org',"
                + " 'Lab', 'it_administrator', 'organization', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19',"
                + " now(), 1);");
        ConsolePrincipal limited = principal(school.id(), teacher,
                AccessScope.limited(Set.of(), Set.of(school.otherRoom())));
        assertThat(insights.overview(limited, null).devices()).extracting(InsightRules.DeviceHealth::id)
                .containsExactly(other);
        assertThat(insights.roomCauses(limited, school.room())).isEmpty();
        assertThat(insights.deviceCauses(limited, slow1)).isEmpty();

        // The admin confirms the restart of the two computers; a fix outside the list is refused.
        assertThat(insights.confirm(school.admin(), "format_disk", List.of(slow1), "r", null))
                .isEqualTo(new DeviceInsights.Fix.Invalid("fix"));
        assertThat(insights.confirm(school.admin(), "restart", List.of(), "r", null))
                .isEqualTo(new DeviceInsights.Fix.Invalid("deviceIds"));
        assertThat(insights.confirm(school.admin(), "restart", memory.deviceIds(), "r", "192.0.2.1"))
                .isEqualTo(new DeviceInsights.Fix.Done("restart", 2, 0));
        assertThat(sql("SELECT count(*) FROM app.device_task WHERE organization_id = '" + org
                + "' AND kind = 'restart' AND state = 'waiting';")).isEqualTo("2");
        assertThat(insights.confirm(limited, "flush_dns", List.of(slow1, other), "r", null))
                .isEqualTo(new DeviceInsights.Fix.Done("flush_dns", 1, 1));
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org
                + "' AND action = 'insights.fix_confirmed';")).isEqualTo("2");
    }
}
