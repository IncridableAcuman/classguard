package uz.classguard.platform.internal.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/** Part 3 (P3-13, K-21): Spring Boot database settings are refused in every spelling. */
class StorageConfigurationGuardTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "spring.datasource.url", "spring.datasource.username", "spring.datasource.hikari.maximum-pool-size",
        "spring.datasource.hikari.maximumPoolSize", "spring.datasource.hikari.MaximumPoolSize",
        "spring.dataSource.url", "spring.data-source.url", "spring.datasource", "spring.datasource.type",
        "spring.sql.init.mode", "spring.sql.init.schema-locations", "spring.sql.init.continueOnError",
        "spring.liquibase.enabled", "spring.liquibase.change-log", "spring.flyway.enabled",
        "spring.jdbc.template.query-timeout", "spring.transaction.default-timeout",
        "spring.transaction.rollback-on-commit-failure", "spring.jpa.hibernate.ddl-auto", "spring.r2dbc.url",
        "spring.dao.exceptiontranslation.enabled"
    })
    void refusesEverySpellingInAFileOrArgument(String name) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("commandLineArgs", Map.of(name, "x")));
        assertThatThrownBy(() -> new StorageConfigurationGuard("own").check(environment))
                .isInstanceOf(ConfigurationException.class).hasMessageNotContaining("=x");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SPRING_DATASOURCE_URL", "SPRING_SQL_INIT_MODE", "SPRING_LIQUIBASE_ENABLED",
        "SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE", "spring_datasource_url", "SPRING_TRANSACTION_DEFAULTTIMEOUT"})
    void refusesEnvironmentVariables(String name) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of(name, "x")));
        assertThatThrownBy(() -> new StorageConfigurationGuard("own").check(environment))
                .isInstanceOf(ConfigurationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"spring.main.banner-mode", "spring.ssl.bundle.pem.x.keystore.certificate",
        "server.port", "spring.datasourcex.url", "spring.sqlx.init", "spring.application.name",
        "logging.level.root", "classguard.database.application.url", "spring.jmx.enabled"})
    void allowsOtherSettings(String name) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("commandLineArgs", Map.of(name, "x")));
        assertThatCode(() -> new StorageConfigurationGuard("own").check(environment)).doesNotThrowAnyException();
    }

    /** P3-3 M-3, C2 (K-3): every key of the migration account is refused by name, never by value. */
    @ParameterizedTest
    @ValueSource(strings = {"classguard.database.migration.url", "classguard.database.migration.username",
        "classguard.database.migration.password-file", "classguard.database.migration.passwordFile",
        "classguard.database.migration", "classguard.database.migration.anything"})
    void refusesEveryMigrationKey(String name) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("commandLineArgs",
                Map.of(name, "/fake/migration-db-value")));
        assertThatThrownBy(() -> new StorageConfigurationGuard("own").check(environment))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("the server has no migration account")
                .hasMessageNotContaining("/fake/migration-db-value");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLASSGUARD_DATABASE_MIGRATION_URL", "CLASSGUARD_DATABASE_MIGRATION_PASSWORDFILE"})
    void refusesMigrationKeysFromEnvironmentVariables(String name) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of(name, "x")));
        assertThatThrownBy(() -> new StorageConfigurationGuard("own").check(environment))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("the server has no migration account");
    }

    @ParameterizedTest
    @ValueSource(strings = {"classguard.database.migrationx.url", "classguard.database.application.password-file"})
    void allowsNamesThatOnlyLookLikeMigrationKeys(String name) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("commandLineArgs", Map.of(name, "x")));
        assertThatCode(() -> new StorageConfigurationGuard("own").check(environment)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"spring.sql.init.mode"})
    void ignoresOnlyItsOwnDerivedSource(String name) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("own", Map.of(name, "never")));
        assertThatCode(() -> new StorageConfigurationGuard("own").check(environment)).doesNotThrowAnyException();
    }
}
