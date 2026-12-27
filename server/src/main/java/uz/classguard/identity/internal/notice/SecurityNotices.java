package uz.classguard.identity.internal.notice;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Security notices inside the console (D-182): stored per user, listed with an unread count, and marked read by the
 * user. A notice never holds a secret, code or token, and it is never the only record of an event (the audit record
 * stays). Operators have no notices; their events are in the platform log.
 */
public final class SecurityNotices {

    /** Kinds written by the server. */
    public static final String UNUSUAL_SIGN_IN = "unusual_sign_in";
    public static final String PASSWORD_CHANGED = "password_changed";
    public static final String FACTOR_RESET = "factor_reset";
    public static final String RECOVERY_CODE_USED = "recovery_code_used";
    public static final String SESSIONS_ENDED = "sessions_ended";
    /** FR-IAM-009/4: a second reset waits 24 hours; to the user and every active owner. */
    public static final String RESET_WAITING = "reset_waiting";
    public static final String RESET_STOPPED = "reset_stopped";
    /** FR-IAM-006 (D-247): an access recovery by the Platform Operator; to every active user of the organization. */
    public static final String ACCESS_RECOVERY_STARTED = "access_recovery_started";
    public static final String ACCESS_RECOVERY_STOPPED = "access_recovery_stopped";
    public static final String ACCESS_RECOVERY_COMPLETED = "access_recovery_completed";

    /** The kinds that are also e-mailed (D-244). */
    static final java.util.Set<String> EMAILED = java.util.Set.of(UNUSUAL_SIGN_IN, PASSWORD_CHANGED, FACTOR_RESET,
            RECOVERY_CODE_USED, SESSIONS_ENDED, RESET_WAITING, RESET_STOPPED, ACCESS_RECOVERY_STARTED,
            ACCESS_RECOVERY_STOPPED, ACCESS_RECOVERY_COMPLETED);

    public record Notice(UUID id, String kind, Map<String, Object> details, Instant createdAt, Instant readAt) {
    }

    public record Listing(List<Notice> items, int unread) {
    }

    private static final tools.jackson.databind.json.JsonMapper READER =
            tools.jackson.databind.json.JsonMapper.builder().build();

    private final Storage storage;
    private final Clock clock;

    public SecurityNotices(Storage storage, Clock clock) {
        this.storage = storage;
        this.clock = clock;
    }

    /** Adds one notice per distinct user in the caller's transaction (organization context). */
    public static void add(StorageSession s, OrganizationId organization, Collection<UUID> users, String kind,
            Map<String, String> details, Instant now) {
        String json = json(details);
        // D-244: notices of a security kind are also e-mailed (SecurityNoticeMail); others (alert escalation) are not.
        String email = EMAILED.contains(kind) ? "pending" : "none";
        for (UUID user : new LinkedHashSet<>(users)) {
            s.update("INSERT INTO app.user_notice (organization_id, id, user_id, kind, details, created_at,"
                    + " email_state) VALUES (?, ?, ?, ?, ?::jsonb, ?, ?)", organization, UUID.randomUUID(), user, kind,
                    json, now, email);
        }
    }

    /** The active owners of the organization (D-183: they are told of an unusual sign-in). */
    public static List<UUID> activeOwners(StorageSession s) {
        List<UUID> owners = new ArrayList<>();
        for (Row r : s.query("SELECT id FROM app.user_account WHERE role = 'owner' AND state = 'active'")) {
            owners.add(r.getUuid("id"));
        }
        return owners;
    }

    public Listing list(ConsolePrincipal principal, int limit) {
        if (principal.organization() == null) {
            return new Listing(List.of(), 0);
        }
        return storage.inOrganization(principal.organization(), Access.READ_ONLY, s -> {
            List<Notice> items = new ArrayList<>();
            for (Row r : s.query("SELECT id, kind, details::text AS details, created_at, read_at FROM app.user_notice"
                    + " WHERE user_id = ? ORDER BY created_at DESC, id LIMIT ?", principal.actor(), limit)) {
                items.add(new Notice(r.getUuid("id"), r.getString("kind"), parse(r.getString("details")),
                        r.getInstant("created_at"), r.getInstant("read_at")));
            }
            int unread = s.queryOne("SELECT count(*) AS n FROM app.user_notice WHERE user_id = ? AND read_at IS NULL",
                    principal.actor()).map(r -> r.getInteger("n")).orElse(0);
            return new Listing(items, unread);
        });
    }

    /** Marks the given notices (or all, when ids is empty) of the own account read; answers how many changed. */
    public int markRead(ConsolePrincipal principal, List<UUID> ids) {
        if (principal.organization() == null) {
            return 0;
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return storage.inOrganization(principal.organization(), Access.READ_WRITE, s -> {
            if (ids.isEmpty()) {
                return s.update("UPDATE app.user_notice SET read_at = greatest(?, created_at) WHERE user_id = ?"
                        + " AND read_at IS NULL", now, principal.actor());
            }
            int changed = 0;
            for (UUID id : ids) {
                changed += s.update("UPDATE app.user_notice SET read_at = greatest(?, created_at) WHERE user_id = ?"
                        + " AND id = ? AND read_at IS NULL", now, principal.actor(), id);
            }
            return changed;
        });
    }

    /** Flat JSON object of short text values; the keys are fixed by the server, the values are escaped. */
    static String json(Map<String, String> details) {
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> e : new java.util.TreeMap<>(details).entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            out.append(quote(e.getKey())).append(':').append(e.getValue() == null ? "null" : quote(e.getValue()));
        }
        return out.append('}').toString();
    }

    private static String quote(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> parse(String json) {
        try {
            return READER.readValue(json, LinkedHashMap.class);
        } catch (tools.jackson.core.JacksonException e) {
            return Map.of();
        }
    }
}
