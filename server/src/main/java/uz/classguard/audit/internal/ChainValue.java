package uz.classguard.audit.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Map;
import java.util.SortedMap;
import java.util.UUID;
import uz.classguard.audit.api.AuditRecord;

/**
 * Chain value of FR-AUD-002, version 1. {@code value = hex(SHA-256(previous + "\n" + canonical))}, where
 * {@code canonical} is the first line {@code classguard-audit-v1} followed by one line per field in this fixed order:
 * scope ({@code organization:<id>} or {@code platform}), position, id, stored_at (UTC, microseconds), request_id,
 * actor_kind, actor_id, actor_name, network_address, action, result, target_kind, target_id, target_name, details.
 * Each field is written as {@code ~} when empty, otherwise as its length in characters, {@code :}, and its text, so
 * no value can imitate a field boundary. Details are a JSON object with keys in ascending order. The daily check
 * (part 8 or later) computes the same value from the stored columns.
 */
final class ChainValue {

    /** Value before the first record of every chain. */
    static final String GENESIS = "0".repeat(64);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS'Z'")
            .withZone(java.time.ZoneOffset.UTC);

    private ChainValue() {
    }

    /** The time as stored: PostgreSQL keeps microseconds. */
    static Instant storedTime(Instant now) {
        return now.truncatedTo(ChronoUnit.MICROS);
    }

    static String of(String previous, String scope, long position, UUID id, Instant storedAt, AuditRecord r) {
        StringBuilder canonical = new StringBuilder("classguard-audit-v1");
        field(canonical, scope);
        field(canonical, Long.toString(position));
        field(canonical, id.toString());
        field(canonical, TIME.format(storedAt));
        field(canonical, r.requestId());
        field(canonical, r.actorCode());
        field(canonical, r.actorId() == null ? null : r.actorId().toString());
        field(canonical, r.actorName());
        field(canonical, r.networkAddress());
        field(canonical, r.action());
        field(canonical, r.resultCode());
        field(canonical, r.targetKind());
        field(canonical, r.targetId() == null ? null : r.targetId().toString());
        field(canonical, r.targetName());
        field(canonical, json(r.details()));
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] digest = sha.digest((previous + "\n" + canonical).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static void field(StringBuilder canonical, String value) {
        canonical.append('\n');
        if (value == null) {
            canonical.append('~');
        } else {
            canonical.append(value.length()).append(':').append(value);
        }
    }

    /** JSON object with keys in ascending order; only strings. */
    static String json(SortedMap<String, String> details) {
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : details.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            string(out, entry.getKey());
            out.append(':');
            string(out, entry.getValue());
        }
        return out.append('}').toString();
    }

    private static void string(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}
