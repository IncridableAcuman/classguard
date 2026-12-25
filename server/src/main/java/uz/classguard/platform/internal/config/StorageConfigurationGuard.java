package uz.classguard.platform.internal.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

/**
 * Refuses Spring Boot settings that could open another database connection, run SQL scripts or a
 * migration tool at the start, or change the transaction behavior (part 3, P3-13, K-21). Every name of
 * every property source is compared in Spring's canonical form, so that all spellings of a name (dashes,
 * camel case, environment variables, JSON, command arguments) are caught. Only names are reported.
 * <p>
 * The server also refuses every key of the migration account (P3-3 M-3 and C2): it signs in only with the
 * application account, and the migration credential belongs to the separate migration program (part 4).
 */
public final class StorageConfigurationGuard {

    static final List<ConfigurationPropertyName> REFUSED = List.of(
            ConfigurationPropertyName.of("spring.datasource"),
            ConfigurationPropertyName.of("spring.sql.init"),
            ConfigurationPropertyName.of("spring.liquibase"),
            ConfigurationPropertyName.of("spring.flyway"),
            ConfigurationPropertyName.of("spring.jdbc"),
            ConfigurationPropertyName.of("spring.transaction"),
            ConfigurationPropertyName.of("spring.dao"),
            ConfigurationPropertyName.of("spring.r2dbc"),
            ConfigurationPropertyName.of("spring.jpa"));

    /** Keys of the migration account, which the server neither needs nor accepts (P3-3 M-3, C2). */
    static final ConfigurationPropertyName MIGRATION = ConfigurationPropertyName.of("classguard.database.migration");

    private final String ownSource;

    public StorageConfigurationGuard(String ownSource) {
        this.ownSource = ownSource;
    }

    public void check(ConfigurableEnvironment environment) {
        Set<String> refused = new TreeSet<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            // the attached view of Spring repeats all other sources
            if (source.getName().equals(ownSource)
                    || source.getName().equals("configurationProperties")) {
                continue;
            }
            ConfigurationPropertySource adapted = ConfigurationPropertySource.from(source);
            if (adapted instanceof IterableConfigurationPropertySource names) {
                names.stream().filter(StorageConfigurationGuard::isRefused)
                        .forEach(name -> refused.add(name.toString()));
            }
        }
        if (!refused.isEmpty()) {
            List<String> problems = new ArrayList<>();
            for (String name : refused) {
                problems.add(isMigration(ConfigurationPropertyName.of(name))
                        ? name + ": the server has no migration account; the migration credential is used only"
                                + " by the migration program (P3-3)"
                        : name + ": Spring Boot database settings are not used; the server sets its own"
                                + " database access (part 3)");
            }
            throw new ConfigurationException(problems);
        }
    }

    static boolean isRefused(ConfigurationPropertyName name) {
        return isMigration(name) || REFUSED.stream().anyMatch(prefix -> prefix.equals(name) || prefix.isAncestorOf(name));
    }

    private static boolean isMigration(ConfigurationPropertyName name) {
        return MIGRATION.equals(name) || MIGRATION.isAncestorOf(name);
    }
}
