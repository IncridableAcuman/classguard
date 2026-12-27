package uz.classguard.platform.internal.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import uz.classguard.platform.api.ServerLog;

/** Map 18.9 (D-266): what the console log keeps and how it is filtered. */
class RecentLogLinesTest {

    private LoggerContext context;
    private Logger logger;
    private RecentLogLines lines;

    @BeforeEach
    void setUp() {
        // The server's own logging context (it has the MDC adapter); a logger of its own that does not pass its
        // lines on to the root logger.
        context = (LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory();
        lines = new RecentLogLines(5, Clock.systemUTC());
        lines.setContext(context);
        lines.start();
        logger = context.getLogger("uz.classguard.test.Sample");
        logger.setLevel(ch.qos.logback.classic.Level.DEBUG);
        logger.setAdditive(false);
        logger.addAppender(lines);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
        logger.detachAppender(lines);
        lines.stop();
    }

    private ServerLog.Page read(String level, String text, String request, Long before, int limit) {
        return lines.read(new ServerLog.Query(level, text, request, before, limit));
    }

    @Test
    void keepsTheNewestLinesNewestFirstAndDropsTheOldest() {
        for (int i = 1; i <= 7; i++) {
            logger.info("line {}", i);
        }
        ServerLog.Page page = read(null, null, null, null, 100);
        assertThat(page.lines()).extracting(ServerLog.Line::message)
                .containsExactly("line 7", "line 6", "line 5", "line 4", "line 3");
        assertThat(page.kept()).isEqualTo(5);
        assertThat(page.more()).isFalse();
        assertThat(page.lines().get(0).number()).isEqualTo(7);
        assertThat(page.keptSince()).isNotNull();
    }

    @Test
    void pagesGoBackwardsByLineNumber() {
        for (int i = 1; i <= 5; i++) {
            logger.info("line {}", i);
        }
        ServerLog.Page first = read(null, null, null, null, 2);
        assertThat(first.lines()).extracting(ServerLog.Line::message).containsExactly("line 5", "line 4");
        assertThat(first.more()).isTrue();
        ServerLog.Page second = read(null, null, null, first.lines().get(1).number(), 2);
        assertThat(second.lines()).extracting(ServerLog.Line::message).containsExactly("line 3", "line 2");
        ServerLog.Page last = read(null, null, null, second.lines().get(1).number(), 2);
        assertThat(last.lines()).extracting(ServerLog.Line::message).containsExactly("line 1");
        assertThat(last.more()).isFalse();
    }

    @Test
    void filtersByLowestLevelTextAndRequest() {
        logger.debug("cache warmed");
        MDC.put(RequestContext.REQUEST, "req-1");
        logger.warn("Mail server refused");
        MDC.put(RequestContext.REQUEST, "req-2");
        logger.error("job failed", new IllegalStateException("not shown"));
        MDC.remove(RequestContext.REQUEST);

        assertThat(read("WARN", null, null, null, 10).lines()).extracting(ServerLog.Line::level)
                .containsExactly("ERROR", "WARN");
        assertThat(read(null, "MAIL", null, null, 10).lines()).extracting(ServerLog.Line::message)
                .containsExactly("Mail server refused");
        assertThat(read(null, "test.sample", null, null, 10).lines()).hasSize(3);
        List<ServerLog.Line> byRequest = read(null, null, "req-2", null, 10).lines();
        assertThat(byRequest).hasSize(1);
        assertThat(byRequest.get(0).failure()).isTrue();
        assertThat(byRequest.get(0).request()).isEqualTo("req-2");
    }

    @Test
    void theJsonLineHasOnlyThePermittedFieldsLikeTheHostLog() {
        MDC.put(RequestContext.REQUEST, "req-9");
        MDC.put("password", "fake-secret-value");
        logger.error("sign-in check failed", new IllegalArgumentException("fake-secret-in-message"));
        ServerLog.Line line = read(null, null, null, null, 1).lines().get(0);
        assertThat(line.json()).contains("\"request\":\"req-9\"", "IllegalArgumentException")
                .doesNotContain("fake-secret-value", "fake-secret-in-message", "password");
    }

    @Test
    void cutsAVeryLongLine() {
        logger.info("x".repeat(RecentLogLines.MAX_LINE * 2));
        assertThat(read(null, null, null, null, 1).lines().get(0).json()).hasSize(RecentLogLines.MAX_LINE + 1);
    }
}
