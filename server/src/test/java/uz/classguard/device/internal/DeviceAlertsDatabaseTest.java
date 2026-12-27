package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** Alerts (map section 12, change file 0040) against PostgreSQL as the application account. */
class DeviceAlertsDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceAlerts alerts;
    private static OrganizationId a;
    private static OrganizationId b;
    private static FakeSmtpServer smtp;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        // Started an hour ago: the time after a start without offline alerts is over.
        alerts = new DeviceAlerts(storage, audit, () -> false,
                Clock.fixed(Instant.now().minusSeconds(3600), ZoneOffset.UTC));
        a = organization("alert-a");
        b = organization("alert-b");
    }

    @AfterAll
    static void stop() {
        if (smtp != null) {
            smtp.close();
        }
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

    private static UUID device(OrganizationId org, String name, String lastSeen, boolean copy) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision, activated_at, last_seen_at) VALUES ('" + org.value() + "', '" + id + "', '" + name
                + "', 'windows', 'active', 'corporate', now() - interval '3 days', " + copy + ", 1,"
                + " now() - interval '3 days', " + lastSeen + ");");
        return id;
    }

    private static void sample(UUID device, OrganizationId org, long diskUsed) {
        sql("INSERT INTO app.device_metric (organization_id, device_id, received_at, period_seconds, disk_used_bytes,"
                + " disk_total_bytes) VALUES ('" + org.value() + "', '" + device + "', clock_timestamp(), 300, "
                + diskUsed + ", 100);");
    }

    private static ConsolePrincipal user(OrganizationId org, UUID actor, String... permissions) {
        return new ConsolePrincipal(org, actor, "Aziza Admin", UUID.randomUUID(), Set.of(permissions),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String owner(OrganizationId org) {
        return account(org, "owner");
    }

    private static String account(OrganizationId org, String role) {
        UUID id = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                + " revision) VALUES ('" + org.value() + "', '" + id + "', 'u-" + id + "@example.org', 'U', '" + role
                + "', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        return id.toString();
    }

    /** A query of the organization's rows (the administrator account is not bound by row rules). */
    private static String org(OrganizationId org, String query) {
        return sql(query.replace("FROM app.email_message", "FROM app.email_message WHERE organization_id = '"
                + org.value() + "' AND TRUE").replace("AND TRUE WHERE", "AND"));
    }

    @Test
    void openedAlertsAreEmailedAndUnhandledOnesEscalateToTheOwners() {
        OrganizationId m = organization("alert-mail");
        smtp = new FakeSmtpServer(material, false);
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        AlertMail mail = new AlertMail(storage, audit, () -> false, MailPasswordCipher.derivedFrom(key),
                smtp.client(material), Clock.systemUTC());
        DeviceAlerts mailing = new DeviceAlerts(storage, audit, () -> false,
                uz.classguard.identity.internal.notice.SecurityNotices::add, mail,
                uz.classguard.platform.api.ServiceState.NONE, Clock.fixed(Instant.now().minusSeconds(3600), ZoneOffset.UTC));
        UUID boss = UUID.fromString(owner(m));
        UUID viewer = UUID.fromString(account(m, "read_only"));
        UUID quiet = UUID.fromString(account(m, "read_only"));
        ConsolePrincipal admin = user(m, boss, "device.read", "device.manage", "policy.manage");

        // Settings: refused values, then a server; the password is never answered and stored encrypted.
        assertThat(mail.change(admin, new AlertMail.Change(true, "localhost", 22, "starttls", null, null,
                "alerts@school.example", 0L), "r", "192.0.2.1")).isEqualTo(new AlertMail.Result.Invalid("port"));
        assertThat(mail.change(admin, new AlertMail.Change(true, "bad host", 587, "starttls", null, null,
                "alerts@school.example", 0L), "r", "192.0.2.1")).isEqualTo(new AlertMail.Result.Invalid("host"));
        assertThat(mail.change(admin, new AlertMail.Change(true, "localhost", 587, "none", null, null,
                "alerts@school.example", 0L), "r", "192.0.2.1")).isEqualTo(new AlertMail.Result.Invalid("security"));
        assertThat(mail.test(admin, "r", "192.0.2.1")).isInstanceOf(AlertMail.Result.NotConfigured.class);
        AlertMail.Result saved = mail.change(admin, new AlertMail.Change(true, "localhost", 587, "starttls",
                "mailer", "Pa55-word", "alerts@school.example", 0L), "r", "192.0.2.1");
        assertThat(saved).isEqualTo(new AlertMail.Result.Saved(new AlertMail.Settings(true, true, "localhost", 587,
                "starttls", "mailer", true, "alerts@school.example", 1)));
        assertThat(org(m, "SELECT password_sealed FROM app.email_setting;")).doesNotContain("Pa55-word").isNotBlank();
        assertThat(sql("SELECT string_agg(details::text, '') FROM audit.organization_record WHERE organization_id = '"
                + m.value() + "' AND action = 'email.settings_changed';")).contains("changed")
                .doesNotContain("Pa55-word");

        // The owner and one viewer want e-mail; the viewer mutes full disks; the third user wants none.
        alerts.changePreferences(admin, List.of(), true);
        alerts.changePreferences(user(m, viewer, "device.read"), List.of("disk_low"), true);
        assertThat(alerts.preferences(user(m, quiet, "device.read")))
                .isEqualTo(new DeviceAlerts.Preferences(List.of(), false, true));

        UUID full = device(m, "Mail-PC-01", "now()", false);
        sample(full, m, 97);
        assertThat(mailing.check(m)).isEqualTo(new DeviceAlerts.Checked(1, 0, 0));
        assertThat(org(m, "SELECT string_agg(recipient || ' ' || reason || ' ' || state, ',') FROM"
                + " app.email_message;")).isEqualTo("u-" + boss + "@example.org alert_opened queued");
        assertThat(mail.deliver(m)).isEqualTo(1);
        assertThat(smtp.received()).singleElement().satisfies(r -> {
            assertThat(r.auth()).isEqualTo("\0mailer\0Pa55-word");
            assertThat(r.to()).isEqualTo("<u-" + boss + "@example.org>");
            // D-236: a new organization writes in Uzbek.
            assertThat(r.data()).contains("Subject: ClassGuard ogohlantirishi: Mail-PC-01: tizim diski deyarli"
                    + " to'lgan (jiddiy)");
        });
        assertThat(org(m, "SELECT state || attempts FROM app.email_message;")).isEqualTo("sent1");

        // Nobody acknowledges for more than 30 minutes: escalated once, a notice and an e-mail for the owner, written
        // in the language the organization chose (D-236).
        sql("UPDATE app.organization SET language = 'ru' WHERE id = '" + m.value() + "';");
        sql("UPDATE app.device_alert SET opened_at = now() - interval '31 minutes' WHERE device_id = '" + full + "';");
        assertThat(mailing.check(m)).isEqualTo(new DeviceAlerts.Checked(0, 0, 1));
        assertThat(mailing.check(m)).isEqualTo(new DeviceAlerts.Checked(0, 0, 0));
        assertThat(org(m, "SELECT string_agg(user_id || ' ' || kind || ' ' || (details ->> 'count'), ',') FROM"
                + " app.user_notice WHERE kind = 'alert_escalated';")).isEqualTo(boss + " alert_escalated 1");
        assertThat(org(m, "SELECT count(*) FROM app.email_message WHERE reason = 'alert_escalated' AND recipient = 'u-"
                + boss + "@example.org';")).isEqualTo("1");
        assertThat(org(m, "SELECT subject || ' / ' || split_part(body, E'\\n', 3) FROM app.email_message"
                + " WHERE reason = 'alert_escalated';")).startsWith("ClassGuard: оповещение не обработано")
                .contains("/ - Mail-PC-01: системный диск почти заполнен (критично)");
        assertThat(mailing.list(admin, "open").items()).singleElement()
                .satisfies(x -> assertThat(x.escalatedAt()).isNotNull());
        assertThat(mail.deliver(m)).isEqualTo(1);

        // A refused login is tried again later; turned-off e-mail fails at once.
        assertThat(mail.test(admin, "r", "192.0.2.1")).isEqualTo(new AlertMail.Result.Sent("u-" + boss
                + "@example.org"));
        smtp.refuseAuth(true);
        org(m, "INSERT INTO app.email_message (organization_id, id, reason, recipient, subject, body, created_at,"
                + " state, next_attempt_at) VALUES ('" + m.value() + "', gen_random_uuid(), 'alert_opened',"
                + " 'x@example.org', 'S', 'B', now(), 'queued', now() - interval '1 second');");
        assertThat(mail.deliver(m)).isZero();
        assertThat(org(m, "SELECT state || ' ' || attempts || ' ' || failure || ' ' || (next_attempt_at > now()) FROM"
                + " app.email_message WHERE recipient = 'x@example.org';"))
                .isEqualTo("queued 1 authentication_refused true");
        assertThat(mail.test(admin, "r", "192.0.2.1")).isEqualTo(new AlertMail.Result.Failed("authentication_refused"));
        assertThat(mail.change(admin, new AlertMail.Change(false, "localhost", 587, "starttls", "mailer", null,
                "alerts@school.example", 1L), "r", "192.0.2.1")).isInstanceOf(AlertMail.Result.Saved.class);
        org(m, "UPDATE app.email_message SET next_attempt_at = now() - interval '1 second' WHERE state = 'queued';");
        mail.deliver(m);
        assertThat(org(m, "SELECT state || ' ' || failure FROM app.email_message WHERE recipient = 'x@example.org';"))
                .isEqualTo("failed email_off");
        assertThat(mail.messages(admin)).extracting(AlertMail.Message::reason)
                .contains("alert_opened", "alert_escalated", "test");
        assertThat(mail.settings(admin).passwordSet()).isTrue();
        // The operator turns alert e-mail off for the organization (map 18.11): nothing more is queued.
        mail.change(admin, new AlertMail.Change(true, "localhost", 587, "starttls", "mailer", null,
                "alerts@school.example", 2L), "r", "192.0.2.1");
        DeviceAlerts barred = new DeviceAlerts(storage, audit, () -> false, (s, o, u, k, d, n) -> { }, mail,
                new uz.classguard.platform.api.ServiceState() {
                    @Override
                    public java.util.Optional<Maintenance> maintenance() {
                        return java.util.Optional.empty();
                    }

                    @Override
                    public Set<String> disabledFeatures(OrganizationId organization) {
                        return Set.of("email_alerts");
                    }

                    @Override
                    public void refresh() {
                    }
                }, Clock.fixed(Instant.now().minusSeconds(3600), ZoneOffset.UTC));
        sample(device(m, "Mail-PC-02", "now()", false), m, 98);
        String before = org(m, "SELECT count(*) FROM app.email_message;");
        assertThat(barred.check(m).opened()).isEqualTo(1);
        assertThat(org(m, "SELECT count(*) FROM app.email_message;")).isEqualTo(before);
        // Another organization sees neither the server nor the e-mails.
        ConsolePrincipal other = user(b, UUID.fromString(owner(b)), "device.read", "policy.manage");
        assertThat(mail.settings(other).configured()).isFalse();
        assertThat(mail.messages(other)).isEmpty();
    }

    @Test
    void alertsOpenWhileARuleHoldsAndCloseAfterwardsWithAHistory() {
        UUID full = device(a, "Lab-PC-01", "now()", false);
        sample(full, a, 97);
        UUID gone = device(a, "Lab-PC-02", "now() - interval '2 days'", false);
        UUID copy = device(a, "Lab-PC-03", "now() - interval '2 days'", true);
        device(a, "Lab-PC-04", "now()", false);
        sample(UUID.fromString(sql("SELECT id FROM app.device WHERE name = 'Lab-PC-04';")), a, 10);

        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(4, 0, 0));
        UUID me = UUID.fromString(owner(a));
        ConsolePrincipal admin = user(a, me, "device.read", "device.manage", "policy.manage");
        DeviceAlerts.Listing open = alerts.list(admin, "open");
        assertThat(open.items()).extracting(x -> x.deviceName() + ":" + x.kind() + ":" + x.level())
                .containsExactlyInAnyOrder("Lab-PC-01:disk_low:critical", "Lab-PC-02:offline_long:warning",
                        "Lab-PC-03:offline_long:warning", "Lab-PC-03:suspected_copy:critical");
        assertThat(open.fresh()).isEqualTo(4);
        assertThat(sql("SELECT summary FROM app.device_event WHERE device_id = '" + full
                + "' AND type = 'alert_opened';")).isEqualTo("Alert: the system disk is almost full.");
        // A second check changes nothing.
        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(0, 0, 0));

        // Muted kinds leave the count; acknowledged alerts too.
        assertThat(alerts.changePreferences(admin, List.of("offline_long"), null)).isInstanceOf(DeviceAlerts.Result.Done.class);
        assertThat(alerts.list(admin, "open").fresh()).isEqualTo(2);
        UUID disk = open.items().stream().filter(x -> x.kind().equals("disk_low")).findFirst().orElseThrow().id();
        assertThat(alerts.acknowledge(admin, disk, "r", "192.0.2.1")).isInstanceOf(DeviceAlerts.Result.Done.class);
        assertThat(alerts.list(admin, "open").fresh()).isEqualTo(1);
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + a.value()
                + "' AND action = 'alert.acknowledged' AND target_id = '" + disk + "';")).isEqualTo("1");

        // The organization turns off copies: that alert closes. The disk gets space: closed too.
        assertThat(alerts.changeSettings(admin, List.of("suspected_copy"), null, 0L, "r", "192.0.2.1"))
                .isEqualTo(new DeviceAlerts.Result.SettingsDone(new DeviceAlerts.Settings(List.of("suspected_copy"),
                        30, 1)));
        assertThat(alerts.changeSettings(admin, List.of(), null, 0L, "r", "192.0.2.1"))
                .isInstanceOf(DeviceAlerts.Result.OldRevision.class);
        sample(full, a, 50);
        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(0, 2, 0));
        assertThat(alerts.list(admin, "closed").items()).extracting(DeviceAlerts.Alert::kind)
                .containsExactlyInAnyOrder("disk_low", "suspected_copy");
        assertThat(alerts.acknowledge(admin, disk, "r", "192.0.2.1"))
                .isInstanceOf(DeviceAlerts.Result.AlreadyClosed.class);
        // A device that is retired loses its alerts.
        sql("UPDATE app.device SET state = 'retired', retired_at = now(), removal_confirmed = false WHERE id = '"
                + gone + "';");
        assertThat(alerts.check(a)).isEqualTo(new DeviceAlerts.Checked(0, 1, 0));
        assertThat(alerts.list(admin, "open").items()).extracting(DeviceAlerts.Alert::deviceId)
                .containsExactly(copy);

        // Another organization sees none of them.
        ConsolePrincipal other = user(b, UUID.fromString(owner(b)), "device.read", "device.manage");
        assertThat(alerts.list(other, "open").items()).isEmpty();
        assertThat(alerts.acknowledge(other, disk, "r", "192.0.2.1")).isInstanceOf(DeviceAlerts.Result.NotFound.class);
    }

    @Test
    void theJobRunsOnceWhenDueAndChecksEveryOrganization() {
        UUID offline = device(organization("alert-c"), "Office-PC", "now() - interval '2 days'", false);
        sql("SELECT set_config('classguard.context', 'platform', false);"
                + " UPDATE app.job SET next_start_at = now() - interval '1 minute', locked_until = NULL,"
                + " locked_by = NULL WHERE name = 'alert_check';");
        assertThat(alerts.runJob()).isTrue();
        assertThat(alerts.runJob()).isFalse();
        assertThat(sql("SELECT count(*) FROM app.device_alert WHERE device_id = '" + offline + "' AND closed_at IS"
                + " NULL;")).isEqualTo("1");
        assertThat(sql("SELECT set_config('classguard.context', 'platform', false) || last_result FROM app.job"
                + " WHERE name = 'alert_check';")).isEqualTo("platformsuccess");
    }

    @Test
    void unknownKindsAreRefused() {
        assertThat(DeviceAlerts.kinds(List.of("disk_low", "weather"))).isNull();
        assertThat(DeviceAlerts.kinds(List.of("suspected_copy", "disk_low", "disk_low")))
                .containsExactly("disk_low", "suspected_copy");
    }
}
