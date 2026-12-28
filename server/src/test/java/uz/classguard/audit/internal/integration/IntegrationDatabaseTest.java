package uz.classguard.audit.internal.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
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

/** Webhooks and the SIEM export (map 19.4, 19.7; D-228, D-229; change file 0052) against PostgreSQL. */
class IntegrationDatabaseTest {

    record Sent(URI url, Map<String, String> headers, String body) {
    }

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static final List<Sent> SENT = new CopyOnWriteArrayList<>();
    private static volatile int answer = 200;
    private static Webhooks webhooks;
    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.US_ASCII);

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        webhooks = new Webhooks(storage, audit, () -> false, KEY, (url, headers, body) -> {
            SENT.add(new Sent(url, Map.copyOf(headers), new String(body, StandardCharsets.UTF_8)));
            if (answer < 0) {
                throw new Outbound.Refused("connection_failed");
            }
            return answer;
        }, false, Clock.systemUTC());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static ConsolePrincipal admin(OrganizationId org, String... permissions) {
        return new ConsolePrincipal(org, UUID.randomUUID(), "Aziza Owner", UUID.randomUUID(), Set.of(permissions),
                Instant.now().plusSeconds(600), Instant.now());
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    @Test
    void addressesAreCheckedAndLimited() {
        OrganizationId org = organization("hook-check");
        ConsolePrincipal admin = admin(org, "user.manage", "audit.read");
        ConsolePrincipal noAudit = admin(org, "user.manage");
        Webhooks.Change good = new Webhooks.Change("SIEM bridge", "https://hooks.example.org/classguard",
                List.of("alert.opened"), true, null);
        assertThat(webhooks.create(admin, new Webhooks.Change(" ", good.url(), good.events(), true, null), "r", null))
                .isEqualTo(new Webhooks.Result.Invalid("name"));
        for (String url : List.of("http://hooks.example.org/x", "https://localhost/x", "https://127.0.0.1/x",
                "https://10.0.0.5/x", "https://192.168.1.1/x", "https://[::1]/x", "https://user:pw@example.org/x",
                "https://example.org:22/x", "https://example.org/x#f", "https://169.254.169.254/latest")) {
            assertThat(webhooks.create(admin, new Webhooks.Change("A", url, good.events(), true, null), "r", null))
                    .as(url).isEqualTo(new Webhooks.Result.Invalid("url"));
        }
        assertThat(webhooks.create(admin, new Webhooks.Change("A", good.url(), List.of("device.deleted"), true, null),
                "r", null)).isEqualTo(new Webhooks.Result.Invalid("events"));
        // Audit records go only to a user who may read them.
        assertThat(webhooks.create(noAudit, new Webhooks.Change("A", good.url(), List.of("audit.recorded"), true,
                null), "r", null)).isEqualTo(new Webhooks.Result.Invalid("events"));
        for (int i = 0; i < Webhooks.MAX_ENDPOINTS; i++) {
            assertThat(webhooks.create(admin, good, "r", null)).isInstanceOf(Webhooks.Result.WithSecret.class);
        }
        assertThat(webhooks.create(admin, good, "r", null)).isInstanceOf(Webhooks.Result.TooMany.class);
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'webhook.created';")).isEqualTo(String.valueOf(Webhooks.MAX_ENDPOINTS));
    }

    @Test
    void roomAlertsReachTheAddressesThatAskForThem() {
        OrganizationId org = organization("hook-room");
        ConsolePrincipal admin = admin(org, "user.manage");
        webhooks.create(admin, new Webhooks.Change("Rooms", "https://hooks.example.org/rooms",
                List.of("room_alert.opened", "room_alert.closed"), true, null), "r-1", null);
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        sql("UPDATE app.integration_cursor SET alert_since = now() - interval '1 hour' WHERE organization_id = '"
                + org.value() + "'; INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + branch + "', 'Main', now(), 1); INSERT INTO app.room (organization_id, id,"
                + " branch_id, name, created_at, revision) VALUES ('" + org.value() + "', '" + room + "', '" + branch
                + "', '203', now(), 1); INSERT INTO app.room_alert (organization_id, id, room_id, kind, level,"
                + " opened_at, seen_at, closed_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + room
                + "', 'co2_high', 'critical', now() - interval '10 minutes', now() - interval '5 minutes',"
                + " now() - interval '5 minutes');");
        assertThat(webhooks.queue(org)).isEqualTo(2);
        SENT.clear();
        answer = 200;
        assertThat(webhooks.send(org)).isEqualTo(2);
        assertThat(SENT).extracting(s -> s.headers().get("X-ClassGuard-Event"))
                .containsExactlyInAnyOrder("room_alert.opened", "room_alert.closed");
        assertThat(SENT.getFirst().body()).contains("\"roomName\":\"203\"").contains("\"kind\":\"co2_high\"");
        assertThat(webhooks.create(admin, new Webhooks.Change("Bad", "https://hooks.example.org/x",
                List.of("room_alert.escalated"), true, null), "r-2", null)).isInstanceOf(Webhooks.Result.Invalid.class);
    }

    @Test
    void eventsAreQueuedSignedSentAndRetried() {
        OrganizationId org = organization("hook-send");
        OrganizationId other = organization("hook-other");
        ConsolePrincipal admin = admin(org, "user.manage", "audit.read");
        Webhooks.Result.WithSecret created = (Webhooks.Result.WithSecret) webhooks.create(admin,
                new Webhooks.Change("Bridge", "https://hooks.example.org/in", List.of("audit.recorded",
                        "alert.opened", "alert.closed"), true, null), "r-1", "192.0.2.7");
        String secret = created.secret();
        assertThat(secret).startsWith("whsec_").isEqualTo(webhooks.secret(org, created.endpoint().id(), 1));
        assertThat(sql("SELECT count(*) FROM app.webhook_endpoint WHERE id = '" + created.endpoint().id()
                + "' AND url LIKE 'https://%';")).isEqualTo("1");

        // An alert opened and closed ten and five minutes ago, after the cursor.
        UUID device = UUID.randomUUID();
        sql("UPDATE app.integration_cursor SET alert_since = now() - interval '1 hour' WHERE organization_id = '"
                + org.value() + "'; INSERT INTO app.device (organization_id, id, name, os, state, ownership,"
                + " created_at, suspected_copy, revision, last_seen_at, activated_at) VALUES ('" + org.value() + "', '"
                + device + "', 'PC-101', 'windows', 'active', 'corporate', now(), false, 1, now(), now());"
                + " INSERT INTO app.device_alert (organization_id, id, device_id, kind, level, opened_at, seen_at,"
                + " closed_at) VALUES ('" + org.value() + "', gen_random_uuid(), '" + device + "', 'disk_low',"
                + " 'critical', now() - interval '10 minutes', now() - interval '5 minutes', now() - interval"
                + " '5 minutes');");

        // The other organization's events never reach this address.
        webhooks.create(admin(other, "user.manage", "audit.read"), new Webhooks.Change("Other",
                "https://other.example.org/in", List.of("audit.recorded"), true, null), "r-2", null);

        assertThat(webhooks.queue(org)).isEqualTo(3); // webhook.created, alert.opened, alert.closed
        assertThat(webhooks.queue(org)).isZero(); // nothing twice
        SENT.clear();
        answer = 200;
        assertThat(webhooks.send(org)).isEqualTo(3);
        assertThat(SENT).hasSize(3).allMatch(s -> s.url().getHost().equals("hooks.example.org"));
        assertThat(SENT).extracting(s -> s.headers().get("X-ClassGuard-Event"))
                .containsExactlyInAnyOrder("audit.recorded", "alert.opened", "alert.closed");
        Sent audited = SENT.stream().filter(s -> s.headers().get("X-ClassGuard-Event").equals("audit.recorded"))
                .findFirst().orElseThrow();
        assertThat(audited.body()).contains("\"action\":\"webhook.created\"")
                .contains("\"networkAddress\":\"192.0.2.7\"")
                .contains("\"organizationId\":\"" + org.value() + "\"");
        Sent alert = SENT.stream().filter(s -> s.headers().get("X-ClassGuard-Event").equals("alert.opened"))
                .findFirst().orElseThrow();
        assertThat(alert.body()).contains("\"deviceName\":\"PC-101\"").contains("\"kind\":\"disk_low\"");
        // The signature is HMAC-SHA-256 of "t.body" with the secret.
        String signature = audited.headers().get("X-ClassGuard-Signature");
        long t = Long.parseLong(signature.substring(2, signature.indexOf(',')));
        assertThat(signature).endsWith(",v1=" + Webhooks.signature(secret, t,
                audited.body().getBytes(StandardCharsets.UTF_8)));
        assertThat(sql("SELECT count(*) FROM app.webhook_delivery WHERE organization_id = '" + org.value()
                + "' AND state = 'sent' AND response_status = 200;")).isEqualTo("3");

        // A failing address: the delivery waits for its next attempt and the address counts the failure.
        webhooks.change(admin, created.endpoint().id(), new Webhooks.Change(null, null, null, null,
                created.endpoint().revision()), "r-3", null);
        webhooks.queue(org);
        SENT.clear();
        answer = 503;
        assertThat(webhooks.send(org)).isZero();
        assertThat(sql("SELECT state || ' ' || attempts || ' ' || failure || ' ' || (next_attempt_at > now())"
                + " FROM app.webhook_delivery WHERE organization_id = '" + org.value() + "' AND state = 'queued';"))
                .isEqualTo("queued 1 status_503 true");
        assertThat(sql("SELECT failures_in_row || ' ' || last_failure FROM app.webhook_endpoint WHERE id = '"
                + created.endpoint().id() + "';")).isEqualTo("1 status_503");
        // The sixth failure ends it.
        sql("UPDATE app.webhook_delivery SET attempts = 5, next_attempt_at = now() WHERE organization_id = '"
                + org.value() + "' AND state = 'queued';");
        answer = -1;
        webhooks.send(org);
        assertThat(sql("SELECT state || ' ' || attempts || ' ' || failure FROM app.webhook_delivery WHERE"
                + " organization_id = '" + org.value() + "' AND event_type = 'audit.recorded' ORDER BY created_at DESC"
                + " LIMIT 1;")).isEqualTo("failed 6 connection_failed");
    }

    @Test
    void testRenewDisableAndDelete() {
        OrganizationId org = organization("hook-manage");
        ConsolePrincipal admin = admin(org, "user.manage");
        Webhooks.Result.WithSecret created = (Webhooks.Result.WithSecret) webhooks.create(admin,
                new Webhooks.Change("Bridge", "https://hooks.example.org/in", List.of("alert.opened"), true, null),
                "r", null);
        UUID id = created.endpoint().id();
        answer = 204;
        assertThat(webhooks.test(admin, id)).isEqualTo(new Webhooks.Result.Tested(true, 204, null));
        answer = 500;
        assertThat(webhooks.test(admin, id)).isEqualTo(new Webhooks.Result.Tested(false, 500, "status_500"));
        assertThat(webhooks.deliveries(admin, id).orElseThrow()).extracting(Webhooks.Delivery::state)
                .containsExactlyInAnyOrder("sent", "failed");

        Webhooks.Result.WithSecret renewed = (Webhooks.Result.WithSecret) webhooks.renewSecret(admin, id, "r", null);
        assertThat(renewed.secret()).isNotEqualTo(created.secret());
        assertThat(webhooks.change(admin, id, new Webhooks.Change(null, null, null, false, 1L), "r", null))
                .isInstanceOf(Webhooks.Result.OldRevision.class);
        Webhooks.Result saved = webhooks.change(admin, id, new Webhooks.Change("Renamed", null, null, false,
                renewed.endpoint().revision()), "r", null);
        assertThat(((Webhooks.Result.Saved) saved).endpoint().enabled()).isFalse();
        assertThat(((Webhooks.Result.Saved) saved).endpoint().name()).isEqualTo("Renamed");

        // Another organization cannot see or change it.
        ConsolePrincipal stranger = admin(organization("hook-stranger"), "user.manage");
        assertThat(webhooks.delete(stranger, id, "r", null)).isInstanceOf(Webhooks.Result.NotFound.class);
        assertThat(webhooks.deliveries(stranger, id)).isEmpty();
        assertThat(webhooks.delete(admin, id, "r", null)).isInstanceOf(Webhooks.Result.Deleted.class);
        assertThat(sql("SELECT count(*) FROM app.webhook_delivery WHERE endpoint_id = '" + id + "';")).isEqualTo("0");
        assertThatThrownBy(() -> webhooks.list(admin(org, "device.read"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void siemReceivesSyslogOverTls() throws Exception {
        OrganizationId org = organization("siem-send");
        ConsolePrincipal admin = admin(org, "user.manage", "audit.read");
        try (SyslogServer server = new SyslogServer(material)) {
            Outbound outbound = new Outbound(clientFactory(material.caCertificate()), true, p -> server.port());
            SiemExport siem = new SiemExport(storage, audit, () -> false, outbound, Clock.systemUTC());
            assertThat(siem.test(admin)).isInstanceOf(SiemExport.Result.NotConfigured.class);
            assertThat(siem.save(admin, new SiemExport.Change(true, "bad host!", 6514, null, 0L), "r", null))
                    .isEqualTo(new SiemExport.Result.Invalid("host"));
            assertThat(siem.save(admin, new SiemExport.Change(true, "localhost", 6514, "not a pem", 0L), "r", null))
                    .isEqualTo(new SiemExport.Result.Invalid("caCertificate"));
            String ca = Files.readString(material.caCertificate());
            SiemExport.Result saved = siem.save(admin, new SiemExport.Change(true, "localhost", 6514, ca, 0L), "r-9",
                    null);
            assertThat(((SiemExport.Result.Saved) saved).settings().configured()).isTrue();
            assertThat(siem.save(admin, new SiemExport.Change(true, "localhost", 6514, ca, 0L), "r", null))
                    .isInstanceOf(SiemExport.Result.OldRevision.class);

            // The record of the change itself comes after the cursor and is sent.
            assertThat(siem.send(org)).isEqualTo(1);
            List<String> messages = server.messages(1);
            assertThat(messages.get(0)).startsWith("<134>1 ").contains(" classguard classguard - audit ")
                    .contains("[classguard@32473 org=\"" + org.value() + "\" type=\"audit.recorded\"")
                    .contains("\"action\":\"siem.changed\"");
            assertThat(siem.send(org)).isZero();
            assertThat(siem.test(admin)).isEqualTo(new SiemExport.Result.Tested(true, null));
            assertThat(server.messages(2).get(1)).contains(" - test [classguard@32473");
            assertThat(sql("SELECT sent_total FROM app.siem_setting WHERE organization_id = '" + org.value() + "';"))
                    .isEqualTo("1");
        }
        // Without the server the failure is kept, the cursor stays.
        SiemExport down = new SiemExport(storage, audit, () -> false, new Outbound(
                clientFactory(material.caCertificate()), true, p -> 1), Clock.systemUTC());
        sql("UPDATE app.siem_setting SET audit_position = audit_position - 1 WHERE organization_id = '" + org.value()
                + "';");
        assertThat(down.send(org)).isZero();
        assertThat(sql("SELECT last_failure FROM app.siem_setting WHERE organization_id = '" + org.value() + "';"))
                .isEqualTo("connection_failed");
    }

    @Test
    void privateAddressesAreRefusedByDefault() throws Exception {
        Outbound outbound = Outbound.standard(false);
        assertThatThrownBy(() -> outbound.open("localhost", 443)).isInstanceOf(Outbound.Refused.class)
                .hasMessage("address_refused");
        assertThat(Outbound.publicAddress(java.net.InetAddress.getByName("100.64.1.1"))).isFalse();
        assertThat(Outbound.publicAddress(java.net.InetAddress.getByName("fd00::1"))).isFalse();
        assertThat(Outbound.publicAddress(java.net.InetAddress.getByName("172.16.0.1"))).isFalse();
        assertThat(Outbound.publicAddress(java.net.InetAddress.getByName("203.0.113.5"))).isTrue();
        assertThat(Outbound.publicAddress(java.net.InetAddress.getByName("2001:db8::1"))).isTrue();
        assertThat(HttpsPoster.status(new java.io.ByteArrayInputStream("HTTP/1.1 204 No Content\r\n"
                .getBytes(StandardCharsets.US_ASCII)))).isEqualTo(204);
        assertThatThrownBy(() -> HttpsPoster.status(new java.io.ByteArrayInputStream("SSH-2.0\r\n"
                .getBytes(StandardCharsets.US_ASCII)))).isInstanceOf(Outbound.Refused.class);
    }

    static SSLSocketFactory clientFactory(Path caCertificate) throws Exception {
        try (InputStream in = Files.newInputStream(caCertificate)) {
            KeyStore trust = KeyStore.getInstance(KeyStore.getDefaultType());
            trust.load(null, null);
            trust.setCertificateEntry("ca", CertificateFactory.getInstance("X.509").generateCertificate(in));
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(trust);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, factory.getTrustManagers(), null);
            return context.getSocketFactory();
        }
    }

    /** A TLS syslog receiver with octet-counting framing (RFC 5425) for the test certificate of "localhost". */
    static final class SyslogServer implements AutoCloseable {
        private final SSLServerSocket socket;
        private final List<String> received = new CopyOnWriteArrayList<>();
        private final Thread thread;

        SyslogServer(TestMaterial material) throws Exception {
            Path p12 = material.root().resolve("syslog-" + System.nanoTime() + ".p12");
            Process process = new ProcessBuilder("openssl", "pkcs12", "-export", "-in",
                    material.serverCertificate().toString(), "-inkey", material.serverKey().toString(), "-out",
                    p12.toString(), "-passout", "pass:test").redirectErrorStream(true).start();
            process.getInputStream().readAllBytes();
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IOException("openssl pkcs12 failed");
            }
            KeyStore keys = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(p12)) {
                keys.load(in, "test".toCharArray());
            }
            KeyManagerFactory factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(keys, "test".toCharArray());
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(factory.getKeyManagers(), null, null);
            socket = (SSLServerSocket) context.getServerSocketFactory().createServerSocket(0, 5,
                    java.net.InetAddress.getLoopbackAddress());
            thread = new Thread(this::serve, "test-syslog");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return socket.getLocalPort();
        }

        private void serve() {
            while (!socket.isClosed()) {
                try (java.net.Socket client = socket.accept(); InputStream in = client.getInputStream()) {
                    while (true) {
                        ByteArrayOutputStream length = new ByteArrayOutputStream();
                        int c;
                        while ((c = in.read()) != -1 && c != ' ') {
                            length.write(c);
                        }
                        if (c == -1) {
                            break;
                        }
                        byte[] message = in.readNBytes(Integer.parseInt(length.toString(StandardCharsets.US_ASCII)));
                        received.add(new String(message, StandardCharsets.UTF_8));
                    }
                } catch (IOException | RuntimeException e) {
                    // next connection
                }
            }
        }

        List<String> messages(int atLeast) throws InterruptedException {
            for (int i = 0; i < 100 && received.size() < atLeast; i++) {
                Thread.sleep(50);
            }
            return new ArrayList<>(received);
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
