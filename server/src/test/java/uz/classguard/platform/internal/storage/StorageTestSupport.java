package uz.classguard.platform.internal.storage;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import uz.classguard.platform.internal.config.DatabaseAccount;
import uz.classguard.platform.internal.secret.SecretFilePolicy;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;

/** A storage of its own on the given test database (pool settings chosen by the test). */
final class StorageTestSupport implements AutoCloseable {

    final HikariDataSource dataSource;
    final JdbcStorage storage;

    /** Sets a new fake password for the application role and opens a pool with it. */
    StorageTestSupport(TestDatabase database, TestMaterial material, PoolSettings settings) {
        this(database, newPassword(database, material), settings);
    }

    /** Opens a pool with the password file already set for the application role. */
    StorageTestSupport(TestDatabase database, java.nio.file.Path password, PoolSettings settings) {
        this.dataSource = new DataSourceFactory(new SecretFilePolicy()).create(
                new DatabaseAccount(database.url(), TestDatabase.APP_ROLE, password), database.caCertificate(),
                settings);
        this.storage = new JdbcStorage(dataSource, new DataSourceTransactionManager(dataSource), settings);
    }

    static java.nio.file.Path newPassword(TestDatabase database, TestMaterial material) {
        var password = material.secretFile("app-db-" + System.nanoTime());
        database.setApplicationPassword(password);
        return password;
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
