package uz.classguard.platform.internal.storage;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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

    @Bean
    PoolSettings poolSettings() {
        return PoolSettings.defaults();
    }

    @Bean(destroyMethod = "close")
    HikariDataSource dataSource(ClassGuardConfiguration configuration, PoolSettings settings) {
        return new DataSourceFactory(new SecretFilePolicy()).create(configuration.applicationDatabase(),
                configuration.databaseCaCertificateFile(), settings);
    }

    @Bean
    Storage storage(HikariDataSource dataSource, PlatformTransactionManager transactions, PoolSettings settings) {
        return new JdbcStorage(dataSource, transactions, settings);
    }
}
