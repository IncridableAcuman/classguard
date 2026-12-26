package uz.classguard.platform.internal.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The state of the database backup for the Platform Operator (map section 16, D-216). The program
 * {@code classguard-backup} writes a state file (no secret, no customer data). This class reads that file and
 * works out the warnings:
 * <ul>
 * <li>{@code not_configured}: {@code classguard.backup.state-file} is not set (allowed only on a developer
 * computer).</li>
 * <li>{@code state_missing}: the file cannot be read.</li>
 * <li>{@code base_missing}: no successful base backup in the last 26 hours. {@code base_failed}: the last run
 * failed.</li>
 * <li>{@code wal_stale}: the log was not written to the folder in the last 5 minutes (D-22). {@code wal_error}: the
 * stream reports an error.</li>
 * <li>{@code verify_failed} or {@code verify_missing}: the daily check found a problem or did not run in 26
 * hours.</li>
 * <li>{@code config_missing}: no successful configuration backup in 26 hours (16.8).</li>
 * <li>{@code restore_test_failed} or {@code restore_test_missing}: the last test failed, or none passed in 35 days
 * (D-217).</li>
 * <li>{@code space_low}: less than 10 % of the backup folder is free.</li>
 * </ul>
 * The file is read on each request; it is small (a few kilobytes) and bounded here.
 */
public final class BackupState {

    static final Duration DAILY = Duration.ofHours(26);
    static final Duration WAL = Duration.ofMinutes(5);
    static final Duration TEST = Duration.ofDays(35);
    static final long MAX_FILE = 256 * 1024;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Path file;
    private final Clock clock;

    public BackupState(Path file, Clock clock) {
        this.file = file;
        this.clock = clock;
    }

    /** The answer of {@code GET /api/v1/platform/backup}. */
    public Map<String, Object> read() {
        Map<String, Object> out = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        out.put("configured", file != null);
        if (file == null) {
            warnings.add("not_configured");
            out.put("warnings", warnings);
            return out;
        }
        JsonNode s;
        try {
            if (Files.size(file) > MAX_FILE) {
                throw new IOException("too large");
            }
            s = JSON.readTree(Files.readAllBytes(file));
        } catch (IOException | RuntimeException e) {
            warnings.add("state_missing");
            out.put("warnings", warnings);
            return out;
        }
        Instant now = clock.instant();
        out.put("updatedAt", time(s, "updatedAt"));
        out.put("repository", text(s.path("repository")));
        out.put("retentionDays", s.path("retentionDays").isInt() ? s.path("retentionDays").asInt() : null);
        out.put("baseCount", s.path("baseCount").asInt(0));
        out.put("oldestPoint", time(s, "oldestPoint"));
        out.put("lastBase", step(s.path("lastGoodBase")));
        out.put("baseRun", step(s.path("base")));
        out.put("wal", step(s.path("wal")));
        out.put("walError", step(s.path("walError")));
        out.put("verify", step(s.path("verify")));
        out.put("config", step(s.path("config")));
        out.put("restoreTest", step(s.path("restoreTest")));
        long free = s.path("freeBytes").asLong(0);
        long total = s.path("totalBytes").asLong(0);
        out.put("freeBytes", total > 0 ? free : null);
        out.put("totalBytes", total > 0 ? total : null);

        if (!okWithin(s.path("lastGoodBase"), now, DAILY)) {
            warnings.add("base_missing");
        }
        if (failed(s.path("base"))) {
            warnings.add("base_failed");
        }
        if (!within(s.path("wal"), now, WAL)) {
            warnings.add("wal_stale");
        }
        if (s.path("walError").isObject()) {
            warnings.add("wal_error");
        }
        if (failed(s.path("verify"))) {
            warnings.add("verify_failed");
        } else if (!okWithin(s.path("verify"), now, DAILY)) {
            warnings.add("verify_missing");
        }
        if (!okWithin(s.path("config"), now, DAILY)) {
            warnings.add("config_missing");
        }
        if (failed(s.path("restoreTest"))) {
            warnings.add("restore_test_failed");
        } else if (!okWithin(s.path("restoreTest"), now, TEST)) {
            warnings.add("restore_test_missing");
        }
        if (total > 0 && free * 10 < total) {
            warnings.add("space_low");
        }
        out.put("warnings", warnings);
        return out;
    }

    private static Map<String, Object> step(JsonNode n) {
        if (!n.isObject()) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("at", time(n, "at"));
        m.put("ok", n.path("ok").asBoolean(false));
        m.put("message", text(n.path("message")));
        m.put("name", text(n.path("name")));
        m.put("bytes", n.path("bytes").isNumber() ? n.path("bytes").asLong() : null);
        m.put("seconds", n.path("seconds").isNumber() ? Math.round(n.path("seconds").asDouble()) : null);
        return m;
    }

    private static boolean failed(JsonNode n) {
        return n.isObject() && !n.path("ok").asBoolean(false);
    }

    private static boolean okWithin(JsonNode n, Instant now, Duration age) {
        return n.isObject() && n.path("ok").asBoolean(false) && within(n, now, age);
    }

    private static boolean within(JsonNode n, Instant now, Duration age) {
        Instant at = instant(n.path("at"));
        return at != null && !at.isBefore(now.minus(age));
    }

    private static String time(JsonNode n, String field) {
        Instant at = instant(n.path(field));
        return at == null ? null : at.toString();
    }

    private static Instant instant(JsonNode n) {
        if (!n.isString()) {
            return null;
        }
        try {
            return Instant.parse(n.asString());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Text from the file, cut to 500 characters and without control characters. */
    private static String text(JsonNode n) {
        if (!n.isString()) {
            return null;
        }
        String v = n.asString().replaceAll("\\p{Cntrl}", " ").strip();
        return v.isEmpty() ? null : v.length() > 500 ? v.substring(0, 500) : v;
    }
}
