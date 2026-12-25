package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.audit.api.StoredAuditRecord;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * The audit log against the real database with the application account (FR-AUD-001, FR-AUD-002): chains without gap,
 * values that can be computed again from the stored columns, own rows only, no change or removal, both chains in one
 * transaction, parallel writers, and a record outside every part refused.
 */
class AuditLogTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static final JdbcAuditLog AUDIT = new JdbcAuditLog();

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId newOrganization() {
        OrganizationId organization = new OrganizationId(UUID.randomUUID());
        storage.inOrganization(organization, Access.READ_WRITE, s -> {
            AUDIT.startOrganizationChain(s);
            return null;
        });
        return organization;
    }

    private static AuditRecord record(String action, String note) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("note", note);
        return new AuditRecord(UUID.randomUUID().toString(), ActorKind.OPERATOR, UUID.randomUUID(), "Operator One",
                "192.0.2.7", action, AuditResult.SUCCESS, "organization", UUID.randomUUID(), "school", details);
    }

    /** Computes every chain value again from the stored columns, as the daily check will. */
    private static void assertChainValid(List<Row> rows, String scope) {
        String previous = ChainValue.GENESIS;
        long position = 0;
        for (Row row : rows) {
            position++;
            assertThat(row.getLong("position")).isEqualTo(position);
            assertThat(row.getString("previous_value")).isEqualTo(previous);
            TreeMap<String, String> details = new TreeMap<>();
            String json = row.getString("details");
            if (!json.equals("{}")) {
                for (String pair : json.substring(1, json.length() - 1).split(", ")) {
                    String[] kv = pair.split(": ", 2);
                    details.put(kv[0].substring(1, kv[0].length() - 1), kv[1].substring(1, kv[1].length() - 1));
                }
            }
            AuditRecord stored = new AuditRecord(row.getString("request_id"),
                    ActorKind.valueOf(row.getString("actor_kind").toUpperCase(java.util.Locale.ROOT)),
                    row.getUuid("actor_id"), row.getString("actor_name"), row.getString("network_address"),
                    row.getString("action"), AuditResult.valueOf(row.getString("result").toUpperCase(java.util.Locale.ROOT)),
                    row.getString("target_kind"), row.getUuid("target_id"), row.getString("target_name"), details);
            String value = ChainValue.of(previous, scope, position, row.getUuid("id"), row.getInstant("stored_at"),
                    stored);
            assertThat(row.getString("chain_value")).as("position " + position).isEqualTo(value);
            previous = value;
        }
    }

    private static final String COLUMNS = "position, id, stored_at, request_id, actor_kind, actor_id, actor_name,"
            + " network_address, action, result, target_kind, target_id, target_name, details::text AS details,"
            + " previous_value, chain_value";

    @Test
    void organizationChainHasNoGapAndCanBeComputedAgain() {
        OrganizationId organization = newOrganization();
        List<StoredAuditRecord> stored = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            int n = i;
            stored.add(storage.inOrganization(organization, Access.READ_WRITE,
                    s -> AUDIT.recordInOrganization(s, record("user.invited", "n" + n))));
        }
        assertThat(stored).extracting(StoredAuditRecord::position).containsExactly(1L, 2L, 3L);
        List<Row> rows = storage.inOrganization(organization, Access.READ_ONLY, s -> s.query(
                "SELECT " + COLUMNS + " FROM audit.organization_record ORDER BY position"));
        assertChainValid(rows, "organization:" + organization.value());
        assertThat(rows.getLast().getString("chain_value")).isEqualTo(stored.getLast().chainValue());
    }

    @Test
    void recordsAreVisibleOnlyInTheirOwnContext() {
        OrganizationId a = newOrganization();
        OrganizationId b = newOrganization();
        storage.inOrganization(a, Access.READ_WRITE, s -> AUDIT.recordInOrganization(s, record("user.invited", "a")));
        assertThat(rowsIn(b, "SELECT id FROM audit.organization_record")).isEmpty();
        assertThat(rowsInPlatform("SELECT id FROM audit.organization_record")).isEmpty();
        assertThat(rowsIn(a, "SELECT id FROM audit.platform_record")).isEmpty();
        assertThat(rowsIn(b, "SELECT organization_id FROM app.organization_chain")).hasSize(1);
    }

    /** FR-AUD-002/1: no role and no interface can change or delete a record. */
    @Test
    void theApplicationCannotChangeOrRemoveRecordsOrForgeTheChain() {
        OrganizationId organization = newOrganization();
        storage.inOrganization(organization, Access.READ_WRITE,
                s -> AUDIT.recordInOrganization(s, record("user.invited", "x")));
        for (String sql : List.of("UPDATE audit.organization_record SET result = 'failed'",
                "DELETE FROM audit.organization_record", "DELETE FROM app.organization_chain",
                "UPDATE audit.platform_record SET result = 'failed'", "DELETE FROM app.platform_chain")) {
            assertThatThrownBy(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> s.update(sql)))
                    .as(sql).isInstanceOf(StorageException.NotPermitted.class);
        }
        assertThatThrownBy(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> s.update(
                "INSERT INTO app.organization_chain (organization_id, last_position, last_value) VALUES (?, 0, ?)",
                new OrganizationId(UUID.randomUUID()), ChainValue.GENESIS)))
                .as("a chain of another organization").isInstanceOf(StorageException.NotPermitted.class);
    }

    @Test
    void bothChainsInOneTransactionOrNeither() {
        OrganizationId organization = newOrganization();
        long platformBefore = platformPosition();
        storage.inOrganization(organization, Access.READ_WRITE, s -> {
            AUDIT.recordInOrganization(s, record("organization.created", "o"));
            s.changeToPlatform();
            assertThat(s.organization()).isEmpty();
            return AUDIT.recordInPlatform(s, record("organization.created", "p"));
        });
        assertThat(platformPosition()).isEqualTo(platformBefore + 1);

        assertThatThrownBy(() -> storage.inOrganization(organization, Access.READ_WRITE, s -> {
            AUDIT.recordInOrganization(s, record("organization.created", "o2"));
            s.changeToPlatform();
            AUDIT.recordInPlatform(s, record("organization.created", "p2"));
            throw new IllegalStateException("failure after both records");
        })).hasMessage("failure after both records");
        assertThat(platformPosition()).isEqualTo(platformBefore + 1);
        assertThat(rowsIn(organization, "SELECT id FROM audit.organization_record")).hasSize(1);
        List<Row> platform = storage.inPlatform(Access.READ_ONLY,
                s -> s.query("SELECT " + COLUMNS + " FROM audit.platform_record ORDER BY position"));
        assertChainValid(platform, "platform");
    }

    @Test
    void wrongContextsAreProgrammingErrors() {
        OrganizationId organization = new OrganizationId(UUID.randomUUID());
        assertThatThrownBy(() -> storage.inOrganization(organization, Access.READ_WRITE,
                s -> AUDIT.recordInOrganization(s, record("user.invited", "x"))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("not started");
        assertThatThrownBy(() -> storage.inOrganization(organization, Access.READ_WRITE,
                s -> AUDIT.recordInPlatform(s, record("user.invited", "x"))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("platform context");
        assertThatThrownBy(() -> storage.inPlatform(Access.READ_WRITE,
                s -> AUDIT.recordInOrganization(s, record("user.invited", "x"))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("no organization context");
        assertThatThrownBy(() -> storage.inPlatform(Access.READ_WRITE, s -> {
            s.changeToPlatform();
            return null;
        })).isInstanceOf(IllegalStateException.class);
        OrganizationId started = newOrganization();
        assertThatThrownBy(() -> storage.inOrganization(started, Access.READ_WRITE, s -> {
            AUDIT.startOrganizationChain(s);
            return null;
        })).isInstanceOf(IllegalStateException.class).hasMessageContaining("exists already");
    }

    /** The lock on the chain state keeps positions unique with parallel writers. */
    @Test
    void parallelWritersGetConsecutivePositions() throws Exception {
        OrganizationId organization = newOrganization();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<StoredAuditRecord>> results = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                int n = i;
                results.add(pool.submit(() -> storage.inOrganization(organization, Access.READ_WRITE,
                        s -> AUDIT.recordInOrganization(s, record("user.changed", "p" + n)))));
            }
            for (Future<StoredAuditRecord> result : results) {
                result.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        List<Row> rows = storage.inOrganization(organization, Access.READ_ONLY, s -> s.query(
                "SELECT " + COLUMNS + " FROM audit.organization_record ORDER BY position"));
        assertThat(rows).hasSize(20);
        assertChainValid(rows, "organization:" + organization.value());
    }

    /** No default part (§5.1): a record whose month has no part is refused and nothing is stored. */
    @Test
    void aRecordOutsideEveryPartIsRefused() {
        OrganizationId organization = newOrganization();
        JdbcAuditLog future = new JdbcAuditLog(Clock.fixed(Instant.parse("2099-01-01T00:00:00Z"), ZoneOffset.UTC));
        assertThatThrownBy(() -> storage.inOrganization(organization, Access.READ_WRITE,
                s -> future.recordInOrganization(s, record("user.invited", "late"))))
                .isInstanceOf(StorageException.class);
        assertThat(storage.inOrganization(organization, Access.READ_ONLY, s -> s.queryOne(
                "SELECT last_position FROM app.organization_chain")).orElseThrow().getLong("last_position"))
                .isZero();
    }

    private static List<Row> rowsIn(OrganizationId organization, String sql) {
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query(sql));
    }

    private static List<Row> rowsInPlatform(String sql) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query(sql));
    }

    private static long platformPosition() {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT last_position FROM app.platform_chain")
                .orElseThrow().getLong("last_position"));
    }
}
