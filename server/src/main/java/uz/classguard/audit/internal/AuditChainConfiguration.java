package uz.classguard.audit.internal;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.platform.api.Storage;

/**
 * FR-AUD-002 jobs. {@value #ANCHOR_DIRECTORY} names the directory outside the database for the saved chain values:
 * an absolute path to an existing directory that the server may write. Without it the server starts, saves nothing
 * outside and every daily check result says {@code outside: none}; that is allowed only on a developer computer
 * (before the pilot the directory is required, DEPLOYMENT_ARCHITECTURE §2). A wrong value refuses the start; the
 * message names only the key.
 */
@Configuration(proxyBeanMethods = false)
class AuditChainConfiguration {

    static final String ANCHOR_DIRECTORY = "classguard.audit.anchor-directory";

    @Bean(destroyMethod = "close")
    AuditChainJob auditChainJob(Storage storage, AuditLog audit, Environment environment) {
        return AuditChainJob.started(storage, audit, anchors(environment.getProperty(ANCHOR_DIRECTORY)),
                Clock.systemUTC());
    }

    static ChainAnchors anchors(String value) {
        if (value == null || value.isBlank()) {
            LoggerFactory.getLogger(AuditChainConfiguration.class)
                    .warn("{} is not set: audit chain values are not saved outside the database", ANCHOR_DIRECTORY);
            return null;
        }
        Path directory = Path.of(value.trim());
        if (!directory.isAbsolute() || !Files.isDirectory(directory) || !Files.isWritable(directory)) {
            throw new IllegalStateException(ANCHOR_DIRECTORY + ": must be an absolute path to a writable directory");
        }
        return new ChainAnchors(directory);
    }
}
