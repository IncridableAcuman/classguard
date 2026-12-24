package uz.classguard.platform.internal.storage;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Refuses module SQL that could change the context or the transaction (§B8.1, §C7). It is a second line
 * only: the rights of the application account are the real limit.
 */
final class SqlTextCheck {

    /** Statements that control the transaction or the session. */
    private static final Pattern REFUSED_START = Pattern.compile(
            "^(set|reset|begin|start|commit|end|rollback|abort|savepoint|release|discard|do|call|copy|listen"
                    + "|unlisten|notify|prepare|execute|deallocate|load|vacuum|analyze|checkpoint|cluster|reindex"
                    + "|grant|revoke|create|alter|drop|truncate|comment|security|import)\\b");

    /** Words refused anywhere: functions and settings that change the context or the role. */
    private static final List<String> REFUSED_ANYWHERE = List.of("set_config", "row_security",
            "session_authorization", "set role", "set session", "set local", "pg_advisory", "dblink",
            "lo_import", "lo_export", "pg_read_file", "pg_read_binary_file", "pg_ls_dir");

    private SqlTextCheck() {
    }

    static void check(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("empty SQL");
        }
        String text = sql.strip().toLowerCase(Locale.ROOT);
        if (text.contains(";")) {
            throw new IllegalArgumentException("refused SQL: one statement per call, no ';'");
        }
        if (text.contains("--") || text.contains("/*")) {
            throw new IllegalArgumentException("refused SQL: no comments");
        }
        if (text.contains("u&") || text.contains("$")) {
            throw new IllegalArgumentException("refused SQL: no escaped or dollar-quoted text");
        }
        String normalized = text.replaceAll("\\s+", " ").replace("\"", "");
        if (REFUSED_START.matcher(normalized).find()) {
            throw new IllegalArgumentException("refused SQL: statement kind not allowed for modules");
        }
        for (String word : REFUSED_ANYWHERE) {
            if (normalized.contains(word)) {
                throw new IllegalArgumentException("refused SQL: '" + word + "' not allowed for modules");
            }
        }
    }
}
