package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** FR-AUD-002 against PostgreSQL: outside values, the daily check and what it finds (AT-073, AT-117 in part). */
class AuditChainDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static ChainCheck check;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        check = new ChainCheck(storage);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(int records) {
        String name = "chain-" + UUID.randomUUID().toString().substring(0, 8);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        for (int i = 0; i < records; i++) {
            record(org, "user.changed", "user" + i + "@x.org");
        }
        return org;
    }

    private static void record(OrganizationId org, String action, String target) {
        record(org, action, target, new TreeMap<>());
    }

    private static void record(OrganizationId org, String action, String target, TreeMap<String, String> details) {
        storage.inOrganization(org, Access.READ_WRITE, s -> audit.recordInOrganization(s, new AuditRecord("r",
                ActorKind.USER, UUID.randomUUID(), "Aziza", "192.0.2.9", action, AuditResult.SUCCESS, "user",
                UUID.randomUUID(), target, details)));
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static List<String> kinds(ChainCheck.Result r) {
        return r.problems().stream().map(ChainCheck.Problem::kind).toList();
    }

    @Test
    void anUntouchedChainPassesAndItsOutsideValuesMatch(@TempDir Path directory) throws Exception {
        OrganizationId org = organization(5);
        AuditChainJob job = new AuditChainJob(storage, audit, new ChainAnchors(directory), Clock.systemUTC());
        assertThat(job.saveAnchors()).isTrue();
        record(org, "user.changed", "later@x.org");
        assertThat(job.saveAnchors()).isTrue();

        List<ChainAnchors.Anchor> outside = new ChainAnchors(directory).readAll().anchors().stream()
                .filter(a -> a.scope().equals("organization:" + org.value())).toList();
        assertThat(outside).extracting(ChainAnchors.Anchor::position).containsExactly(6L, 7L);
        ChainCheck.Result result = check.verify(org, outside);
        assertThat(result.problemCount()).isZero();
        assertThat(result.records()).isEqualTo(7);
        assertThat(result.outsideCompared()).isEqualTo(2);
        try (var files = Files.list(directory)) {
            assertThat(files.map(p -> p.getFileName().toString()).toList()).singleElement()
                    .asString().matches("audit-anchors-[0-9]{4}-[0-9]{2}\\.log");
        }
    }

    @Test
    void aChangedRecordIsFound() {
        OrganizationId org = organization(4);
        sql("UPDATE audit.organization_record SET actor_name = 'Someone else' WHERE organization_id = '"
                + org.value() + "' AND position = 3;");
        assertThat(kinds(check.verify(org, List.of()))).containsExactly("value_changed");
    }

    @Test
    void aRemovedOrInsertedRecordIsFound() {
        OrganizationId removed = organization(4);
        sql("DELETE FROM audit.organization_record WHERE organization_id = '" + removed.value()
                + "' AND position = 3;");
        assertThat(kinds(check.verify(removed, List.of()))).containsExactly("position_missing", "link_broken");

        OrganizationId last = organization(4);
        sql("DELETE FROM audit.organization_record WHERE organization_id = '" + last.value() + "' AND position = 5;");
        assertThat(kinds(check.verify(last, List.of()))).containsExactly("records_missing");

        OrganizationId inserted = organization(3);
        sql("INSERT INTO audit.organization_record SELECT organization_id, position, gen_random_uuid(), stored_at + interval '1 microsecond',"
                + " request_id, actor_kind, actor_id, actor_name, network_address, action, result, target_kind,"
                + " target_id, target_name, details, previous_value, chain_value FROM audit.organization_record"
                + " WHERE organization_id = '" + inserted.value() + "' AND position = 2;");
        assertThat(kinds(check.verify(inserted, List.of()))).contains("position_repeated");
    }

    @Test
    void aRecomputedEndIsFoundOnlyAgainstAnOutsideValue() {
        OrganizationId org = organization(3);
        Instant now = Instant.now();
        String real = sql("SELECT chain_value FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND position = 4;");
        String scope = "organization:" + org.value();
        assertThat(check.verify(org, List.of(new ChainAnchors.Anchor(now, scope, 4, real))).problemCount()).isZero();
        assertThat(kinds(check.verify(org, List.of(new ChainAnchors.Anchor(now, scope, 4, "f".repeat(64))))))
                .containsExactly("outside_value_differs");
        // Records removed at the end together with the state: only the outside value knows the chain was longer.
        assertThat(kinds(check.verify(org, List.of(new ChainAnchors.Anchor(now, scope, 9, real)))))
                .containsExactly("outside_record_missing");
    }

    @Test
    void retentionKeepsTheRestVerifiableAndAnUnexplainedStartIsFound() {
        OrganizationId org = organization(4);
        String value2 = sql("SELECT chain_value FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND position = 2;");
        TreeMap<String, String> details = new TreeMap<>();
        details.put("last_removed_position", "2");
        details.put("last_removed_value", value2);
        record(org, ChainCheck.REMOVED_ACTION, null, details);
        sql("DELETE FROM audit.organization_record WHERE organization_id = '" + org.value() + "' AND position <= 2;");
        String scope = "organization:" + org.value();
        ChainCheck.Result result = check.verify(org, List.of(new ChainAnchors.Anchor(Instant.now(), scope, 1,
                "0".repeat(64))));
        assertThat(result.problemCount()).isZero();
        assertThat(result.outsideCompared()).isZero(); // the saved value of a removed record is not compared

        OrganizationId cut = organization(4);
        sql("DELETE FROM audit.organization_record WHERE organization_id = '" + cut.value() + "' AND position <= 2;");
        assertThat(kinds(check.verify(cut, List.of()))).containsExactly("start_unknown");
    }

    @Test
    void theDailyCheckRecordsItsResultInThePlatformLog(@TempDir Path directory) throws Exception {
        AuditChainJob job = new AuditChainJob(storage, audit, new ChainAnchors(directory), Clock.systemUTC());
        job.saveAnchors();
        Files.writeString(directory.resolve("audit-anchors-2026-01.log"), "v1 broken line\n");
        AuditChainJob.Checked checked = job.checkAll();
        assertThat(checked.outsideBadLines()).isEqualTo(1);
        assertThat(checked.passed()).isFalse();
        assertThat(sql("SELECT result || '|' || (details ->> 'outside') || '|' || (details ->> 'outside_bad_lines')"
                + " FROM audit.platform_record WHERE action = 'audit.chain_checked' ORDER BY position DESC LIMIT 1;"))
                .isEqualTo("failed|directory|1");
        assertThat(new AuditChains(storage).lastCheck().result()).isEqualTo("failed");

        AuditChainJob none = new AuditChainJob(storage, audit, null, Clock.systemUTC());
        assertThat(none.saveAnchors()).isFalse();
        assertThat(sql("SELECT count(*) FROM app.job WHERE name IN ('audit_anchor', 'audit_check');")).isEqualTo("2");
    }
}
