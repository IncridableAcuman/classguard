package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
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
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Site categories against PostgreSQL as the application account (map 8.6, D-263): the Platform Operator's upload in
 * parts, the list built from it, rule set categories in the signed rules with the list's SHA-256, the agent's download
 * and the removal of a list.
 */
class SiteCategoriesDatabaseTest {

    private static final Set<String> ADMIN = Set.of("policy.read", "policy.manage");
    private static final SiteCategories.Operator OPERATOR = new SiteCategories.Operator(UUID.randomUUID(), "Operator", "192.0.2.9", "r-1");
    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static SiteRules rules;
    private static SiteCategories categories;
    private static EffectiveRules effective;
    private static WebBlocksDatabaseTest.ClaimedIdentity identity;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        rules = new SiteRules(storage, audit, () -> false, new DeviceRoomReach(), Clock.systemUTC());
        identity = new WebBlocksDatabaseTest.ClaimedIdentity();
        categories = new SiteCategories(storage, audit, () -> false, identity, Clock.systemUTC());
        effective = new EffectiveRules(storage, new DeviceRoomReach(), new DeviceGroupReach(),
                new uz.classguard.device.internal.DeviceAgentIdentity(storage), new EffectiveRulesDatabaseTest.TestKey(),
                Clock.systemUTC(), categories::cached);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization() {
        String name = "sc-" + UUID.randomUUID().toString().substring(0, 8);
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal admin(OrganizationId org) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Admin", UUID.randomUUID(), ADMIN,
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID deviceInRoom(OrganizationId org) {
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        sql("INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value() + "', '"
                + branch + "', 'B " + branch + "', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + room + "', '" + branch + "', 'R " + room + "', now(), 1);"
                + " INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at) VALUES ('" + org.value() + "', '" + device + "', 'PC-" + device
                + "', 'windows', 'active', 'corporate', now(), false, 1, now());"
                + " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) VALUES ('" + org.value()
                + "', '" + device + "', '" + room + "', now());");
        return device;
    }

    /** Uploads the file in parts of the server's size and completes it. */
    private static SiteCategories.Change upload(String category, byte[] file) {
        SiteCategories.Upload u = ((SiteCategories.Change.Started) categories.start(category, (long) file.length,
                OPERATOR)).upload();
        for (int part = 0, at = 0; at < file.length; part++, at += SiteCategories.PART_SIZE) {
            byte[] chunk = java.util.Arrays.copyOfRange(file, at, Math.min(file.length, at + SiteCategories.PART_SIZE));
            assertThat(categories.storePart(u.id(), part, Base64.getEncoder().encodeToString(chunk)))
                    .isInstanceOf(SiteCategories.Change.Stored.class);
        }
        return categories.complete(u.id(), OPERATOR);
    }

    @Test
    void anUploadedFileBecomesAListThatAgentsDownloadAndCheck() throws Exception {
        // More than one part: about 1.3 MB of domains.
        StringBuilder file = new StringBuilder("games.example\n192.0.2.1\n");
        for (int i = 0; i < 60_000; i++) {
            file.append("site-").append(i).append(".games.example\n");
        }
        byte[] gz = SiteCategoriesTest.gzip(file.toString().getBytes(StandardCharsets.US_ASCII));
        byte[] big = file.toString().getBytes(StandardCharsets.US_ASCII);
        assertThat(big.length).isGreaterThan(SiteCategories.PART_SIZE);

        SiteCategories.Ready list = ((SiteCategories.Change.Imported) upload("games", big)).list();
        assertThat(list.domains()).isEqualTo(60_001);
        assertThat(categories.ready()).containsKey("games");
        assertThat(categories.cached().get("games")).isEqualTo(list);
        assertThat(categories.uploads()).noneMatch(u -> u.category().equals("games"));
        assertThat(((SiteCategories.Change.Imported) upload("games", gz)).list().sha256()).isEqualTo(list.sha256());

        OrganizationId org = organization();
        UUID device = deviceInRoom(org);
        identity.claim = new AgentIdentity.Claim(org, device, "f");
        SiteCategories.Download d = categories.mayDownload("games", null);
        assertThat(d).isInstanceOf(SiteCategories.Download.Allowed.class);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        categories.write(((SiteCategories.Download.Allowed) d).list(), out);
        byte[] got = out.toByteArray();
        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(got))).isEqualTo(list.sha256());
        assertThat(ByteBuffer.wrap(got, 8, 4).getInt()).isEqualTo(60_001);
        assertThat(categories.mayDownload("adult", null)).isInstanceOf(SiteCategories.Download.NotFound.class);

        assertThat(categories.start("news", 10L, OPERATOR)).isEqualTo(new SiteCategories.Change.Invalid("category"));
        assertThat(upload("adult", "no domains here\n192.0.2.1\n".getBytes(StandardCharsets.US_ASCII)))
                .isEqualTo(new SiteCategories.Change.Invalid("file"));
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE action = 'sitecategory.imported';").strip())
                .isEqualTo("2");
    }

    @Test
    void aRuleSetsCategoriesTravelInTheSignedRulesWithTheirListsSha256() {
        SiteCategories.Ready social = ((SiteCategories.Change.Imported) upload("social_networks",
                "social.example\n".getBytes(StandardCharsets.US_ASCII))).list();
        OrganizationId org = organization();
        UUID device = deviceInRoom(org);
        UUID room = UUID.fromString(sql("SELECT room_id FROM app.room_device WHERE device_id = '" + device + "';")
                .strip());
        SiteRules.Details d = ((SiteRules.Result.Done) rules.create(admin(org), "Breaks", "block", "r", "192.0.2.1"))
                .rules();
        String before = effective.preview(admin(org), device).orElseThrow().checksum();
        d = ((SiteRules.Result.Done) rules.change(admin(org), d.id(), null, null, null, null, null, null,
                List.of("social_networks", "dating"), d.revision(), "r", "192.0.2.1")).rules();
        assertThat(d.draft().categories()).containsExactly("social_networks", "dating");
        rules.publish(admin(org), d.id(), d.revision(), "r", "192.0.2.1");
        rules.assign(admin(org), d.id(), List.of(room), "r", "192.0.2.1");

        Map<String, Object> content = effective.preview(admin(org), device).orElseThrow().content();
        @SuppressWarnings("unchecked")
        Map<String, Map<String, Object>> sets = (Map<String, Map<String, Object>>) content.get("ruleSets");
        assertThat(sets.values()).anySatisfy(s -> assertThat(s.get("categories"))
                .isEqualTo(List.of("social_networks", "dating")));
        // Only categories that have a list are named with their SHA-256.
        assertThat(content.get("categoryLists")).isEqualTo(Map.of("social_networks",
                Map.of("sha256", social.sha256(), "count", 1)));
        assertThat(effective.preview(admin(org), device).orElseThrow().checksum()).isNotEqualTo(before);

        // "Allow only" with categories cannot be published.
        SiteRules.Details allow = ((SiteRules.Result.Done) rules.create(admin(org), "Lesson", "allow_only", "r",
                "192.0.2.1")).rules();
        allow = ((SiteRules.Result.Done) rules.change(admin(org), allow.id(), null, null, List.of("kundalik.com"),
                null, null, null, List.of("games"), allow.revision(), "r", "192.0.2.1")).rules();
        assertThat(rules.publish(admin(org), allow.id(), allow.revision(), "r", "192.0.2.1"))
                .isEqualTo(new SiteRules.Result.Invalid("categories"));

        assertThat(categories.delete("social_networks", OPERATOR)).isInstanceOf(SiteCategories.Change.Stored.class);
        assertThat(effective.preview(admin(org), device).orElseThrow().content()).doesNotContainKey("categoryLists");
        assertThat(categories.delete("social_networks", OPERATOR)).isInstanceOf(SiteCategories.Change.NotFound.class);
    }
}
