package uz.classguard.enrollment.internal;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Enrollment tokens of one organization (FR-DEV-001, SRS §6.3; D-155 conditionally approved for M4-0):
 * <ul>
 * <li>Creating makes 1 to 50 tokens with an optional label. Each value has 256 random bits and is returned once; the
 * database keeps only its SHA-256 hex. Each token ends exactly 24 hours after creation. The organization comes only
 * from the session. More than 200 open tokens: {@link Result.TooManyOpen}. Two creations at once are serialized by a
 * lock on the organization row, so the limit holds.</li>
 * <li>Listing shows metadata only, never a value or a hash. "expired" is not stored: an open token after its end.</li>
 * <li>Cancelling locks the token row. An open token (also an expired one) becomes cancelled with one audit record; a
 * cancelled one stays as it is without a second record (a repeated or parallel cancel is answered the same way); a
 * used one is refused.</li>
 * </ul>
 * Every change writes its audit record in the same transaction (enrollment → audit, D-155) and is refused in the
 * storage state. Redemption by an agent (the use of a token) is {@link EnrollmentRedemption}; a used token names its
 * device in the list.
 */
public class EnrollmentTokens {

    public static final int MAX_COUNT = 50;
    public static final int MAX_OPEN = 200;
    public static final int MAX_LABEL = 100;
    public static final Duration LIFETIME = Duration.ofHours(24);
    public static final int DEFAULT_PAGE = 50;
    public static final int MAX_PAGE = 200;
    public static final Set<String> STATES = Set.of("open", "expired", "used", "cancelled");
    static final String PERMISSION = "device.enroll";
    private static final Pattern CURSOR = Pattern.compile("[A-Za-z0-9_-]{1,200}");

    /** A new token. {@link #toString()} never shows the value. */
    public record Created(UUID id, String token, String label, Instant expiresAt) {
        @Override
        public String toString() {
            return "Created[id=" + id + ", token=(hidden), expiresAt=" + expiresAt + "]";
        }
    }

    public record Listed(UUID id, String label, String state, Instant createdAt, String createdByName,
            Instant expiresAt, Instant cancelledAt, String cancelledByName, Instant usedAt, UUID deviceId) {
    }

    public record Page(List<Listed> items, String nextCursor) {
    }

    public sealed interface Result {
        record Made(List<Created> tokens) implements Result {
        }

        /** Cancelled now ({@code changed}) or already before. */
        record Cancelled(boolean changed) implements Result {
        }

        record NotFound() implements Result {
        }

        /** 409: the open tokens and the requested count would exceed {@link #MAX_OPEN}. */
        record TooManyOpen(long open) implements Result {
        }

        /** 409 {@code state_conflict}: the token was used. */
        record StateConflict(String reason) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public EnrollmentTokens(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- reading

    public Page list(ConsolePrincipal reader, String state, String cursor, Integer limit) {
        OrganizationId organization = organization(reader);
        int size = limit == null ? DEFAULT_PAGE : limit;
        if (size < 1 || size > MAX_PAGE) {
            throw new EnrollmentInvalid("limit");
        }
        if (state != null && !STATES.contains(state)) {
            throw new EnrollmentInvalid("state");
        }
        Instant now = now();
        StringBuilder sql = new StringBuilder("SELECT id, label, CASE WHEN state = 'open' AND expires_at <= ?"
                + " THEN 'expired' ELSE state END AS shown_state, created_at, created_by_name, expires_at,"
                + " cancelled_at, cancelled_by_name, used_at, device_id FROM app.enrollment_token WHERE true");
        List<Object> values = new ArrayList<>();
        values.add(now);
        if (state != null) {
            switch (state) {
                case "open" -> {
                    sql.append(" AND state = 'open' AND expires_at > ?");
                    values.add(now);
                }
                case "expired" -> {
                    sql.append(" AND state = 'open' AND expires_at <= ?");
                    values.add(now);
                }
                default -> {
                    sql.append(" AND state = ?");
                    values.add(state);
                }
            }
        }
        if (cursor != null) {
            Object[] position = cursor(cursor);
            sql.append(" AND (created_at, id) < (?, ?)");
            values.add(position[0]);
            values.add(position[1]);
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ?");
        values.add(size + 1);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            List<Row> rows = s.query(sql.toString(), values.toArray());
            List<Listed> items = new ArrayList<>();
            for (Row r : rows.subList(0, Math.min(size, rows.size()))) {
                items.add(new Listed(r.getUuid("id"), r.getString("label"), r.getString("shown_state"),
                        r.getInstant("created_at"), r.getString("created_by_name"), r.getInstant("expires_at"),
                        r.getInstant("cancelled_at"), r.getString("cancelled_by_name"), r.getInstant("used_at"),
                        r.getUuid("device_id")));
            }
            String next = null;
            if (rows.size() > size) {
                Listed last = items.get(items.size() - 1);
                next = encode(ChronoUnit.MICROS.between(Instant.EPOCH, last.createdAt()) + "|" + last.id());
            }
            return new Page(List.copyOf(items), next);
        });
    }

    // ---------------------------------------------------------------- changes

    /** Creates {@code count} tokens; {@code label} null or blank means none. */
    public Result create(ConsolePrincipal admin, Integer count, String label, String requestId, String address) {
        OrganizationId organization = organization(admin);
        if (count == null || count < 1 || count > MAX_COUNT) {
            throw new EnrollmentInvalid("count");
        }
        String checkedLabel = label(label);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        Instant expires = now.plus(LIFETIME);
        List<String> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            values.add(TokenSecrets.newValue());
        }
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            // Serializes creations of this organization, so that the limit of open tokens holds (lock order: data
            // rows first; the audit chain comes after).
            s.queryOne("SELECT id FROM app.organization WHERE id = ? FOR NO KEY UPDATE", organization);
            long open = s.queryOne("SELECT count(*) AS open FROM app.enrollment_token WHERE state = 'open'"
                    + " AND expires_at > ?", now).map(r -> r.getLong("open")).orElse(0L);
            if (open + count > MAX_OPEN) {
                return new Result.TooManyOpen(open);
            }
            List<Created> made = new ArrayList<>(count);
            for (String value : values) {
                UUID id = UUID.randomUUID();
                s.update("INSERT INTO app.enrollment_token (organization_id, id, token_hash, label, state, created_at,"
                        + " created_by, created_by_name, expires_at) VALUES (?, ?, ?, ?, 'open', ?, ?, ?, ?)",
                        organization, id, TokenSecrets.hash(value), checkedLabel, now, admin.actor(),
                        actorName(admin), expires);
                TreeMap<String, String> details = new TreeMap<>();
                details.put("expires_at", expires.toString());
                details.put("created_together", Integer.toString(count));
                // The value is shown once, in the answer to this request; the record never contains it.
                details.put("shown_once", "true");
                if (checkedLabel != null) {
                    details.put("label", checkedLabel);
                }
                record(s, admin, requestId, address, "enrollment.token_created", id, checkedLabel, details);
                made.add(new Created(id, value, checkedLabel, expires));
            }
            return new Result.Made(List.copyOf(made));
        });
    }

    public Result cancel(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT state, label, expires_at FROM app.enrollment_token WHERE id = ?"
                    + " FOR UPDATE", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            Row r = found.get();
            switch (r.getString("state")) {
                case "used" -> {
                    return new Result.StateConflict("used");
                }
                case "cancelled" -> {
                    return new Result.Cancelled(false);
                }
                default -> {
                    boolean expired = !r.getInstant("expires_at").isAfter(now);
                    s.update("UPDATE app.enrollment_token SET state = 'cancelled', cancelled_at = ?,"
                            + " cancelled_by_name = ? WHERE id = ? AND state = 'open'", now, actorName(admin), id);
                    TreeMap<String, String> details = new TreeMap<>();
                    details.put("expired_before", Boolean.toString(expired));
                    record(s, admin, requestId, address, "enrollment.token_cancelled", id, r.getString("label"),
                            details);
                    return new Result.Cancelled(true);
                }
            }
        });
    }

    // ---------------------------------------------------------------- helpers

    static String label(String label) {
        if (label == null) {
            return null;
        }
        String trimmed = label.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_LABEL || !trimmed.equals(trimmed.trim()) || trimmed.chars().anyMatch(
                Character::isISOControl)) {
            throw new EnrollmentInvalid("label");
        }
        return trimmed;
    }

    /** Creation time (microseconds since the epoch) and identity of a cursor. */
    static Object[] cursor(String cursor) {
        if (!CURSOR.matcher(cursor).matches()) {
            throw new EnrollmentInvalid("cursor");
        }
        try {
            String plain = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int bar = plain.indexOf('|');
            if (bar < 1) {
                throw new EnrollmentInvalid("cursor");
            }
            Instant created = Instant.EPOCH.plus(Long.parseLong(plain.substring(0, bar)), ChronoUnit.MICROS);
            return new Object[] {created, UUID.fromString(plain.substring(bar + 1))};
        } catch (IllegalArgumentException | ArithmeticException e) {
            throw new EnrollmentInvalid("cursor");
        }
    }

    static String encode(String plain) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID token, String label, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "enrollment_token", token,
                label == null ? "Enrollment token" : label, details));
    }

    private static String actorName(ConsolePrincipal admin) {
        String name = admin.actorName() == null || admin.actorName().isBlank() ? "unknown" : admin.actorName();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains(PERMISSION)) {
            throw new IllegalStateException("enrollment tokens: not a user with " + PERMISSION);
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
