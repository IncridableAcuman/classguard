package uz.classguard.audit.internal.integration;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.net.ssl.SSLSocket;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Export of an organization's audit log and alerts to its SIEM (map 19.7, D-229).
 * <ul>
 * <li>One syslog server per organization, set by a user with {@code user.manage}, {@code audit.read} and the whole
 * organization (audited): host, port (6514 by default), on or off, and optionally the PEM certificates of the
 * organization's own authority; without them the JDK's trusted authorities apply. Only TLS (RFC 5425).</li>
 * <li>Each event is one RFC 5424 message with octet-counting framing: facility local0, the severity of the event,
 * {@code MSGID} {@code audit} or {@code alert}, structured data {@code [classguard@32473 org="…" type="…"
 * id="…"]} and the event as JSON (the same as a webhook's body).</li>
 * <li>The job sends the events after the export's own cursor over one connection per run; the cursor moves past
 * every message written. Starting or turning the export on starts at the current end: no old records are sent.</li>
 * </ul>
 */
public class SiemExport {

    static final int DEFAULT_PORT = 6514;
    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.:-]{1,253}");

    public record Settings(boolean configured, boolean enabled, String host, int port, String caCertificate,
            long revision, long sentTotal, Instant lastSentAt, Instant lastFailureAt, String lastFailure) {

        static final Settings NONE = new Settings(false, false, null, DEFAULT_PORT, null, 0, 0, null, null, null);
    }

    public record Change(Boolean enabled, String host, Integer port, String caCertificate, Long revision) {
    }

    public sealed interface Result {
        record Saved(Settings settings) implements Result {
        }

        record Tested(boolean delivered, String failure) implements Result {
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
    private final Outbound outbound;
    private final Clock clock;

    SiemExport(Storage storage, AuditLog audit, AuditStorageState storageState, Outbound outbound, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.outbound = outbound;
        this.clock = clock;
    }

    public Settings settings(ConsolePrincipal admin) {
        return storage.inOrganization(organization(admin), Access.READ_ONLY, SiemExport::settings);
    }

    public Result save(ConsolePrincipal admin, Change change, String requestId, String address) {
        OrganizationId organization = organization(admin);
        if (change == null || change.revision() == null) {
            return new Result.Invalid("revision");
        }
        String host = change.host() == null ? "" : change.host().strip();
        if (!HOST.matcher(host).matches() || !outbound.privateAllowed() && (host.equalsIgnoreCase("localhost")
                || Outbound.literal(host) && !publicLiteral(host))) {
            return new Result.Invalid("host");
        }
        int port = change.port() == null ? DEFAULT_PORT : change.port();
        if (port < 1 || port > 65535) {
            return new Result.Invalid("port");
        }
        String ca = change.caCertificate() == null || change.caCertificate().isBlank() ? null
                : change.caCertificate().strip();
        if (ca != null) {
            try {
                Outbound.certificates(ca);
            } catch (Outbound.Refused e) {
                return new Result.Invalid("caCertificate");
            }
        }
        boolean enabled = change.enabled() == null || change.enabled();
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Settings old = settings(s);
            if (old.revision() != change.revision()) {
                return new Result.OldRevision();
            }
            IntegrationEvents.Read head = IntegrationEvents.head(s, now);
            if (!old.configured()) {
                s.update("INSERT INTO app.siem_setting (organization_id, enabled, host, port, ca_certificate,"
                        + " changed_at, revision, audit_position, alert_since) VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)",
                        organization, enabled, host, port, ca, now, head.auditPosition(), head.alertSince());
            } else {
                boolean restart = enabled && !old.enabled();
                s.update("UPDATE app.siem_setting SET enabled = ?, host = ?, port = ?, ca_certificate = ?, changed_at"
                        + " = ?, revision = revision + 1, audit_position = CASE WHEN ? THEN ? ELSE audit_position END,"
                        + " alert_since = CASE WHEN ? THEN ? ELSE alert_since END", enabled, host, port, ca, now,
                        restart, head.auditPosition(), restart, head.alertSince());
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("host", host);
            details.put("port", Integer.toString(port));
            details.put("enabled", Boolean.toString(enabled));
            details.put("own_authority", Boolean.toString(ca != null));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                    address, "siem.changed", AuditResult.SUCCESS, "siem", null, host, details));
            return new Result.Saved(settings(s));
        });
    }

    /** Sends one test message at once to the saved server, whether the export is on or not. */
    public Result test(ConsolePrincipal admin) {
        OrganizationId organization = organization(admin);
        Settings settings = settings(admin);
        if (!settings.configured()) {
            return new Result.NotConfigured();
        }
        IntegrationEvents.Event event = new IntegrationEvents.Event("test:" + UUID.randomUUID(), "test", now(),
                "info", Map.of("message", "A test from ClassGuard"));
        try {
            write(settings, organization, List.of(event));
            return new Result.Tested(true, null);
        } catch (Outbound.Refused e) {
            return new Result.Tested(false, e.reason());
        }
    }

    /** The job: sends the events after the cursor when the export is on. Returns the number of messages sent. */
    int send(OrganizationId organization) {
        Instant now = now();
        Optional<Object[]> work = storage.inOrganization(organization, Access.READ_ONLY, s -> {
            Optional<Row> r = s.queryOne("SELECT * FROM app.siem_setting WHERE enabled");
            if (r.isEmpty()) {
                return Optional.<Object[]>empty();
            }
            IntegrationEvents.Read read = IntegrationEvents.read(s, r.get().getLong("audit_position"),
                    r.get().getInstant("alert_since"), now);
            return Optional.of(new Object[] {settings(r.get()), read});
        });
        if (work.isEmpty()) {
            return 0;
        }
        Settings settings = (Settings) work.get()[0];
        IntegrationEvents.Read read = (IntegrationEvents.Read) work.get()[1];
        String failure = null;
        if (!read.events().isEmpty()) {
            try {
                write(settings, organization, read.events());
            } catch (Outbound.Refused e) {
                failure = e.reason();
            }
        }
        String reason = failure;
        Instant done = now();
        storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (reason == null) {
                s.update("UPDATE app.siem_setting SET audit_position = greatest(audit_position, ?), alert_since ="
                        + " greatest(alert_since, ?), sent_total = sent_total + ?, last_sent_at = CASE WHEN ? > 0 THEN"
                        + " ? ELSE last_sent_at END", read.auditPosition(), read.alertSince(), read.events().size(),
                        read.events().size(), done);
            } else {
                s.update("UPDATE app.siem_setting SET last_failure_at = ?, last_failure = ?", done, reason);
            }
            return null;
        });
        return reason == null ? read.events().size() : 0;
    }

    private void write(Settings settings, OrganizationId organization, List<IntegrationEvents.Event> events)
            throws Outbound.Refused {
        Outbound target = settings.caCertificate() == null ? outbound : outbound.trusting(settings.caCertificate());
        try (SSLSocket socket = target.open(settings.host(), settings.port())) {
            OutputStream out = socket.getOutputStream();
            for (IntegrationEvents.Event e : events) {
                byte[] message = message(organization, e).getBytes(StandardCharsets.UTF_8);
                out.write((message.length + " ").getBytes(StandardCharsets.US_ASCII));
                out.write(message);
            }
            out.flush();
        } catch (java.net.SocketTimeoutException e) {
            throw new Outbound.Refused("timeout");
        } catch (IOException e) {
            throw new Outbound.Refused("connection_failed");
        }
    }

    /** One RFC 5424 message of an event. */
    static String message(OrganizationId organization, IntegrationEvents.Event e) {
        int severity = switch (e.severity()) {
            case "critical" -> 2;
            case "warning" -> 4;
            default -> 6;
        };
        int priority = 16 * 8 + severity;
        String msgid = e.type().startsWith("alert.") ? "alert" : e.type().startsWith("audit.") ? "audit" : "test";
        return "<" + priority + ">1 " + e.occurredAt().truncatedTo(ChronoUnit.MICROS) + " classguard classguard - "
                + msgid + " [classguard@32473 org=\"" + organization.value() + "\" type=\"" + param(e.type())
                + "\" id=\"" + param(e.key()) + "\"] " + IntegrationEvents.payload(organization, e);
    }

    private static String param(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("]", "\\]");
    }

    private static boolean publicLiteral(String host) {
        try {
            return Outbound.publicAddress(java.net.InetAddress.getByName(host));
        } catch (java.net.UnknownHostException e) {
            return false;
        }
    }

    private static Settings settings(StorageSession s) {
        return s.queryOne("SELECT * FROM app.siem_setting").map(SiemExport::settings).orElse(Settings.NONE);
    }

    private static Settings settings(Row r) {
        return new Settings(true, r.getBoolean("enabled"), r.getString("host"), r.getInteger("port"),
                r.getString("ca_certificate"), r.getLong("revision"), r.getLong("sent_total"),
                r.getInstant("last_sent_at"), r.getInstant("last_failure_at"), r.getString("last_failure"));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("user.manage")
                || !p.permissions().contains("audit.read")) {
            throw new IllegalStateException("siem: not a user with user.manage and audit.read");
        }
        return p.organization();
    }
}
