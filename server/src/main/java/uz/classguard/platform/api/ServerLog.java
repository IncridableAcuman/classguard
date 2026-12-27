package uz.classguard.platform.api;

import java.time.Instant;
import java.util.List;

/**
 * The newest log lines of this server process for the Platform Operator's console (map 18.9, D-266). They are the
 * same lines the server writes to its host log, after the same filter of permitted fields (NFR-OBS-001): kept in
 * memory only, at most {@link #CAPACITY}, lost at a restart; each server of several keeps its own.
 */
public interface ServerLog {

    int CAPACITY = 5000;
    int MAX_PAGE = 500;

    /** One log line: its number in this process, the fields used for filters, and the whole JSON line. */
    record Line(long number, Instant time, String level, String logger, String message, String request,
            String organization, boolean failure, String json) {
    }

    /**
     * Filters, all optional: the lowest level shown (ERROR, WARN, INFO, DEBUG, TRACE), text in the message or logger
     * name (case ignored), one request number, only lines with a number below {@code before} (older pages).
     */
    record Query(String level, String text, String request, Long before, int limit) {
    }

    /** Lines newest first; {@code more} when older matching lines are kept beyond this page. */
    record Page(List<Line> lines, boolean more, long kept, Instant keptSince, Instant startedAt) {
    }

    Page read(Query query);

    /** No log kept (tests). */
    ServerLog NONE = q -> new Page(List.of(), false, 0, null, null);
}
