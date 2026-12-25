package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * AT-019 (FR-ORG-004/1): each type of customer record cannot be stored without an organization, with the real
 * application account. Also: every table of the schemas has forced row rules (DATABASE_ARCHITECTURE §3.4), and a
 * record of a foreign organization cannot be stored. The list grows with every customer table.
 */
class At019CustomerRecordsTest {

    private static final UUID ORG = UUID.fromString("0a0a0a0a-0000-4000-8000-00000000000a");
    private static final String HASH = "a".repeat(64);
    private static final String NOW = "now()";

    /** One valid insert per customer table, with the organization as the first parameter. */
    private static final List<String> CUSTOMER_INSERTS = List.of(
            "INSERT INTO app.organization (id, sign_in_name, display_name, state, created_at, revision)"
                    + " VALUES (?, 'at-019', 'AT-019', 'active', " + NOW + ", 1)",
            "INSERT INTO app.invitation (organization_id, id, email, role, first_owner, token_hash, created_at,"
                    + " expires_at, state, revision) VALUES (?, gen_random_uuid(), 'a@example.org', 'owner', true, '"
                    + HASH + "', " + NOW + ", " + NOW + " + interval '1 hour', 'open', 1)",
            "INSERT INTO app.organization_chain (organization_id, last_position, last_value) VALUES (?, 0, '" + HASH
                    + "')",
            "INSERT INTO audit.organization_record (organization_id, position, id, stored_at, actor_kind, action,"
                    + " result, details, previous_value, chain_value) VALUES (?, 1, gen_random_uuid(), " + NOW
                    + ", 'system', 'a.b', 'success', '{}', '" + HASH + "', '" + HASH + "')");

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;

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

    @Test
    void noCustomerRecordWithoutItsOrganizationContext() {
        for (String insert : CUSTOMER_INSERTS) {
            assertThatThrownBy(() -> storage.inPlatform(Access.READ_WRITE,
                    s -> s.update(insert, new OrganizationId(ORG)))).as("platform: " + insert)
                    .isInstanceOf(StorageException.NotPermitted.class);
            OrganizationId other = new OrganizationId(UUID.randomUUID());
            assertThatThrownBy(() -> storage.inOrganization(other, Access.READ_WRITE,
                    s -> s.update(insert, new OrganizationId(ORG)))).as("foreign: " + insert)
                    .isInstanceOf(StorageException.class);
        }
        assertThat(database.admin("classguard", "SELECT (SELECT count(*) FROM app.organization)"
                + " + (SELECT count(*) FROM app.invitation) + (SELECT count(*) FROM app.organization_chain)"
                + " + (SELECT count(*) FROM audit.organization_record);")).isEqualTo("0");
    }

    @Test
    void noCustomerRecordWithoutAnOrganizationValue() {
        assertThatThrownBy(() -> storage.inOrganization(new OrganizationId(ORG), Access.READ_WRITE,
                s -> s.update(CUSTOMER_INSERTS.get(2).replace("VALUES (?", "VALUES (CAST(? AS uuid)"),
                        (Object) null))).isInstanceOf(StorageException.class);
    }

    /** §3.4: every table has forced row rules or a written exception; there is no exception yet. */
    @Test
    void everyTableHasForcedRowRules() {
        assertThat(database.admin("classguard", """
                SELECT coalesce(string_agg(n.nspname || '.' || c.relname, ',' ORDER BY c.relname), 'none')
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p')
                   AND NOT (c.relrowsecurity AND c.relforcerowsecurity)
                   AND c.relname NOT IN ('databasechangelog', 'databasechangeloglock', 'structure_version');"""))
                .isEqualTo("none");
    }
}
