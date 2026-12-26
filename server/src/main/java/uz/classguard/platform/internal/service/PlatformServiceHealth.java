package uz.classguard.platform.internal.service;

import java.util.Map;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.ServiceHealth;
import uz.classguard.platform.internal.backup.BackupState;
import uz.classguard.platform.internal.storage.DatabaseHealth;
import uz.classguard.platform.internal.storage.StructureVersion;

/** {@link ServiceHealth} from the database check of {@code /health} and the backup state file (D-216). */
@Component
class PlatformServiceHealth implements ServiceHealth {

    private final DatabaseHealth database;
    private final BackupState backup;

    PlatformServiceHealth(DatabaseHealth database, BackupState backup) {
        this.database = database;
        this.backup = backup;
    }

    @Override
    public boolean databaseHealthy() {
        try {
            return database.healthy();
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public int structureVersion() {
        return StructureVersion.EXPECTED;
    }

    @Override
    public Map<String, Object> backup() {
        return backup.read();
    }
}
