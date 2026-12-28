package uz.classguard.audit.internal.integration;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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
 * Webhooks of an organization (map 19.4, D-228).
 * <ul>
 * <li>A user with {@code user.manage} and the whole organization names up to {@link #MAX_ENDPOINTS} HTTPS addresses,
 * each with the events it wants ({@link #EVENTS}); {@code audit.recorded} needs {@code audit.read} as well. Changes
 * are audited.</li>
 * <li>Each request is signed: {@code X-ClassGuard-Signature: t=<unix seconds>,v1=<hex HMAC-SHA-256 of
 * "t.body">} with the address's secret ({@code whsec_…}). The secret is shown when the address is made and when it
 * is renewed; it is not stored but derived from the server key, the organization, the address and its
 * {@code secret_version}.</li>
 * <li>The job queues one delivery per event and address ({@link #queue}) and sends the due ones ({@link #send}): up
 * to six attempts (1, 5, 30 minutes, 2 and 6 hours apart); a 2xx answer counts as delivered. Finished deliveries stay
 * {@link #KEEP}.</li>
 * </ul>
 */
public class Webhooks {

    public static final List<String> EVENTS = List.of("alert.opened", "alert.escalated", "alert.closed",
            "room_alert.opened", "room_alert.closed", "audit.recorded");
    static final int MAX_ENDPOINTS = 10;
    static final int MAX_ATTEMPTS = 6;
    static final int BATCH = 100;
    static final Duration KEEP = Duration.ofDays(30);
    private static final Duration[] RETRY = {Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30),
        Duration.ofHours(2), Duration.ofHours(6)};

    public record Endpoint(UUID id, String name, String url, List<String> events, boolean enabled, Instant createdAt,
            String createdByName, Instant changedAt, long revision, int failuresInRow, Instant lastSuccessAt,
            Instant lastFailureAt, String lastFailure) {
    }

    public record Delivery(UUID id, String eventType, String eventKey, Instant createdAt, String state, int attempts,
            Instant nextAttemptAt, Instant finishedAt, Integer responseStatus, String failure) {
    }

    public record Change(String name, String url, List<String> events, Boolean enabled, Long revision) {
    }

    public sealed interface Result {
        /** A new address or a renewed secret; {@code secret} is shown once. */
        record WithSecret(Endpoint endpoint, String secret) implements Result {
            @Override
            public String toString() {
                return "WithSecret[" + endpoint.id() + "]";
            }
        }

        record Saved(Endpoint endpoint) implements Result {
        }

        record Deleted() implements Result {
        }

        record Tested(boolean delivered, Integer status, String failure) implements Result {
        }

        record NotFound() implements Result {
        }

        record TooMany() implements Result {
        }

        record OldRevision() implements Result {
        }

        record Invalid(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final byte[] secretKey;
    private final HttpsPoster.Sender sender;
    private final boolean privateAllowed;
    private final Clock clock;

    Webhooks(Storage storage, AuditLog audit, AuditStorageState storageState, byte[] serverKey,
            HttpsPoster.Sender sender, boolean privateAllowed, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        if (serverKey == null || serverKey.length < 32) {
            throw new IllegalArgumentException("webhook key: at least 32 bytes");
        }
        this.secretKey = hmac(serverKey, "classguard webhook secret key v1".getBytes(StandardCharsets.UTF_8));
        this.sender = sender;
        this.privateAllowed = privateAllowed;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- management

    public List<Endpoint> list(ConsolePrincipal admin) {
        return storage.inOrganization(organization(admin), Access.READ_ONLY, s -> s.query("SELECT *,"
                + " array_to_string(events, ',') AS events_text FROM app.webhook_endpoint ORDER BY created_at, id")
                .stream().map(Webhooks::endpoint).toList());
    }

    public Result create(ConsolePrincipal admin, Change change, String requestId, String address) {
        OrganizationId organization = organization(admin);
        Optional<Result> invalid = check(admin, change.name(), change.url(), change.events());
        if (invalid.isPresent()) {
            return invalid.get();
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID id = UUID.randomUUID();
        String name = change.name().strip();
        List<String> events = ordered(change.events());
        boolean enabled = change.enabled() == null || change.enabled();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            int count = s.queryOne("SELECT count(*) AS n FROM app.webhook_endpoint").map(r -> r.getInteger("n"))
                    .orElse(0);
            if (count >= MAX_ENDPOINTS) {
                return new Result.TooMany();
            }
            startCursor(s, now);
            s.update("INSERT INTO app.webhook_endpoint (organization_id, id, name, url, events, enabled,"
                    + " secret_version, created_at, created_by_name, changed_at, revision) VALUES (?, ?, ?, ?,"
                    + " string_to_array(?, ','), ?, 1, ?, ?, ?, 1)", organization, id, name, change.url().strip(),
                    String.join(",", events), enabled, now, cut(admin.actorName()), now);
            record(s, admin, requestId, address, "webhook.created", id, name, Map.of("events", String.join(",",
                    events), "url", change.url().strip()));
            Endpoint endpoint = read(s, id).orElseThrow();
            return new Result.WithSecret(endpoint, secret(organization, id, 1));
        });
    }

    public Result change(ConsolePrincipal admin, UUID id, Change change, String requestId, String address) {
        OrganizationId organization = organization(admin);
        if (change.revision() == null) {
            return new Result.Invalid("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Endpoint> found = read(s, id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            Endpoint old = found.get();
            if (old.revision() != change.revision()) {
                return new Result.OldRevision();
            }
            String name = change.name() == null ? old.name() : change.name();
            String url = change.url() == null ? old.url() : change.url();
            List<String> events = change.events() == null ? old.events() : change.events();
            Optional<Result> invalid = check(admin, name, url, events);
            if (invalid.isPresent()) {
                return invalid.get();
            }
            boolean enabled = change.enabled() == null ? old.enabled() : change.enabled();
            if (enabled && !old.enabled()) {
                startCursor(s, now);
            }
            s.update("UPDATE app.webhook_endpoint SET name = ?, url = ?, events = string_to_array(?, ','), enabled = ?,"
                    + " changed_at = greatest(?, created_at), revision = revision + 1, failures_in_row = CASE WHEN ?"
                    + " THEN 0 ELSE failures_in_row END WHERE id = ?", name.strip(), url.strip(),
                    String.join(",", ordered(events)), enabled, now, enabled && !old.enabled(), id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("events", String.join(",", ordered(events)));
            details.put("url", url.strip());
            details.put("enabled", Boolean.toString(enabled));
            record(s, admin, requestId, address, "webhook.changed", id, name.strip(), details);
            return new Result.Saved(read(s, id).orElseThrow());
        });
    }

    public Result delete(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Endpoint> found = read(s, id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            s.update("DELETE FROM app.webhook_endpoint WHERE id = ?", id);
            record(s, admin, requestId, address, "webhook.deleted", id, found.get().name(), Map.of());
            return new Result.Deleted();
        });
    }

    public Result renewSecret(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name, secret_version FROM app.webhook_endpoint WHERE id = ?"
                    + " FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            int version = found.get().getInteger("secret_version") + 1;
            s.update("UPDATE app.webhook_endpoint SET secret_version = ?, changed_at = greatest(?, created_at),"
                    + " revision = revision + 1 WHERE id = ?", version, now, id);
            record(s, admin, requestId, address, "webhook.secret_renewed", id, found.get().getString("name"),
                    Map.of());
            return new Result.WithSecret(read(s, id).orElseThrow(), secret(organization, id, version));
        });
    }

    public Optional<List<Delivery>> deliveries(ConsolePrincipal admin, UUID id) {
        return storage.inOrganization(organization(admin), Access.READ_ONLY, s -> {
            if (read(s, id).isEmpty()) {
                return Optional.<List<Delivery>>empty();
            }
            return Optional.of(s.query("SELECT * FROM app.webhook_delivery WHERE endpoint_id = ? ORDER BY created_at"
                    + " DESC, id LIMIT 100", id).stream().map(Webhooks::delivery).toList());
        });
    }

    /** Sends a {@code test} event at once and keeps it in the deliveries. */
    public Result test(ConsolePrincipal admin, UUID id) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        UUID delivery = UUID.randomUUID();
        Optional<Row> endpoint = storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT url, secret_version FROM app.webhook_endpoint WHERE id = ?", id);
            found.ifPresent(r -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("id", "test:" + delivery);
                body.put("type", "test");
                body.put("occurredAt", now.toString());
                body.put("organizationId", organization.value().toString());
                body.put("data", Map.of("message", "A test from ClassGuard by " + cut(admin.actorName())));
                s.update("INSERT INTO app.webhook_delivery (organization_id, id, endpoint_id, event_key, event_type,"
                        + " payload, created_at, state, next_attempt_at) VALUES (?, ?, ?, ?, 'test', ?, ?, 'queued',"
                        + " ?)",
                        organization, delivery, id, "test:" + delivery, IntegrationEvents.JSON.writeValueAsString(body),
                        now, now);
            });
            return found;
        });
        if (endpoint.isEmpty()) {
            return new Result.NotFound();
        }
        Attempt attempt = attempt(organization, delivery);
        return new Result.Tested(attempt.delivered(), attempt.status(), attempt.failure());
    }

    // ---------------------------------------------------------------- the job

    /**
     * Queues the events after the organization's cursor for every enabled address that wants them; with no enabled
     * address the cursor only moves to the end. Returns the number of deliveries queued.
     */
    int queue(OrganizationId organization) {
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            List<Row> endpoints = s.query("SELECT id, array_to_string(events, ',') AS events FROM app.webhook_endpoint"
                    + " WHERE enabled");
            Optional<Row> cursor = s.queryOne("SELECT audit_position, alert_since FROM app.integration_cursor"
                    + " FOR UPDATE");
            if (cursor.isEmpty()) {
                return 0;
            }
            IntegrationEvents.Read read;
            if (endpoints.isEmpty()) {
                read = IntegrationEvents.head(s, now);
            } else {
                read = IntegrationEvents.read(s, cursor.get().getLong("audit_position"),
                        cursor.get().getInstant("alert_since"), now);
            }
            int queued = 0;
            for (IntegrationEvents.Event e : read.events()) {
                String payload = null;
                for (Row endpoint : endpoints) {
                    if (!List.of(endpoint.getString("events").split(",")).contains(e.type())) {
                        continue;
                    }
                    if (payload == null) {
                        payload = IntegrationEvents.payload(organization, e);
                    }
                    queued += s.update("INSERT INTO app.webhook_delivery (organization_id, id, endpoint_id, event_key,"
                            + " event_type, payload, created_at, state, next_attempt_at) VALUES (?, ?, ?, ?, ?, ?, ?,"
                            + " 'queued', ?) ON CONFLICT (organization_id, endpoint_id, event_key) DO NOTHING",
                            organization, UUID.randomUUID(), endpoint.getUuid("id"), e.key(), e.type(), payload, now,
                            now);
                }
            }
            s.update("UPDATE app.integration_cursor SET audit_position = greatest(audit_position, ?), alert_since ="
                    + " greatest(alert_since, ?)", read.auditPosition(), read.alertSince());
            return queued;
        });
    }

    /** Sends the due deliveries of an organization (at most {@link #BATCH}) and removes old finished ones. */
    int send(OrganizationId organization) {
        Instant now = now();
        List<UUID> due = storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("SELECT d.id FROM"
                + " app.webhook_delivery d JOIN app.webhook_endpoint e ON e.organization_id = d.organization_id"
                + " AND e.id = d.endpoint_id WHERE d.state = 'queued' AND d.next_attempt_at <= ? AND e.enabled"
                + " ORDER BY d.next_attempt_at, d.created_at LIMIT ?", now, BATCH).stream()
                .map(r -> r.getUuid("id")).toList());
        int delivered = 0;
        for (UUID id : due) {
            if (attempt(organization, id).delivered()) {
                delivered++;
            }
        }
        Instant cut = now.minus(KEEP);
        storage.inOrganization(organization, Access.READ_WRITE,
                s -> s.update("DELETE FROM app.webhook_delivery WHERE state <> 'queued' AND created_at < ?", cut));
        return delivered;
    }

    private record Attempt(boolean delivered, Integer status, String failure) {
    }

    private Attempt attempt(OrganizationId organization, UUID delivery) {
        Optional<Row> found = storage.inOrganization(organization, Access.READ_ONLY, s -> s.queryOne("SELECT d.id,"
                + " d.endpoint_id, d.event_type, d.payload, d.attempts, e.url, e.secret_version FROM"
                + " app.webhook_delivery d JOIN app.webhook_endpoint e ON e.organization_id = d.organization_id AND"
                + " e.id = d.endpoint_id WHERE d.id = ? AND d.state = 'queued'", delivery));
        if (found.isEmpty()) {
            return new Attempt(false, null, "not_queued");
        }
        Row r = found.get();
        UUID endpoint = r.getUuid("endpoint_id");
        byte[] body = r.getString("payload").getBytes(StandardCharsets.UTF_8);
        long seconds = clock.instant().getEpochSecond();
        String secret = secret(organization, endpoint, r.getInteger("secret_version"));
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("User-Agent", "ClassGuard-Webhook/1");
        headers.put("X-ClassGuard-Event", r.getString("event_type"));
        headers.put("X-ClassGuard-Delivery", delivery.toString());
        headers.put("X-ClassGuard-Signature", "t=" + seconds + ",v1=" + signature(secret, seconds, body));
        Integer status = null;
        String failure = null;
        try {
            URI url = new URI(r.getString("url"));
            status = sender.post(url, headers, body);
            if (status < 200 || status > 299) {
                failure = "status_" + status;
            }
        } catch (URISyntaxException e) {
            failure = "url_refused";
        } catch (Outbound.Refused e) {
            failure = e.reason();
        }
        boolean delivered = failure == null;
        int attempts = r.getInteger("attempts") + 1;
        Instant now = now();
        Integer answered = status;
        String reason = failure;
        storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (delivered) {
                s.update("UPDATE app.webhook_delivery SET state = 'sent', attempts = ?, finished_at = greatest(?,"
                        + " created_at), response_status = ?, failure = NULL WHERE id = ?", attempts, now, answered,
                        delivery);
                s.update("UPDATE app.webhook_endpoint SET failures_in_row = 0, last_success_at = ? WHERE id = ?", now,
                        endpoint);
            } else {
                boolean last = attempts >= MAX_ATTEMPTS || "test".equals(r.getString("event_type"));
                s.update("UPDATE app.webhook_delivery SET state = ?, attempts = ?, next_attempt_at = ?, finished_at ="
                        + " ?, response_status = ?, failure = ? WHERE id = ?", last ? "failed" : "queued", attempts,
                        last ? now : now.plus(RETRY[Math.min(attempts - 1, RETRY.length - 1)]), last ? now : null,
                        answered, reason, delivery);
                s.update("UPDATE app.webhook_endpoint SET failures_in_row = failures_in_row + 1, last_failure_at = ?,"
                        + " last_failure = ? WHERE id = ?", now, reason, endpoint);
            }
            return null;
        });
        return new Attempt(delivered, status, failure);
    }

    // ---------------------------------------------------------------- helpers

    /** {@code whsec_} and Base64url of HMAC-SHA-256 over organization, address and version. */
    String secret(OrganizationId organization, UUID endpoint, int version) {
        return "whsec_" + Base64.getUrlEncoder().withoutPadding().encodeToString(hmac(secretKey,
                (organization.value() + ":" + endpoint + ":" + version).getBytes(StandardCharsets.UTF_8)));
    }

    static String signature(String secret, long seconds, byte[] body) {
        byte[] prefix = (seconds + ".").getBytes(StandardCharsets.US_ASCII);
        byte[] signed = new byte[prefix.length + body.length];
        System.arraycopy(prefix, 0, signed, 0, prefix.length);
        System.arraycopy(body, 0, signed, prefix.length, body.length);
        return HexFormat.of().formatHex(hmac(secret.getBytes(StandardCharsets.UTF_8), signed));
    }

    private static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA-256 not available", e);
        }
    }

    private Optional<Result> check(ConsolePrincipal admin, String name, String url, List<String> events) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty() || n.length() > 100 || n.chars().anyMatch(Character::isISOControl)) {
            return Optional.of(new Result.Invalid("name"));
        }
        if (!validUrl(url, privateAllowed)) {
            return Optional.of(new Result.Invalid("url"));
        }
        if (events == null || events.isEmpty() || !EVENTS.containsAll(events)) {
            return Optional.of(new Result.Invalid("events"));
        }
        if (events.contains("audit.recorded") && !admin.permissions().contains("audit.read")) {
            return Optional.of(new Result.Invalid("events"));
        }
        return Optional.empty();
    }

    /**
     * An absolute {@code https://} address of at most 500 characters, with a host name or a public literal address,
     * port 443 or 1024 to 65535, no user information and no fragment.
     */
    static boolean validUrl(String url, boolean privateAllowed) {
        if (url == null) {
            return false;
        }
        String u = url.strip();
        if (u.length() < 9 || u.length() > 500 || !u.startsWith("https://")
                || u.chars().anyMatch(c -> c <= ' ' || c == 0x7f)) {
            return false;
        }
        try {
            URI uri = new URI(u);
            if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
                return false;
            }
            int port = uri.getPort();
            if (port != -1 && port != 443 && (port < 1024 || port > 65535)) {
                return false;
            }
            String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
            if (!privateAllowed && (host.equals("localhost") || host.endsWith(".localhost")
                    || host.endsWith(".local") || host.endsWith(".internal"))) {
                return false;
            }
            if (!privateAllowed && (Outbound.literal(host) || host.startsWith("["))) {
                String bare = host.startsWith("[") ? host.substring(1, host.length() - 1) : host;
                return Outbound.publicAddress(java.net.InetAddress.getByName(bare));
            }
            return true;
        } catch (URISyntaxException | java.net.UnknownHostException e) {
            return false;
        }
    }

    private void startCursor(StorageSession s, Instant now) {
        IntegrationEvents.Read head = IntegrationEvents.head(s, now);
        int changed = s.update("UPDATE app.integration_cursor SET audit_position = greatest(audit_position, ?),"
                + " alert_since = greatest(alert_since, ?)", head.auditPosition(), head.alertSince());
        if (changed == 0) {
            s.update("INSERT INTO app.integration_cursor (organization_id, audit_position, alert_since) VALUES (?, ?,"
                    + " ?)", s.organization().orElseThrow(), head.auditPosition(), head.alertSince());
        }
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID id, String name, Map<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "webhook", id, name, new TreeMap<>(details)));
    }

    private static List<String> ordered(List<String> events) {
        return EVENTS.stream().filter(events::contains).toList();
    }

    private static Optional<Endpoint> read(StorageSession s, UUID id) {
        return s.queryOne("SELECT *, array_to_string(events, ',') AS events_text FROM app.webhook_endpoint"
                + " WHERE id = ?", id).map(Webhooks::endpoint);
    }

    private static Endpoint endpoint(Row r) {
        String events = r.getString("events_text");
        List<String> list = events == null || events.isEmpty() ? List.of() : List.of(events.split(","));
        return new Endpoint(r.getUuid("id"), r.getString("name"), r.getString("url"), List.copyOf(list),
                r.getBoolean("enabled"), r.getInstant("created_at"), r.getString("created_by_name"),
                r.getInstant("changed_at"), r.getLong("revision"), r.getInteger("failures_in_row"),
                r.getInstant("last_success_at"), r.getInstant("last_failure_at"), r.getString("last_failure"));
    }

    private static Delivery delivery(Row r) {
        return new Delivery(r.getUuid("id"), r.getString("event_type"), r.getString("event_key"),
                r.getInstant("created_at"), r.getString("state"), r.getInteger("attempts"),
                r.getInstant("next_attempt_at"), r.getInstant("finished_at"), r.getInteger("response_status"),
                r.getString("failure"));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static String cut(String name) {
        String n = name == null || name.isBlank() ? "unknown" : name;
        return n.length() > 200 ? n.substring(0, 200) : n;
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("user.manage")) {
            throw new IllegalStateException("webhooks: not a user with user.manage");
        }
        return p.organization();
    }
}
