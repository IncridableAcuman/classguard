package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.support.TestMaterial;

/** The SMTP client of alert e-mails (D-225) against a local test server with a test authority. */
class SmtpClientTest {

    private static TestMaterial material;

    @BeforeAll
    static void start() {
        material = TestMaterial.create().withTls();
    }

    @AfterAll
    static void stop() {
        material.close();
    }

    private static SmtpClient.Server server(String security, String user, String password) {
        return new SmtpClient.Server("localhost", 587, security, user, password, "alerts@school.example");
    }

    private static String body(String data) {
        String encoded = data.substring(data.indexOf("\n\n") + 2).replace("\n", "");
        return new String(Base64.getMimeDecoder().decode(encoded), StandardCharsets.UTF_8);
    }

    @Test
    void sendsOverStarttlsWithAuthentication() throws Exception {
        try (FakeSmtpServer smtp = new FakeSmtpServer(material, false)) {
            smtp.client(material).send(server("starttls", "mailer", "s3cret"), "aziza@school.example",
                    "ClassGuard alert: Lab-PC-01", "Line one\n.dot line\nO'zbekcha: ʻ");
            assertThat(smtp.received()).hasSize(1);
            FakeSmtpServer.Received r = smtp.received().get(0);
            assertThat(r.auth()).isEqualTo("\0mailer\0s3cret");
            assertThat(r.from()).isEqualTo("<alerts@school.example>");
            assertThat(r.to()).isEqualTo("<aziza@school.example>");
            assertThat(r.data()).contains("Subject: ClassGuard alert: Lab-PC-01\n", "Auto-Submitted: auto-generated");
            assertThat(body(r.data())).isEqualTo("Line one\r\n.dot line\r\nO'zbekcha: ʻ");
        }
    }

    @Test
    void sendsOverTlsAtOnceWithoutAuthentication() throws Exception {
        try (FakeSmtpServer smtp = new FakeSmtpServer(material, true)) {
            smtp.client(material).send(server("tls", null, null), "a@school.example", "Test", "Hello");
            assertThat(smtp.received()).singleElement().extracting(FakeSmtpServer.Received::auth).isNull();
        }
    }

    @Test
    void failuresAreFixedReasons() {
        try (FakeSmtpServer smtp = new FakeSmtpServer(material, false)) {
            smtp.refuseAuth(true);
            assertThatThrownBy(() -> smtp.client(material).send(server("starttls", "u", "wrong"), "a@school.example",
                    "S", "B")).isInstanceOf(SmtpClient.Failure.class).hasMessage("authentication_refused");
            smtp.offerStarttls(false);
            assertThatThrownBy(() -> smtp.client(material).send(server("starttls", "u", "p"), "a@school.example",
                    "S", "B")).hasMessage("starttls_missing");
            assertThat(smtp.received()).isEmpty();
        }
        // A certificate of an authority the client does not trust is refused.
        try (FakeSmtpServer smtp = new FakeSmtpServer(material, true)) {
            SmtpClient untrusting = new SmtpClient(
                    (javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault(), true, p -> smtp.port());
            assertThatThrownBy(() -> untrusting.send(server("tls", null, null), "a@school.example", "S", "B"))
                    .hasMessage("tls_failed");
        }
    }

    @Test
    void theServerItselfAndOtherPortsAreRefused() {
        SmtpClient real = new SmtpClient();
        assertThatThrownBy(() -> real.send(server("tls", null, null), "a@school.example", "S", "B"))
                .hasMessage("address_refused");
        assertThatThrownBy(() -> real.send(new SmtpClient.Server("smtp.example.org", 22, "tls", null, null,
                "a@example.org"), "a@school.example", "S", "B")).hasMessage("port_refused");
    }

    @Test
    void headersCannotBeInjected() {
        assertThat(SmtpClient.subjectHeader("A\r\nBcc: x@evil.example")).isEqualTo("A Bcc: x@evil.example");
        assertThat(SmtpClient.subjectHeader("Ogohlantirish — kompyuter")).startsWith("=?UTF-8?B?");
    }

    @Test
    void anAttachmentMakesAMultipartMessageWithSafeNames() {
        String message = SmtpClient.message("reports@school.example", "u@school.example", "Report", "Body",
                new SmtpClient.Attachment("classguard-devices-2026-12-27.csv", "text/csv",
                        "\uFEFFName\r\n.Lab-PC\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(message).contains("Content-Type: multipart/mixed; boundary=\"classguard-",
                "Content-Disposition: attachment; filename=\"classguard-devices-2026-12-27.csv\"")
                .endsWith("--\r\n.\r\n");
        // Every part is base64: no line of the data starts with a dot, and the CSV is not in clear text.
        assertThat(message.lines().filter(l -> l.startsWith(".")).toList()).containsExactly(".");
        assertThat(message).doesNotContain("Lab-PC");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new SmtpClient.Attachment("a\r\nb.csv", "text/csv",
                new byte[0])).isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new SmtpClient.Attachment("a.csv", "text/csv\r\nX: y",
                new byte[0])).isInstanceOf(IllegalArgumentException.class);
    }
}
