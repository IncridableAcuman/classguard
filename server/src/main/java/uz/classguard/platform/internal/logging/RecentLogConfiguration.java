package uz.classguard.platform.internal.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import java.time.Clock;
import org.slf4j.ILoggerFactory;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.api.ServerLog;

/**
 * Map 18.9 (D-266): attaches {@link RecentLogLines} to the root logger once Spring Boot has set up logging, and takes
 * it away when the server stops. Without Logback (never in the product) the console log stays empty.
 */
@Configuration(proxyBeanMethods = false)
class RecentLogConfiguration {

    @Bean
    ServerLog serverLog() {
        ILoggerFactory factory = LoggerFactory.getILoggerFactory();
        if (!(factory instanceof LoggerContext context)) {
            return ServerLog.NONE;
        }
        RecentLogLines lines = new RecentLogLines(Clock.systemUTC());
        lines.setContext(context);
        lines.start();
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(lines);
        return lines;
    }

    @Bean
    DisposableBean serverLogDetach(ServerLog log) {
        return () -> {
            if (log instanceof RecentLogLines lines
                    && LoggerFactory.getILoggerFactory() instanceof LoggerContext context) {
                context.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(lines);
                lines.stop();
            }
        };
    }
}
