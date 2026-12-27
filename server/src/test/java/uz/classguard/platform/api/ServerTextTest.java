package uz.classguard.platform.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** D-236 (map 20.16): every text the server writes for people has an Uzbek and a Russian translation. */
class ServerTextTest {

    private static final Pattern CALL = Pattern.compile("ServerText\\.(of|key)\\(");
    private static final Pattern LITERAL = Pattern.compile("\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*(\\+)?");

    /**
     * The literal texts given to ServerText.of(language, "..." + "...") and ServerText.key("..." + "..."), joined as
     * the compiler joins them.
     */
    static List<String> usedTexts() throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file);
                Matcher call = CALL.matcher(source);
                while (call.find()) {
                    boolean key = "key".equals(call.group(1));
                    int i = key ? call.end() - 1 : call.end();
                    int depth = 0;
                    while (!key && i < source.length() && !(depth == 0 && source.charAt(i) == ',')) {
                        char c = source.charAt(i);
                        depth += c == '(' ? 1 : c == ')' ? -1 : 0;
                        if (depth < 0) {
                            break;
                        }
                        i++;
                    }
                    if (depth < 0 || i >= source.length()) {
                        continue;
                    }
                    StringBuilder text = new StringBuilder();
                    Matcher literal = LITERAL.matcher(source).region(i + 1, source.length());
                    boolean any = false;
                    while (literal.lookingAt()) {
                        any = true;
                        text.append(unescape(literal.group(1)));
                        if (literal.group(2) == null) {
                            break;
                        }
                        literal.region(literal.end(), source.length());
                    }
                    if (any) {
                        found.add(text.toString());
                    }
                }
            }
        }
        return found;
    }

    private static String unescape(String s) {
        return s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    @Test
    void everyTextHasUzbekAndRussian() throws IOException {
        List<String> used = usedTexts();
        assertThat(used).contains("ClassGuard: test e-mail", "the system disk is almost full",
                "Nobody acknowledged these alerts for {minutes} minutes:", "Devices", "generated {time}",
                "Every computer with its state, connection, room, hardware, free disk space and open alerts.",
                "Failed and unusual sign-ins, refused access, suspected copies, revoked devices and account resets.");
        TreeSet<String> missing = new TreeSet<>();
        for (String text : used) {
            if (!ServerText.translated(text)) {
                missing.add(text);
            }
        }
        assertThat(missing).isEmpty();
    }

    @Test
    void translationsKeepThePlaceholders() {
        Pattern placeholder = Pattern.compile("\\{\\w+}");
        for (String language : List.of("uz", "ru")) {
            ServerText.translations(language).forEach((english, translated) -> {
                for (String form : translated.split("\\|")) {
                    assertThat(new TreeSet<>(placeholder.matcher(form).results().map(m -> m.group()).toList()))
                            .as(language + ": " + english)
                            .isEqualTo(new TreeSet<>(placeholder.matcher(english).results().map(m -> m.group())
                                    .toList()));
                }
            });
        }
    }

    @Test
    void writesInTheLanguageFillsValuesAndChoosesRussianForms() {
        assertThat(ServerText.of("en", "Rows: {count}", Map.of("count", 3))).isEqualTo("Rows: 3");
        assertThat(ServerText.of("uz", "Rows: {count}", Map.of("count", 3))).isEqualTo("Qatorlar: 3");
        assertThat(ServerText.of("ru", "ClassGuard: {count} new alerts", Map.of("count", 1)))
                .isEqualTo("ClassGuard: 1 новое оповещение");
        assertThat(ServerText.of("ru", "ClassGuard: {count} new alerts", Map.of("count", 3)))
                .isEqualTo("ClassGuard: 3 новых оповещения");
        assertThat(ServerText.of("ru", "ClassGuard: {count} new alerts", Map.of("count", 12)))
                .isEqualTo("ClassGuard: 12 новых оповещений");
        assertThat(ServerText.of("uz", "a text without translation")).isEqualTo("a text without translation");
    }
}
