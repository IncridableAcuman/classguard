package uz.classguard.platform.internal.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;

/**
 * One JSON object per log line (M1 part 6; NFR-OBS-001, OBSERVABILITY_AND_OPERATIONS §2). The filter for secrets is
 * a list of <b>permitted</b> fields, not a list of forbidden words: time, level, logger, thread, message, the
 * request number and organization number of the mapped context, the permitted key-value pairs of a request line,
 * and for a failure the exception classes and stack frames <b>without their messages</b> (a message of a driver or
 * library can hold a value). Any other mapped-context key or key-value pair is dropped. Messages are written by
 * the code, which never puts a secret into a message (D-105, AT-071).
 * <p>
 * Configured with {@code logging.structured.format.console} in application.properties.
 */
public class ClassGuardLogFormatter implements StructuredLogFormatter<ILoggingEvent> {

    /** Keys of the mapped diagnostic context that may appear. */
    static final Set<String> CONTEXT_KEYS = Set.of(RequestContext.REQUEST, RequestContext.ORGANIZATION);
    /** Keys of key-value pairs that may appear (request lines). */
    static final Set<String> PAIR_KEYS = Set.of("method", "route", "status", "duration_ms");
    /** At most this many stack frames per exception. */
    static final int FRAMES = 40;

    private final JsonWriter<Map<String, Object>> writer = JsonWriter.standard();

    @Override
    public String format(ILoggingEvent event) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("time", Instant.ofEpochMilli(event.getTimeStamp()).toString());
        line.put("level", event.getLevel().toString());
        line.put("logger", event.getLoggerName());
        line.put("thread", event.getThreadName());
        line.put("message", event.getFormattedMessage());
        Map<String, String> context = event.getMDCPropertyMap();
        if (context != null) {
            for (String key : CONTEXT_KEYS) {
                String value = context.get(key);
                if (value != null) {
                    line.put(key, value);
                }
            }
        }
        List<KeyValuePair> pairs = event.getKeyValuePairs();
        if (pairs != null) {
            for (KeyValuePair pair : pairs) {
                if (PAIR_KEYS.contains(pair.key)) {
                    line.put(pair.key, pair.value instanceof Number ? pair.value : String.valueOf(pair.value));
                }
            }
        }
        IThrowableProxy failure = event.getThrowableProxy();
        if (failure != null) {
            line.put("error", error(failure));
        }
        return writer.writeToString(line) + "\n";
    }

    private static List<Map<String, Object>> error(IThrowableProxy failure) {
        List<Map<String, Object>> chain = new ArrayList<>();
        for (IThrowableProxy t = failure; t != null && chain.size() < 10; t = t.getCause()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("type", t.getClassName());
            List<String> frames = new ArrayList<>();
            StackTraceElementProxy[] trace = t.getStackTraceElementProxyArray();
            for (int i = 0; trace != null && i < trace.length && i < FRAMES; i++) {
                frames.add(trace[i].getStackTraceElement().toString());
            }
            entry.put("frames", frames);
            chain.add(entry);
        }
        return chain;
    }
}
