package uz.classguard.support;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.internal.config.DatabaseAccount;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.platform.internal.storage.DataSourceFactory;
import uz.classguard.platform.internal.storage.JdbcStorage;
import uz.classguard.platform.internal.storage.PoolSettings;

/** The real storage of the server (application account, TLS, row rules) for module tests, without Spring. */
public final class TestStorage implements AutoCloseable {

    private final HikariDataSource dataSource;
    private final Storage storage;

    public TestStorage(TestDatabase database, TestMaterial material) {
        java.nio.file.Path password = material.secretFile("app-db-" + System.nanoTime());
        database.setApplicationPassword(password);
        PoolSettings settings = PoolSettings.defaults();
        this.dataSource = new DataSourceFactory(new SecretFilePolicy()).create(
                new DatabaseAccount(database.url(), TestDatabase.APP_ROLE, password), database.caCertificate(),
                settings);
        this.storage = new JdbcStorage(dataSource, new DataSourceTransactionManager(dataSource), settings);
    }

    public Storage storage() {
        return storage;
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
