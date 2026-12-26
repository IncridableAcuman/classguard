package uz.classguard.platform.internal.backup;

import java.nio.file.Path;
import java.time.Clock;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * {@code classguard.backup.state-file}: the absolute path of the state file of {@code classguard-backup} (D-216).
 * Optional: without it the Backup page says the backup is not configured, which is allowed only on a developer
 * computer. A missing file at the start is not an error (the program may not have run yet); a relative path refuses
 * the start, and the message names only the key.
 */
@Configuration(proxyBeanMethods = false)
class BackupConfiguration {

    static final String STATE_FILE = "classguard.backup.state-file";

    @Bean
    BackupState backupState(Environment environment) {
        return new BackupState(stateFile(environment.getProperty(STATE_FILE)), Clock.systemUTC());
    }

    static Path stateFile(String value) {
        if (value == null || value.isBlank()) {
            LoggerFactory.getLogger(BackupConfiguration.class)
                    .warn("{} is not set: the backup state is not shown", STATE_FILE);
            return null;
        }
        Path path = Path.of(value.trim());
        if (!path.isAbsolute()) {
            throw new IllegalStateException(STATE_FILE + ": must be an absolute path");
        }
        return path;
    }
}
