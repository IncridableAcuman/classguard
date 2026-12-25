package uz.classguard.platform.internal.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.json.JsonParserFactory;

/** The formatter writes permitted fields only and never the message of an exception (part 6, AT-071 part). */
class ClassGuardLogFormatterTest {

    private static final String SECRET = "fake-secret-0123456789";

    private static LoggingEvent event(String message, Throwable failure) {
        LoggerContext context = new LoggerContext();
        LoggingEvent event = new LoggingEvent("x", context.getLogger("uz.classguard.Test"), Level.WARN, message,
                failure, null);
        event.setMDCPropertyMap(Map.of(RequestContext.REQUEST, "r-1", "password", SECRET, "user", "someone"));
        event.addKeyValuePair(new KeyValuePair("route", "/health"));
        event.addKeyValuePair(new KeyValuePair("status", 503));
        event.addKeyValuePair(new KeyValuePair("token", SECRET));
        return event;
    }

    @Test
    void writesOneJsonObjectWithPermittedFieldsOnly() {
        String line = new ClassGuardLogFormatter().format(event("request", null));
        assertThat(line).endsWith("\n").doesNotContain(SECRET).doesNotContain("someone");
        Map<String, Object> fields = JsonParserFactory.getJsonParser().parseMap(line);
        assertThat(fields.keySet()).containsExactly("time", "level", "logger", "thread", "message", "request",
                "route", "status");
        assertThat(fields).containsEntry("request", "r-1").containsEntry("route", "/health")
                .containsEntry("level", "WARN").containsEntry("message", "request");
        assertThat(((Number) fields.get("status")).intValue()).isEqualTo(503);
    }

    @Test
    void writesExceptionClassesAndFramesButNoMessages() {
        Exception failure = new IllegalStateException("wrapper " + SECRET,
                new SQLException("ERROR: value " + SECRET + " violates", "23505"));
        String line = new ClassGuardLogFormatter().format(event("storage call failed", failure));
        assertThat(line).doesNotContain(SECRET).doesNotContain("violates").doesNotContain("23505");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> error = (List<Map<String, Object>>) JsonParserFactory.getJsonParser()
                .parseMap(line).get("error");
        assertThat(error).extracting(e -> e.get("type"))
                .containsExactly("java.lang.IllegalStateException", "java.sql.SQLException");
        assertThat((List<?>) error.getFirst().get("frames")).isNotEmpty()
                .allSatisfy(frame -> assertThat(frame.toString()).contains("("));
    }

    @Test
    void escapesLineBreaksSoOneEventStaysOneLine() {
        String line = new ClassGuardLogFormatter().format(event("first\nsecond\r\n{\"forged\":true}", null));
        assertThat(line.strip()).doesNotContain("\n").doesNotContain("\r");
        assertThat(JsonParserFactory.getJsonParser().parseMap(line)).doesNotContainKey("forged");
    }
}
