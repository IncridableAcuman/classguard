package uz.classguard.identity.internal.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.OrganizationDirectory;
import uz.classguard.organization.api.OrganizationDirectory.OrganizationSummary;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.TokenAuthentication;

/**
 * API tokens of an organization (map 19.1, 19.9, D-227). A token is made by a user with {@code user.manage} and the
 * whole organization after a recent verification; it holds some of the reading permissions {@link #PERMISSIONS} that
 * the maker holds, reaches the whole organization, reads only, and ends at its expiry (1 to 366 days, 90 by default)
 * or when it is revoked. The value ({@code cg_} and 43 random Base64url characters) is answered once; only its SHA-256
 * is stored. Creating and revoking are audited; use only moves {@code last_used_at}, at most once a minute.
 */
public final class ApiTokens implements TokenAuthentication {

    public static final List<String> PERMISSIONS = List.of("device.read", "policy.read", "audit.read", "data.export");
    public static final int MAX_ACTIVE = 20;
    static final int DEFAULT_DAYS = 90;
    static final int MAX_DAYS = 366;
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Token(UUID id, String name, String prefix, List<String> permissions, Instant createdAt,
            String createdByName, Instant expiresAt, Instant lastUsedAt, Instant revokedAt, String revokedByName) {
    }

    public sealed interface Result {
        /** The new token; {@code value} is shown once. */
        record Created(Token token, String value) implements Result {
            @Override
            public String toString() {
                return "Created[" + token.id() + "]";
            }
        }

        record Revoked() implements Result {
        }

        record NotFound() implements Result {
        }

        record TooMany() implements Result {
        }

        record Invalid(String field) implements Result {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final OrganizationDirectory organizations;
    private final Clock clock;

    public ApiTokens(Storage storage, AuditLog audit, AuditStorageState storageState,
            OrganizationDirectory organizations, Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.organizations = organizations;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- the check of a request

    @Override
    public Optional<ConsolePrincipal> authenticateToken(String value) {
        if (value == null || !value.matches("cg_[A-Za-z0-9_-]{43}")) {
            return Optional.empty();
        }
        String hash = hash(value);
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY,
                s -> s.queryOne("SELECT * FROM lookup.api_token(?)", hash));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OrganizationId organization = new OrganizationId(found.get().getUuid("organization_id"));
        UUID id = found.get().getUuid("token_id");
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> token = s.queryOne("SELECT name, array_to_string(permissions, ',') AS permissions,"
                    + " expires_at, last_used_at FROM app.api_token WHERE id = ? AND revoked_at IS NULL"
                    + " AND expires_at > ?", id, now);
            if (token.isEmpty() || !organizations.current(s).map(OrganizationSummary::active).orElse(false)) {
                return Optional.<ConsolePrincipal>empty();
            }
            Row r = token.get();
            Instant lastUsed = r.getInstant("last_used_at");
            if (lastUsed == null || lastUsed.isBefore(now.minusSeconds(60))) {
                s.update("UPDATE app.api_token SET last_used_at = greatest(?, created_at) WHERE id = ?", now, id);
            }
            return Optional.of(new ConsolePrincipal(organization, id, "API token " + r.getString("name"), id,
                    Set.copyOf(split(r.getString("permissions"))), r.getInstant("expires_at"), null,
                    AccessScope.ORGANIZATION, false));
        });
    }

    // ---------------------------------------------------------------- management

    public List<Token> list(ConsolePrincipal admin) {
        OrganizationId organization = organization(admin);
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.query("SELECT id, name, prefix,"
                + " array_to_string(permissions, ',') AS permissions, created_at, created_by_name, expires_at,"
                + " last_used_at, revoked_at, revoked_by_name FROM app.api_token ORDER BY created_at DESC, id LIMIT 200")
                .stream().map(ApiTokens::token).toList());
    }

    public Result create(ConsolePrincipal admin, String name, List<String> permissions, Integer days,
            String requestId, String address) {
        OrganizationId organization = organization(admin);
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > 100 || trimmed.chars().anyMatch(Character::isISOControl)) {
            return new Result.Invalid("name");
        }
        if (permissions == null || permissions.isEmpty()
                || !permissions.stream().allMatch(p -> PERMISSIONS.contains(p) && admin.permissions().contains(p))) {
            return new Result.Invalid("permissions");
        }
        int lifetime = days == null ? DEFAULT_DAYS : days;
        if (lifetime < 1 || lifetime > MAX_DAYS) {
            return new Result.Invalid("days");
        }
        List<String> codes = PERMISSIONS.stream().filter(permissions::contains).toList();
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String value = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Arrays.fill(bytes, (byte) 0);
        UUID id = UUID.randomUUID();
        String by = cut(admin.actorName());
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            int active = s.queryOne("SELECT count(*) AS n FROM app.api_token WHERE revoked_at IS NULL"
                    + " AND expires_at > ?", now).map(r -> r.getInteger("n")).orElse(0);
            if (active >= MAX_ACTIVE) {
                return new Result.TooMany();
            }
            Instant expires = now.plus(Duration.ofDays(lifetime));
            s.update("INSERT INTO app.api_token (organization_id, id, name, prefix, token_hash, permissions,"
                    + " created_by, created_by_name, created_at, expires_at) VALUES (?, ?, ?, ?, ?,"
                    + " string_to_array(?, ','), ?, ?, ?, ?)", organization, id, trimmed, value.substring(0, 9),
                    hash(value), String.join(",", codes), admin.actor(), by, now, expires);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("permissions", String.join(",", codes));
            details.put("days", Integer.toString(lifetime));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                    admin.actorName(), address, "token.created", AuditResult.SUCCESS, "api_token", id, trimmed,
                    details));
            return new Result.Created(new Token(id, trimmed, value.substring(0, 9), codes, now, by, expires, null,
                    null, null), value);
        });
    }

    public Result revoke(ConsolePrincipal admin, UUID id, String requestId, String address) {
        OrganizationId organization = organization(admin);
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = s.queryOne("SELECT name, revoked_at FROM app.api_token WHERE id = ?", id);
            if (found.isEmpty()) {
                return new Result.NotFound();
            }
            if (found.get().getInstant("revoked_at") != null) {
                return new Result.Revoked();
            }
            s.update("UPDATE app.api_token SET revoked_at = greatest(?, created_at), revoked_by_name = ? WHERE id = ?",
                    now, cut(admin.actorName()), id);
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(),
                    admin.actorName(), address, "token.revoked", AuditResult.SUCCESS, "api_token", id,
                    found.get().getString("name"), new TreeMap<>()));
            return new Result.Revoked();
        });
    }

    // ---------------------------------------------------------------- helpers

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static Token token(Row r) {
        return new Token(r.getUuid("id"), r.getString("name"), r.getString("prefix"), split(r.getString("permissions")),
                r.getInstant("created_at"), r.getString("created_by_name"), r.getInstant("expires_at"),
                r.getInstant("last_used_at"), r.getInstant("revoked_at"), r.getString("revoked_by_name"));
    }

    private static List<String> split(String text) {
        return text == null || text.isEmpty() ? List.of() : List.of(text.split(","));
    }

    private static String cut(String name) {
        String n = name == null || name.isBlank() ? "unknown" : name;
        return n.length() > 200 ? n.substring(0, 200) : n;
    }

    private static OrganizationId organization(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("user.manage")) {
            throw new IllegalStateException("api tokens: not a user with user.manage");
        }
        return p.organization();
    }
}
