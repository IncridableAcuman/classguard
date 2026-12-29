package uz.classguard.platform.internal.storage;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.transaction.PlatformTransactionManager;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * The one data source of the server (K-22): the application account only. Spring Boot's own data source
 * is not created because this one exists; its transaction manager uses this data source.
 */
@Configuration(proxyBeanMethods = false)
public class StorageConfiguration {

    /** Optional: seconds to open one connection, TLS and sign-in included (PoolSettings#connectTimeoutProblem). */
    static final String CONNECT_TIMEOUT = "classguard.database.connect-timeout";

    @Bean
    PoolSettings poolSettings(Environment environment) {
        return poolSettingsFor(environment.getProperty(CONNECT_TIMEOUT));
    }

    static PoolSettings poolSettingsFor(String connectTimeout) {
        String problem = PoolSettings.connectTimeoutProblem(CONNECT_TIMEOUT, connectTimeout);
        if (problem != null) {
            throw new DatabaseStartupException(problem, null);
        }
        return PoolSettings.defaults().withConnectTimeout(connectTimeout);
    }

    @Bean
    DatabaseMarkRule normalMarkRule() {
        return DatabaseMarkRule.NORMAL;
    }

    @Bean(destroyMethod = "close")
    HikariDataSource dataSource(ClassGuardConfiguration configuration, PoolSettings settings,
            DatabaseMarkRule markRule) {
        HikariDataSource dataSource = new DataSourceFactory(new SecretFilePolicy()).create(
                configuration.applicationDatabase(), configuration.databaseCaCertificateFile(), settings);
        try {
            requireExpectedStructure(dataSource, markRule);
            return dataSource;
        } catch (RuntimeException e) {
            dataSource.close();
            throw e;
        }
    }

    /** D-94: the server starts only on the structure version of its own build (change file 1). */
    static void requireExpectedStructure(DataSource dataSource, DatabaseMarkRule markRule) {
        String refusal;
        try (Connection connection = dataSource.getConnection()) {
            refusal = StructureVersion.refusal(StructureVersion.read(connection));
        } catch (SQLException e) {
            throw new DatabaseStartupException("database: cannot read the structure version ("
                    + DataSourceFactory.reason(e) + ")", e);
        }
        if (refusal != null) {
            throw new DatabaseStartupException(refusal, null);
        }
        requireMarkRule(dataSource, markRule);
    }

    /** AT-004: the mark must suit the program; a database whose mark cannot be read is refused by every program. */
    static void requireMarkRule(DataSource dataSource, DatabaseMarkRule markRule) {
        boolean marked;
        try (Connection connection = dataSource.getConnection()) {
            marked = TestMark.present(connection);
        } catch (SQLException e) {
            throw new DatabaseStartupException("database: cannot read the test mark; run the setup of part 8 ("
                    + DataSourceFactory.reason(e) + ")", e);
        }
        String refusal = markRule.refusal(marked);
        if (refusal != null) {
            throw new DatabaseStartupException(refusal, null);
        }
    }

    /** Health of the database for /health (part 5); its own thread ends with the context. */
    @Bean(destroyMethod = "close")
    DatabaseHealth databaseHealth(HikariDataSource dataSource) {
        return new DatabaseHealth(dataSource);
    }

    @Bean
    Storage storage(HikariDataSource dataSource, PlatformTransactionManager transactions, PoolSettings settings) {
        return new JdbcStorage(dataSource, transactions, settings);
    }
}
