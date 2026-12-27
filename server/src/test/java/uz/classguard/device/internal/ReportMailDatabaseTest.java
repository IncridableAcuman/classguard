package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.Reports;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Map 15.8 (D-237, change file 0053): scheduled reports e-mailed with their CSV through the organization's e-mail. */
class ReportMailDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static FakeSmtpServer smtp;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        smtp = new FakeSmtpServer(material, false);
    }

    @AfterAll
    static void stop() {
        smtp.close();
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static UUID account(OrganizationId org, String name, String role, UUID customRole, String state) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, custom_role_id, state, disabled_at,"
                + " password_hash, created_at, revision) VALUES ('" + org.value() + "', '" + id + "', 'u-" + id + "@example.org', '"
                + name + "', '" + role + "', " + (customRole == null ? "NULL" : "'" + customRole + "'") + ", '" + state
                + "', " + ("disabled".equals(state) ? "now()" : "NULL") + ", chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return id;
    }

    private static UUID role(OrganizationId org, String name, String permissions) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.custom_role (organization_id, id, name, permissions, created_at, revision) VALUES ('"
                + org.value() + "', '" + id + "', '" + name + "', '" + permissions + "', now(), 1);");
        return id;
    }

    private static ConsolePrincipal user(OrganizationId org, UUID actor, String... permissions) {
        return new ConsolePrincipal(org, actor, "Aziza Admin", UUID.randomUUID(), Set.of(permissions),
                Instant.now().plusSeconds(600), Instant.now(), AccessScope.ORGANIZATION);
    }

    private static String count(OrganizationId org, String table, String where) {
        return sql("SELECT count(*) FROM " + table + " WHERE organization_id = '" + org.value() + "' AND " + where
                + ";");
    }

    @Test
    void chosenUsersGetEachRunAsACsvAttachment() {
        OrganizationId m = organization("report-mail");
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at, last_seen_at) VALUES ('" + m.value() + "', gen_random_uuid(), 'Lab-PC-07',"
                + " 'windows', 'active', 'corporate', now(), false, 1, now(), now());");
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        AlertMail mail = new AlertMail(storage, audit, () -> false, MailPasswordCipher.derivedFrom(key),
                smtp.client(material), Clock.systemUTC());
        List<ReportSource> sources = new ArrayList<>(DeviceReports.all(storage));
        Reports reports = new Reports(storage, audit, () -> false, sources, mail, ServiceState.NONE,
                Clock.systemUTC());

        UUID boss = account(m, "Bobur Owner", "owner", null, "active");
        UUID exporter = account(m, "Dilnoza Export", "custom", role(m, "Exporters", "{device.manage,data.export}"),
                "active");
        UUID viewer = account(m, "Ali Viewer", "custom", role(m, "Viewers", "{device.read}"), "active");
        UUID admin = account(m, "Ilhom Admin", "it_administrator", null, "active");
        UUID gone = account(m, "Gone Owner", "owner", null, "disabled");
        ConsolePrincipal owner = user(m, boss, "device.read", "data.export");
        ConsolePrincipal noExport = user(m, boss, "device.read");

        // Before the e-mail is set up: no one can be chosen.
        assertThat(reports.recipientChoice(owner, "devices").emailAvailable()).isFalse();
        assertThat(reports.createSchedule(owner, "devices", "daily", null, List.of(boss), "r", "192.0.2.1"))
                .isInstanceOf(Reports.Result.MailOff.class);
        assertThat(mail.change(user(m, boss, "device.read", "policy.manage"), new AlertMail.Change(true, "localhost",
                587, "starttls", "mailer", "Pa55-word", "reports@school.example", 0L), "r", "192.0.2.1"))
                .isInstanceOf(AlertMail.Result.Saved.class);

        // Only active users of the whole organization with the report's permission and data.export.
        Reports.RecipientChoice choice = reports.recipientChoice(owner, "devices");
        assertThat(choice.emailAvailable()).isTrue();
        assertThat(choice.users()).extracting(Reports.Recipient::id).containsExactly(boss, exporter);
        assertThat(reports.recipientChoice(noExport, "devices").users()).isEmpty();
        for (UUID refused : List.of(viewer, admin, gone, UUID.randomUUID())) {
            assertThat(reports.createSchedule(owner, "devices", "daily", null, List.of(boss, refused), "r",
                    "192.0.2.1")).isEqualTo(new Reports.Result.Invalid("recipients"));
        }
        assertThat(reports.createSchedule(noExport, "devices", "daily", null, List.of(boss), "r", "192.0.2.1"))
                .isInstanceOf(Reports.Result.Forbidden.class);

        Reports.Schedule s = ((Reports.Result.Created) reports.createSchedule(owner, "devices", "daily", null,
                List.of(boss, exporter), "r", "192.0.2.1")).schedule();
        assertThat(s.recipients()).extracting(Reports.Recipient::name).containsExactly("Bobur Owner",
                "Dilnoza Export");

        // The run is stored and one e-mail per recipient is queued; the CSV is attached when it is sent.
        assertThat(reports.runDue(m)).isEqualTo(1);
        assertThat(count(m, "app.email_message", "reason = 'report' AND report_run_id IS NOT NULL")).isEqualTo("2");
        assertThat(count(m, "audit.organization_record", "action = 'report.emailed'")).isEqualTo("1");
        int before = smtp.received().size();
        assertThat(mail.deliver(m)).isEqualTo(2);
        List<FakeSmtpServer.Received> sent = smtp.received().subList(before, smtp.received().size());
        assertThat(sent).extracting(FakeSmtpServer.Received::to).containsExactlyInAnyOrder(
                "<u-" + boss + "@example.org>", "<u-" + exporter + "@example.org>");
        String data = sent.get(0).data();
        assertThat(data).contains("multipart/mixed", "filename=\"classguard-devices-");
        java.util.regex.Matcher part = java.util.regex.Pattern.compile("filename=[^\\n]*\\r?\\n(?:[^\\n]+\\r?\\n)*\\r?\\n"
                + "([A-Za-z0-9+/=\\r\\n]+?)\\r?\\n--").matcher(data);
        assertThat(part.find()).isTrue();
        String encoded = part.group(1);
        assertThat(new String(Base64.getMimeDecoder().decode(encoded), StandardCharsets.UTF_8)).contains("Lab-PC-07");

        // A user who loses the permission is skipped at the next run and shown as not receiving.
        sql("UPDATE app.custom_role SET permissions = '{device.manage}' WHERE organization_id = '" + m.value()
                + "' AND name = 'Exporters';");
        assertThat(reports.schedules(owner).get(0).recipients()).extracting(Reports.Recipient::receives)
                .containsExactly(true, false);
        sql("UPDATE app.report_schedule SET next_run_at = now() - interval '1 minute' WHERE organization_id = '"
                + m.value() + "';");
        assertThat(reports.runDue(m)).isEqualTo(1);
        assertThat(count(m, "app.email_message", "reason = 'report' AND state = 'queued'")).isEqualTo("1");

        // Changing the recipients is audited; an empty list stops the e-mail.
        assertThat(reports.changeRecipients(noExport, s.id(), List.of(), "r", "192.0.2.1"))
                .isInstanceOf(Reports.Result.Forbidden.class);
        Reports.Result changed = reports.changeRecipients(owner, s.id(), List.of(), "r", "192.0.2.1");
        assertThat(((Reports.Result.Changed) changed).schedule().recipients()).isEmpty();
        assertThat(count(m, "audit.organization_record", "action = 'report.schedule_changed'")).isEqualTo("1");

        // A message whose run is gone is removed with it.
        sql("DELETE FROM app.report_run WHERE organization_id = '" + m.value() + "';");
        assertThat(count(m, "app.email_message", "reason = 'report'")).isEqualTo("0");
    }
}
