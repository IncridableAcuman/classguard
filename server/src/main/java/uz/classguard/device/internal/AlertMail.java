package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * E-mail of alerts (map 12.7, D-225).
 * <ul>
 * <li>An organization names its own SMTP server ({@code policy.manage} with the whole organization, audited): host,
 * one of the ports 25, 465, 587, 2525, {@code starttls} or {@code tls} (never unencrypted), an optional user name and
 * password, and the sender address. The password is stored encrypted ({@link MailPasswordCipher}) and is never
 * answered back, only whether one is set.</li>
 * <li>E-mails are queued in the transaction that decides them ({@link #queue}) and sent by the alert job after the
 * checks ({@link #deliver}): up to five attempts (1, 5, 15 and 60 minutes apart), then failed. A failure is stored
 * as a fixed reason, never the server's text. While e-mail is off, due e-mails fail with {@code email_off}. Sent and
 * failed e-mails stay {@link #KEEP} as history.</li>
 * <li>A test e-mail goes at once to the address of the user who asks, and is kept in the history.</li>
 * </ul>
 */
public class AlertMail implements uz.classguard.platform.api.OrganizationMail {

    static final Duration KEEP = Duration.ofDays(30);
    static final int MAX_ATTEMPTS = 5;
    static final int BATCH = 50;
    static final int MAX_LISTED = 100;
    private static final Duration[] RETRY = {Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15),
        Duration.ofMinutes(60)};
    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.:-]{1,253}");
    private static final Pattern ADDRESS = Pattern.compile("[^\\s<>@\\p{Cntrl}]+@[^\\s<>@\\p{Cntrl}]+");

    public record Settings(boolean configured, boolean enabled, String host, int port, String security,
            String username, boolean passwordSet, String fromAddress, long revision) {

        static final Settings NONE = new Settings(false, false, null, 587, "starttls", null, false, null, 0);
    }

    /** A wanted change; {@code password} null keeps the stored one, empty removes it. */
    public record Change(Boolean enabled, String host, Integer port, String security, String username,
            String password, String fromAddress, Long revision) {

        @Override
        public String toString() {
            return "Change[" + host + ":" + port + ", " + security + ", enabled=" + enabled + "]";
        }
    }

    public record Message(UUID id, String reason, String recipient, String subject, Instant createdAt, String state,
            int attempts, Instant finishedAt, String failure) {
    }

    public sealed interface Result {
        record Saved(Settings settings) implements Result {
        }

        record Sent(String recipient) implements Result {
        }

        record Failed(String failure) implements Result {
        }

        record NotConfigured() implements Result {
        }

        record OldRevision() implements Result {
        }

        record Invalid(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final MailPasswordCipher cipher;
    private final SmtpClient smtp;
    private final Clock clock;

    AlertMail(Storage storage, AuditLog audit, AuditStorageState storageState, MailPasswordCipher cipher,
            SmtpClient smtp, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.cipher = cipher;
        this.smtp = smtp;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- settings

    public Settings settings(ConsolePrincipal admin) {
        OrganizationId organization = organization(admin);
        return storage.inOrganization(organization, Access.READ_ONLY, AlertMail::settings);
    }

    static Settings settings(StorageSession s) {
        return s.queryOne("SELECT enabled, host, port, security, username, password_sealed IS NOT NULL AS has_password,"
                + " from_address, revision FROM app.email_setting").map(r -> new Settings(true,
                        r.getBoolean("enabled"), r.getString("host"), r.getInteger("port"), r.getString("security"),
                        r.getString("username"), r.getBoolean("has_password"), r.getString("from_address"),
                        r.getLong("revision"))).orElse(Settings.NONE);
    }

    /** Whether the organization sends e-mail now (read in the caller's transaction). */
    static boolean enabled(StorageSession s) {
        return s.queryOne("SELECT enabled FROM app.email_setting").map(r -> r.getBoolean("enabled")).orElse(false);
    }

    public Result change(ConsolePrincipal admin, Change c, String requestId, String address) {
        OrganizationId organization = organization(admin);
        if (c.enabled() == null) {
            return new Result.Invalid("enabled");
        }
        String host = c.host() == null ? "" : c.host().trim();
        if (!HOST.matcher(host).matches()) {
            return new Result.Invalid("host");
        }
        if (c.port() == null || !SmtpClient.PORTS.contains(c.port())) {
            return new Result.Invalid("port");
        }
        if (!"starttls".equals(c.security()) && !"tls".equals(c.security())) {
            return new Result.Invalid("security");
        }
        String username = c.username() == null || c.username().isBlank() ? null : c.username().trim();
        if (username != null && (username.length() > 200 || username.chars().anyMatch(Character::isISOControl))) {
            return new Result.Invalid("username");
        }
        if (c.password() != null && (c.password().length() > 200
                || c.password().chars().anyMatch(Character::isISOControl))) {
            return new Result.Invalid("password");
        }
        String from = c.fromAddress() == null ? "" : c.fromAddress().trim();
        if (from.length() > 254 || !ADDRESS.matcher(from).matches()) {
            return new Result.Invalid("fromAddress");
        }
        if (c.revision() == null || c.revision() < 0) {
            return new Result.Invalid("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Settings current = settings(s);
            if (current.revision() != c.revision()) {
                return new Result.OldRevision();
            }
            String sealed;
            String keyId;
            boolean passwordChanged = c.password() != null;
            if (c.password() == null) {
                Optional<Row> stored = s.queryOne("SELECT password_sealed, password_key_id FROM app.email_setting");
                sealed = stored.map(r -> r.getString("password_sealed")).orElse(null);
                keyId = stored.map(r -> r.getString("password_key_id")).orElse(null);
            } else if (c.password().isEmpty()) {
                sealed = null;
                keyId = null;
            } else {
                sealed = cipher.encrypt(c.password(), organization.value().toString());
                keyId = cipher.keyId();
            }
            if (!current.configured()) {
                s.update("INSERT INTO app.email_setting (organization_id, enabled, host, port, security, username,"
                        + " password_sealed, password_key_id, from_address, changed_at, revision)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)", organization, c.enabled(), host, c.port(),
                        c.security(), username, sealed, keyId, from, now);
            } else {
                s.update("UPDATE app.email_setting SET enabled = ?, host = ?, port = ?, security = ?, username = ?,"
                        + " password_sealed = ?, password_key_id = ?, from_address = ?, changed_at = ?,"
                        + " revision = revision + 1", c.enabled(), host, c.port(), c.security(), username, sealed,
                        keyId, from, now);
            }
            // The password itself is never written to the audit log, only that it changed.
            TreeMap<String, String> details = new TreeMap<>();
            details.put("enabled", c.enabled().toString());
            details.put("server", host + ":" + c.port() + " " + c.security());
            details.put("from", from);
            details.put("password", passwordChanged ? (sealed == null ? "removed" : "changed") : "kept");
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                    admin.actorName(), address, "email.settings_changed", AuditResult.SUCCESS, "organization",
                    organization.value(), null, details));
            return new Result.Saved(settings(s));
        });
    }

    // ---------------------------------------------------------------- test and history

    /** Sends a test e-mail to the asking user's own address now; kept in the history. */
    public Result test(ConsolePrincipal admin, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        record Prepared(SmtpClient.Server server, String to, String failure) {
        }
        Prepared prepared = storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Optional<Row> row = s.queryOne("SELECT host, port, security, username, password_sealed, password_key_id,"
                    + " from_address FROM app.email_setting");
            String to = s.queryOne("SELECT email FROM app.user_account WHERE id = ?", admin.actor())
                    .map(r -> r.getString("email")).orElse(null);
            if (row.isEmpty() || to == null) {
                return null;
            }
            try {
                return new Prepared(server(row.get(), organization), to, null);
            } catch (IllegalStateException e) {
                return new Prepared(null, to, "password_unreadable");
            }
        });
        if (prepared == null) {
            return new Result.NotConfigured();
        }
        String language = storage.inOrganization(organization, Access.READ_ONLY,
                s -> ServerText.language(s, organization));
        String subject = ServerText.of(language, "ClassGuard: test e-mail");
        String body = ServerText.of(language, "This is a test e-mail from ClassGuard.\n\nThe SMTP server of your"
                + " organization works: alert e-mails will reach the users who turned them on.\n");
        String failure = prepared.failure();
        if (failure == null) {
            try {
                smtp.send(prepared.server(), prepared.to(), subject, body);
            } catch (SmtpClient.Failure f) {
                failure = f.code();
            }
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String result = failure;
        storage.inOrganization(organization, Access.READ_WRITE, s -> {
            s.update("INSERT INTO app.email_message (organization_id, id, reason, recipient, subject, body, created_at,"
                    + " state, attempts, next_attempt_at, finished_at, failure) VALUES (?, ?, 'test', ?, ?, ?, ?, ?, 1,"
                    + " ?, ?, ?)", organization, UUID.randomUUID(), prepared.to(), subject, body, now,
                    result == null ? "sent" : "failed", now, now, result);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("result", result == null ? "sent" : result);
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                    admin.actorName(), address, "email.test_sent", result == null ? AuditResult.SUCCESS
                            : AuditResult.FAILED, "organization", organization.value(), null, details));
            return null;
        });
        return result == null ? new Result.Sent(prepared.to()) : new Result.Failed(result);
    }

    public List<Message> messages(ConsolePrincipal admin) {
        OrganizationId organization = organization(admin);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("SELECT id, reason, recipient,"
                + " subject, created_at, state, attempts, finished_at, failure FROM app.email_message"
                + " ORDER BY created_at DESC, id LIMIT " + MAX_LISTED).stream().map(r -> new Message(r.getUuid("id"),
                        r.getString("reason"), r.getString("recipient"), r.getString("subject"),
                        r.getInstant("created_at"), r.getString("state"), r.getInteger("attempts"),
                        r.getInstant("finished_at"), r.getString("failure"))).toList());
    }

    // ---------------------------------------------------------------- queue and delivery

    /** Queues one e-mail in the caller's transaction; the subject is cut to 200 and the body to 8000 characters. */
    static void queue(StorageSession s, OrganizationId organization, String reason, String recipient, String subject,
            String body, Instant now) {
        String flat = subject.replaceAll("[\\r\\n]+", " ");
        s.update("INSERT INTO app.email_message (organization_id, id, reason, recipient, subject, body, created_at,"
                + " state, next_attempt_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'queued', ?)", organization,
                UUID.randomUUID(), reason, recipient, flat.length() > 200 ? flat.substring(0, 200) : flat,
                body.length() > 8000 ? body.substring(0, 8000) : body, now, now);
    }

    @Override
    public boolean available(StorageSession session) {
        return enabled(session);
    }

    /** D-244, D-243: a security notice or an e-mail verification code of the identity module. */
    @Override
    public void queueMessage(StorageSession s, OrganizationId organization, String reason, String recipient,
            String subject, String body, Instant now) {
        if (!"security_notice".equals(reason) && !"email_verification".equals(reason)) {
            throw new IllegalArgumentException("e-mail: unknown reason");
        }
        queue(s, organization, reason, recipient, subject, body, now);
    }

    /** Map 15.8 (D-237): a scheduled report's e-mail; the CSV of the run is attached when it is sent. */
    @Override
    public void queueReport(StorageSession s, OrganizationId organization, String recipient, String subject,
            String body, UUID reportRunId, Instant now) {
        String flat = subject.replaceAll("[\\r\\n]+", " ");
        s.update("INSERT INTO app.email_message (organization_id, id, reason, recipient, subject, body, created_at,"
                + " state, next_attempt_at, report_run_id) VALUES (?, ?, 'report', ?, ?, ?, ?, 'queued', ?, ?)",
                organization, UUID.randomUUID(), recipient, flat.length() > 200 ? flat.substring(0, 200) : flat,
                body.length() > 8000 ? body.substring(0, 8000) : body, now, now, reportRunId);
    }

    /** The attachment of a report e-mail: the run's CSV, or empty when the run is gone. */
    private Optional<SmtpClient.Attachment> attachment(OrganizationId organization, UUID run) {
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.queryOne(
                "SELECT report_id, generated_at, content FROM app.report_run WHERE id = ?", run)).map(r ->
                new SmtpClient.Attachment("classguard-" + r.getString("report_id") + "-"
                        + r.getInstant("generated_at").toString().substring(0, 10) + ".csv", "text/csv",
                        r.getString("content").getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    /** Sends the due e-mails of one organization (outside any transaction while talking to the server). */
    public int deliver(OrganizationId organization) {
        record Due(UUID id, String recipient, String subject, String body, int attempts, UUID reportRun) {
        }
        record Batch(Optional<Row> settings, List<Due> due, Instant now) {
        }
        Batch batch = storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now")).orElseThrow();
            List<Due> due = new ArrayList<>();
            for (Row r : s.query("SELECT id, recipient, subject, body, attempts, report_run_id FROM app.email_message"
                    + " WHERE state = 'queued' AND next_attempt_at <= ? ORDER BY next_attempt_at, id LIMIT " + BATCH,
                    now)) {
                due.add(new Due(r.getUuid("id"), r.getString("recipient"), r.getString("subject"), r.getString("body"),
                        r.getInteger("attempts"), r.getUuid("report_run_id")));
            }
            Optional<Row> settings = due.isEmpty() ? Optional.empty() : s.queryOne("SELECT enabled, host, port,"
                    + " security, username, password_sealed, password_key_id, from_address FROM app.email_setting");
            return new Batch(settings, due, now);
        });
        int sent = 0;
        if (!batch.due().isEmpty()) {
            SmtpClient.Server server = null;
            String common = null;
            if (batch.settings().isEmpty() || !batch.settings().get().getBoolean("enabled")) {
                common = "email_off";
            } else {
                try {
                    server = server(batch.settings().get(), organization);
                } catch (IllegalStateException e) {
                    common = "password_unreadable";
                }
            }
            for (Due d : batch.due()) {
                String failure = common;
                SmtpClient.Attachment file = null;
                if (failure == null && d.reportRun() != null) {
                    file = attachment(organization, d.reportRun()).orElse(null);
                    if (file == null) {
                        failure = "attachment_missing";
                    }
                }
                if (failure == null) {
                    try {
                        smtp.send(server, d.recipient(), d.subject(), d.body(), file);
                    } catch (SmtpClient.Failure f) {
                        failure = f.code();
                    }
                }
                Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
                String result = failure;
                boolean last = "email_off".equals(failure) || "attachment_missing".equals(failure)
                        || d.attempts() + 1 >= MAX_ATTEMPTS;
                storage.inOrganization(organization, Access.READ_WRITE, s -> {
                    if (result == null) {
                        s.update("UPDATE app.email_message SET state = 'sent', attempts = attempts + 1,"
                                + " finished_at = greatest(?, created_at), failure = NULL WHERE id = ?"
                                + " AND state = 'queued'", now, d.id());
                    } else if (last) {
                        s.update("UPDATE app.email_message SET state = 'failed', attempts = attempts + 1,"
                                + " finished_at = greatest(?, created_at), failure = ? WHERE id = ? AND state = 'queued'",
                                now, result, d.id());
                    } else {
                        s.update("UPDATE app.email_message SET attempts = attempts + 1, next_attempt_at = ?,"
                                + " failure = ? WHERE id = ? AND state = 'queued'", now.plus(RETRY[d.attempts()]),
                                result, d.id());
                    }
                    return null;
                });
                if (result == null) {
                    sent++;
                }
            }
        }
        Instant cut = batch.now().minus(KEEP);
        storage.inOrganization(organization, Access.READ_WRITE,
                s -> s.update("DELETE FROM app.email_message WHERE state <> 'queued' AND created_at < ?", cut));
        return sent;
    }

    private SmtpClient.Server server(Row r, OrganizationId organization) {
        String password = r.getString("password_sealed") == null ? null
                : cipher.decrypt(r.getString("password_sealed"), r.getString("password_key_id"),
                        organization.value().toString());
        return new SmtpClient.Server(r.getString("host"), r.getInteger("port"), r.getString("security"),
                r.getString("username"), password, r.getString("from_address"));
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("policy.manage")) {
            throw new IllegalStateException("e-mail: not a user with policy.manage");
        }
        return p.organization();
    }
}
