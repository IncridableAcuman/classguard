package uz.classguard.platform.internal.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import uz.classguard.platform.api.ServerLog;

/**
 * Map 18.9 (D-266): a Logback appender that keeps the newest {@link ServerLog#CAPACITY} lines of this process in
 * memory, each formatted by {@link ClassGuardLogFormatter}, so the console shows exactly the permitted fields of the
 * host log and nothing more. A line longer than {@link #MAX_LINE} characters is cut (long stack traces). It never logs
 * itself.
 */
public final class RecentLogLines extends AppenderBase<ILoggingEvent> implements ServerLog {

    static final int MAX_LINE = 16_000;

    private final ClassGuardLogFormatter formatter = new ClassGuardLogFormatter();
    private final ArrayDeque<Line> lines = new ArrayDeque<>();
    private final int capacity;
    private final Instant startedAt;
    private long next = 1;

    public RecentLogLines(Clock clock) {
        this(CAPACITY, clock);
    }

    RecentLogLines(int capacity, Clock clock) {
        this.capacity = capacity;
        this.startedAt = clock.instant();
        setName("classguard-recent-lines");
    }

    @Override
    protected void append(ILoggingEvent event) {
        String json = formatter.format(event).stripTrailing();
        if (json.length() > MAX_LINE) {
            json = json.substring(0, MAX_LINE) + "…";
        }
        Map<String, String> context = event.getMDCPropertyMap();
        String request = context == null ? null : context.get(RequestContext.REQUEST);
        String organization = context == null ? null : context.get(RequestContext.ORGANIZATION);
        synchronized (lines) {
            lines.addLast(new Line(next++, Instant.ofEpochMilli(event.getTimeStamp()), event.getLevel().toString(),
                    event.getLoggerName(), event.getFormattedMessage(), request, organization,
                    event.getThrowableProxy() != null, json));
            while (lines.size() > capacity) {
                lines.removeFirst();
            }
        }
    }

    @Override
    public Page read(Query query) {
        Level lowest = query.level() == null ? Level.TRACE : Level.toLevel(query.level(), Level.TRACE);
        String text = query.text() == null || query.text().isBlank() ? null
                : query.text().strip().toLowerCase(Locale.ROOT);
        String request = query.request() == null || query.request().isBlank() ? null : query.request().strip();
        int limit = Math.max(1, Math.min(query.limit(), MAX_PAGE));
        List<Line> page = new ArrayList<>();
        boolean more = false;
        long kept;
        Instant keptSince;
        synchronized (lines) {
            kept = lines.size();
            keptSince = lines.isEmpty() ? null : lines.peekFirst().time();
            Iterator<Line> newestFirst = lines.descendingIterator();
            while (newestFirst.hasNext()) {
                Line l = newestFirst.next();
                if (query.before() != null && l.number() >= query.before()) {
                    continue;
                }
                if (!Level.toLevel(l.level()).isGreaterOrEqual(lowest)) {
                    continue;
                }
                if (request != null && !request.equals(l.request())) {
                    continue;
                }
                if (text != null && !contains(l.message(), text) && !contains(l.logger(), text)) {
                    continue;
                }
                if (page.size() == limit) {
                    more = true;
                    break;
                }
                page.add(l);
            }
        }
        return new Page(page, more, kept, keptSince, startedAt);
    }

    private static boolean contains(String value, String lowerText) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerText);
    }
}
