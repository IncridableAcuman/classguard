package uz.classguard.platform.internal.config;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import uz.classguard.platform.internal.runtime.DockerAccessCheck;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * Runs before any bean is created and before the web server exists. It refuses secrets given as values,
 * refuses Spring Boot database settings (part 3), checks every configuration value and secret file, and then
 * sets the TLS settings of the server (M1 parts 1 to 3; D-91, D-105, D-113).
 */
public final class StartupConfigurationInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    static final String DERIVED_SOURCE = "classguardCheckedConfiguration";

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        ConfigurableEnvironment environment = context.getEnvironment();
        new SecretPropertyGuard(DERIVED_SOURCE).check(environment);
        new StorageConfigurationGuard(DERIVED_SOURCE).check(environment);
        DockerAccessCheck.warnIfReachable();
        ClassGuardConfiguration configuration = new ConfigurationValidator(new SecretFilePolicy())
                .validate(environment);
        environment.getPropertySources().remove(DERIVED_SOURCE);
        environment.getPropertySources().addFirst(new MapPropertySource(DERIVED_SOURCE,
                configuration.springProperties()));
        context.getBeanFactory().registerSingleton("classGuardConfiguration", configuration);
    }
}
