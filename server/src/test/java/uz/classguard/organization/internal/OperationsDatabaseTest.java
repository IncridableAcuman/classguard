package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.List;
import java.util.Map;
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
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.ServiceHealth;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.internal.service.JdbcServiceState;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Map section 18 (FR-ADM-004, D-222 to D-224, change file 0050) against PostgreSQL as the application account. */
class OperationsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static ServiceState state;
    private static Operations operations;
    private static OrganizationId school;
    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "Olim Operator", "192.0.2.4",
            "req-ops");
    private static volatile boolean databaseHealthy = true;
    private static volatile Map<String, Object> backup = Map.of("configured", false, "warnings", List.of());

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        state = new JdbcServiceState(storage, Clock.systemUTC());
        ServiceHealth health = new ServiceHealth() {
            @Override
            public boolean databaseHealthy() {
                return databaseHealthy;
            }

            @Override
            public int structureVersion() {
                return 50;
            }

            @Override
            public Map<String, Object> backup() {
                return backup;
            }
        };
        operations = new Operations(storage, audit, health, state);
        school = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("School 7", "school-7-ops", "owner@example.org", null), OPERATOR))
                .organization();
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static String platformActions() {
        return sql("SELECT coalesce(string_agg(action || ':' || coalesce(target_name, ''), ',' ORDER BY position),"
                + " '-') FROM audit.platform_record WHERE request_id = 'req-ops';");
    }

    @Test
    void theViewShowsJobsOrganizationTotalsAndFailedParts() {
        sql("UPDATE app.job SET last_result = 'failed' WHERE name = 'report_schedule';"
                + " UPDATE app.job SET last_result = 'success', next_start_at = now() - interval '1 hour',"
                + " locked_until = NULL, locked_by = NULL WHERE name = 'dashboard_snapshot';");
        databaseHealthy = false;
        backup = Map.of("configured", true, "warnings", List.of("wal_stale"));
        try {
            Operations.View v = operations.view();
            Map<String, String> jobs = Operations.labels(v.jobs());
            assertThat(jobs).containsEntry("report_schedule", "failed").containsEntry("dashboard_snapshot", "late")
                    .containsKeys("alert_check", "audit_anchor", "audit_check");
            assertThat(v.database()).isEqualTo("failed");
            assertThat(v.logArchive()).isEqualTo("behind");
            assertThat(v.warnings()).contains("database_failed", "job_failed:report_schedule",
                    "job_late:dashboard_snapshot", "log_archive_behind", "backup_warnings");
            Operations.OrganizationTotal total = v.organizations().stream()
                    .filter(o -> o.id().equals(school.value())).findFirst().orElseThrow();
            assertThat(total.name()).isEqualTo("School 7");
            assertThat(total.devices()).isZero();
            assertThat(v.organizationsComplete()).isTrue();
        } finally {
            databaseHealthy = true;
            backup = Map.of("configured", false, "warnings", List.of());
        }
        assertThat(Operations.logArchive(Map.of("configured", true, "warnings", List.of()))).isEqualTo("ok");
        assertThat(Operations.logArchive(Map.of("configured", true, "warnings", List.of("wal_error"))))
                .isEqualTo("failed");
        assertThat(Operations.logArchive(Map.of("configured", false))).isEqualTo("off");
    }

    @Test
    void aPausedJobIsNotClaimedEvenWhenARunningServerFinishesItAndResumingStartsItAtOnce() {
        assertThat(operations.pauseJob("audit_anchor", OPERATOR)).isEqualTo(new Operations.Result.Done());
        assertThat(sql("SELECT next_start_at = 'infinity' AND paused_by_name = 'Olim Operator' FROM app.job"
                + " WHERE name = 'audit_anchor';")).isEqualTo("t");
        // A server that finished a run sets the next start; the pause keeps it at infinity.
        storage.inPlatform(uz.classguard.platform.api.Access.READ_WRITE, s -> s.update("UPDATE app.job SET"
                + " next_start_at = now() + interval '1 hour', last_result = 'success' WHERE name = 'audit_anchor'"));
        assertThat(sql("SELECT next_start_at = 'infinity' FROM app.job WHERE name = 'audit_anchor';")).isEqualTo("t");
        // The claim of every job finds nothing to start.
        int claimed = storage.inPlatform(uz.classguard.platform.api.Access.READ_WRITE, s -> s.update(
                "UPDATE app.job SET locked_until = now() + interval '1 minute', locked_by = 'x' WHERE name ="
                        + " 'audit_anchor' AND next_start_at <= now() AND (locked_until IS NULL OR locked_until <"
                        + " now())"));
        assertThat(claimed).isZero();
        assertThat(Operations.labels(operations.view().jobs())).containsEntry("audit_anchor", "paused");
        assertThat(operations.runJob("audit_anchor", OPERATOR))
                .isEqualTo(new Operations.Result.Conflict("job_paused"));

        assertThat(operations.resumeJob("audit_anchor", OPERATOR)).isEqualTo(new Operations.Result.Done());
        assertThat(sql("SELECT next_start_at <= now() AND paused_at IS NULL FROM app.job WHERE name = 'audit_anchor';"))
                .isEqualTo("t");
        sql("UPDATE app.job SET next_start_at = now() + interval '1 hour' WHERE name = 'audit_check';");
        assertThat(operations.runJob("audit_check", OPERATOR)).isEqualTo(new Operations.Result.Done());
        assertThat(sql("SELECT next_start_at <= now() FROM app.job WHERE name = 'audit_check';")).isEqualTo("t");
        assertThat(operations.runJob("no_such_job", OPERATOR)).isEqualTo(new Operations.Result.NotFound());
        assertThat(operations.runJob("Bad Name; --", OPERATOR)).isEqualTo(new Operations.Result.NotFound());
        assertThat(platformActions()).contains("job.paused:audit_anchor,job.resumed:audit_anchor,"
                + "job.run_requested:audit_check");
    }

    @Test
    void maintenanceModeIsSetChangedAndEndedWithItsMessage() {
        assertThat(operations.setMaintenance(true, " ", OPERATOR)).isEqualTo(new Operations.Result.Invalid("message"));
        assertThat(operations.setMaintenance(true, "Update until 14:00.", OPERATOR))
                .isEqualTo(new Operations.Result.Done());
        assertThat(state.maintenance()).hasValueSatisfying(m -> {
            assertThat(m.message()).isEqualTo("Update until 14:00.");
            assertThat(m.since()).isNotNull();
        });
        String since = sql("SELECT maintenance_since FROM app.service_setting;");
        operations.setMaintenance(true, "Update until 15:00.", OPERATOR);
        assertThat(sql("SELECT maintenance_since FROM app.service_setting;")).isEqualTo(since);
        assertThat(operations.setMaintenance(false, null, OPERATOR)).isEqualTo(new Operations.Result.Done());
        assertThat(state.maintenance()).isEmpty();
        assertThat(sql("SELECT string_agg(action, ',' ORDER BY position) FROM audit.platform_record"
                + " WHERE action LIKE 'service.maintenance%';"))
                .isEqualTo("service.maintenance_started,service.maintenance_changed,service.maintenance_ended");
    }

    @Test
    void aFeatureIsTurnedOffForOneOrganizationOnly() {
        OrganizationId other = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("School 8", "school-8-ops", "owner@example.org", null), OPERATOR))
                .organization();
        assertThat(operations.setFeature(school.value(), "reports", false, OPERATOR))
                .isEqualTo(new Operations.Result.Done());
        operations.setFeature(school.value(), "reports", false, OPERATOR); // no second record
        assertThat(state.enabled(school, "reports")).isFalse();
        assertThat(state.enabled(school, "room_live")).isTrue();
        assertThat(state.enabled(other, "reports")).isTrue();
        assertThat(operations.features(school.value())).contains(Set.of("reports"));
        assertThat(operations.features(UUID.randomUUID())).isEmpty();
        assertThat(operations.setFeature(UUID.randomUUID(), "reports", false, OPERATOR))
                .isEqualTo(new Operations.Result.NotFound());
        assertThat(operations.setFeature(school.value(), "games", false, OPERATOR))
                .isEqualTo(new Operations.Result.Invalid("feature"));
        operations.setFeature(school.value(), "reports", true, OPERATOR);
        assertThat(state.enabled(school, "reports")).isTrue();
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE action = 'organization.feature_changed'"
                + " AND target_id = '" + school.value() + "';")).isEqualTo("2");
    }

    @Test
    void organizationUsersCannotReadOrChangeTheServiceTables() {
        String denied = storage.inOrganization(school, uz.classguard.platform.api.Access.READ_ONLY,
                s -> s.query("SELECT feature FROM app.organization_feature_off").size()
                        + "/" + s.query("SELECT maintenance FROM app.service_setting").size());
        assertThat(denied).isEqualTo("0/0");
    }

    @Test
    void theStateIsKeptBrieflyAndDroppedOnRefresh() {
        sql("SET classguard.context = 'platform'; INSERT INTO app.organization_feature_off (organization_id, feature,"
                + " turned_off_at, turned_off_by_name) VALUES ('" + school.value() + "', 'room_live', now(), 'x');");
        state.refresh();
        assertThat(state.enabled(school, "room_live")).isFalse();
        sql("SET classguard.context = 'platform'; DELETE FROM app.organization_feature_off WHERE feature = 'room_live';");
        assertThat(state.enabled(school, "room_live")).isFalse(); // still the copy of this server
        state.refresh();
        assertThat(state.enabled(school, "room_live")).isTrue();
    }
}
