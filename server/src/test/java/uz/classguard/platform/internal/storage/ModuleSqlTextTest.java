package uz.classguard.platform.internal.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every SQL text a module hands to {@code StorageSession.query}, {@code queryOne} or {@code update} passes
 * {@link SqlTextCheck}, which refuses it only at run time. In c938dfb {@code UPDATE app.user_account SET role = ?}
 * hit the refused words "set role", and every change of a user's role failed against a real database while tests
 * with a fake storage passed.
 *
 * <p>The test reads the sources: the first argument of each call is rebuilt from its string literals (text blocks
 * included), every other part of the expression standing for one value. Statements built in a
 * {@code StringBuilder sql} are checked piece by piece: each literal appended to {@code sql}, after a
 * {@code SELECT}, so a refused word or character inside one piece is found (a word split over two pieces is not).
 * The storage package itself is left out: it sets the context with the words the check refuses.
 */
class ModuleSqlTextTest {

    private static final Path SOURCES = Path.of("src/main/java/uz/classguard");
    private static final Path STORAGE = SOURCES.resolve("platform/internal/storage");
    private static final Pattern CALL = Pattern.compile("\\.(query|queryOne|update)\\(");
    private static final Pattern APPEND = Pattern.compile("\\bsql\\.append\\(");
    private static final Pattern STATEMENT = Pattern.compile("^\\s*(select|insert|update|delete|with)\\b");

    /** One SQL text found in a source file, with where it starts. */
    private record Found(Path file, int line, String sql) {

        @Override
        public String toString() {
            return SOURCES.relativize(file) + ":" + line + ": " + sql.replaceAll("\\s+", " ").strip();
        }
    }

    @Test
    void everyModuleSqlTextPassesTheCheck() {
        List<Found> statements = new ArrayList<>();
        List<Found> pieces = new ArrayList<>();
        for (Path file : javaFiles()) {
            String source = read(file);
            statements.addAll(arguments(file, source, CALL).stream()
                    .filter(f -> STATEMENT.matcher(f.sql().toLowerCase(Locale.ROOT)).find()).toList());
            if (source.contains("StringBuilder sql")) {
                pieces.addAll(arguments(file, source, APPEND).stream()
                        .map(f -> new Found(f.file(), f.line(), "SELECT " + f.sql())).toList());
            }
        }
        // The reading must find the modules' statements, or the test would pass by finding none.
        assertThat(statements).as("statements found").hasSizeGreaterThan(300);
        assertThat(pieces).as("appended pieces found").hasSizeGreaterThan(20);

        List<String> refused = new ArrayList<>();
        for (Found f : statements) {
            refusal(f).ifPresent(refused::add);
        }
        for (Found f : pieces) {
            refusal(f).ifPresent(refused::add);
        }
        assertThat(refused).as("SQL texts SqlTextCheck refuses").isEmpty();
    }

    @Test
    void theReadingFindsARefusedText() {
        String source = """
                class X {
                    void change(StorageSession s) {
                        s.update("UPDATE app.user_account SET role = ?,"
                                + " state = ? WHERE id = ?", role, state, id);
                        s.query(\"""
                                SELECT id FROM app.room
                                 WHERE name = ?\""", name);
                        StringBuilder sql = new StringBuilder("SELECT id FROM app.device WHERE true");
                        sql.append(" AND name = ?; DROP TABLE app.device");
                    }
                }
                """;
        Path file = SOURCES.resolve("Example.java");
        List<Found> calls = arguments(file, source, CALL);
        assertThat(calls).extracting(Found::sql).containsExactly(
                "UPDATE app.user_account SET role = ?, state = ? WHERE id = ?",
                "SELECT id FROM app.room\n WHERE name = ?");
        assertThat(calls).extracting(Found::line).containsExactly(3, 5);
        assertThat(refusal(calls.get(0))).hasValueSatisfying(r -> assertThat(r).contains("'set role'"));
        assertThat(refusal(calls.get(1))).isEmpty();
        assertThat(arguments(file, source, APPEND)).singleElement()
                .satisfies(f -> assertThat(refusal(new Found(file, f.line(), "SELECT " + f.sql()))).isPresent());
        // A value inside the text stands as one identifier; a call without a literal is not a text of its own.
        assertThat(arguments(file, "s.query(\"SELECT * FROM \" + table + \" WHERE a = ?\", 1); s.update(sql.toString());",
                CALL)).extracting(Found::sql).containsExactly("SELECT * FROM  value  WHERE a = ?");
    }

    private static java.util.Optional<String> refusal(Found f) {
        try {
            SqlTextCheck.check(f.sql());
            return java.util.Optional.empty();
        } catch (IllegalArgumentException e) {
            return java.util.Optional.of(f + "  →  " + e.getMessage());
        }
    }

    private static List<Path> javaFiles() {
        try (Stream<Path> files = Files.walk(SOURCES)) {
            return files.filter(p -> p.toString().endsWith(".java")).filter(p -> !p.startsWith(STORAGE)).sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The first argument of every call the pattern finds, when it holds at least one string literal. */
    private static List<Found> arguments(Path file, String source, Pattern call) {
        List<Found> out = new ArrayList<>();
        Matcher m = call.matcher(source);
        while (m.find()) {
            if (inCommentOrString(source, m.start())) {
                continue;
            }
            String sql = firstArgument(source, m.end());
            if (sql != null) {
                out.add(new Found(file, line(source, m.start()), sql));
            }
        }
        return out;
    }

    /**
     * The text of the expression from {@code start} to the first comma or closing parenthesis at its own level:
     * literals as their value, each other part as {@code " value "}; null when there is no literal.
     */
    private static String firstArgument(String source, int start) {
        StringBuilder sql = new StringBuilder();
        boolean literal = false;
        boolean other = false;
        int depth = 0;
        int i = start;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (source.startsWith("\"\"\"", i)) {
                int end = source.indexOf("\"\"\"", i + 3);
                sql.append(textBlock(source.substring(i + 3, end)));
                literal = true;
                i = end + 3;
                continue;
            }
            if (c == '"') {
                int end = i + 1;
                StringBuilder value = new StringBuilder();
                while (source.charAt(end) != '"') {
                    if (source.charAt(end) == '\\') {
                        value.append(escape(source.charAt(end + 1)));
                        end += 2;
                    } else {
                        value.append(source.charAt(end++));
                    }
                }
                sql.append(value);
                literal = true;
                i = end + 1;
                continue;
            }
            if (c == '\'') {
                i = source.indexOf('\'', source.charAt(i + 1) == '\\' ? i + 3 : i + 2) + 1;
                other = true;
                continue;
            }
            if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}') {
                if (depth == 0) {
                    break;
                }
                depth--;
            } else if (c == ',' && depth == 0) {
                break;
            }
            if (depth == 0 && c == '+') {
                if (other) {
                    sql.append(" value ");
                    other = false;
                }
            } else if (!Character.isWhitespace(c)) {
                other = true;
            }
            i++;
            if (depth == 0 && literal && other && i < source.length()
                    && (source.charAt(i) == '"' || source.charAt(i) == ',' || source.charAt(i) == ')')) {
                // An expression part right before the next literal or the end: it stands for one value.
                if (source.charAt(i) == '"') {
                    sql.append(" value ");
                    other = false;
                }
            }
        }
        if (other && literal) {
            sql.append(" value ");
        }
        return literal ? sql.toString().replaceAll(" value \\s*$", " value ").stripTrailing()
                .replaceAll("^\\s*value\\s*$", "") : null;
    }

    /** A text block's value: incidental indentation removed, as the compiler does. */
    private static String textBlock(String body) {
        String text = body.startsWith("\n") ? body.substring(1) : body;
        return text.stripIndent().replace("\\\n", "").replace("\\\"", "\"").replace("\\n", "\n");
    }

    private static char escape(char c) {
        return switch (c) {
            case 'n' -> '\n';
            case 't' -> '\t';
            case 'r' -> '\r';
            default -> c;
        };
    }

    private static int line(String source, int index) {
        int line = 1;
        for (int i = 0; i < index; i++) {
            if (source.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    /** Whether the position lies in a comment or a string literal (so "x.update(" in a comment is no call). */
    private static boolean inCommentOrString(String source, int index) {
        int i = 0;
        while (i < index) {
            if (source.startsWith("//", i)) {
                int end = source.indexOf('\n', i);
                if (end < 0 || end > index) {
                    return true;
                }
                i = end;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                if (end < 0 || end + 2 > index) {
                    return true;
                }
                i = end + 2;
            } else if (source.startsWith("\"\"\"", i)) {
                int end = source.indexOf("\"\"\"", i + 3);
                if (end < 0 || end + 3 > index) {
                    return true;
                }
                i = end + 3;
            } else if (source.charAt(i) == '"') {
                int end = i + 1;
                while (end < source.length() && source.charAt(end) != '"') {
                    end += source.charAt(end) == '\\' ? 2 : 1;
                }
                if (end >= index) {
                    return true;
                }
                i = end + 1;
            } else if (source.charAt(i) == '\'') {
                i = source.indexOf('\'', source.charAt(i + 1) == '\\' ? i + 3 : i + 2) + 1;
            } else {
                i++;
            }
        }
        return false;
    }
}
