package uz.classguard.platform.internal.config;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import uz.classguard.platform.api.StartupSettings;

/**
 * Map 18.1 (D-268): the server's startup settings as the console shows them. The list names every setting of the
 * settings file except the internal ones; a setting that names a secret file ({@link #SECRETS}) is shown only as set
 * or not set. Values are read once at the start, so they are the values in use.
 */
@Configuration(proxyBeanMethods = false)
class EnvironmentStartupSettings {

    /** Shown in this order. */
    static final List<String> KEYS = List.of(
            ConfigurationValidator.SERVER_ADDRESS, "classguard.server.port",
            ConfigurationValidator.TLS_CERTIFICATE_FILE, ConfigurationValidator.TLS_PRIVATE_KEY_FILE,
            "classguard.database.application.url", "classguard.database.application.username",
            "classguard.database.application.password-file", ConfigurationValidator.DB_CA_CERTIFICATE_FILE,
            "classguard.database.connect-timeout", "classguard.sign-in.failure-key-file",
            "classguard.rules.signing-key-file", "classguard.rules.signing-next-key-file",
            "classguard.agent.server-name", ConfigurationValidator.AGENT_CERTIFICATE_FILE,
            ConfigurationValidator.AGENT_PRIVATE_KEY_FILE, "classguard.agent.network-address",
            "classguard.agent.network-port", ConfigurationValidator.AGENT_SIGNED_AUDIENCES,
            "classguard.monitoring.token-file",
            "classguard.audit.anchor-directory", "classguard.backup.state-file",
            "classguard.console.directory", "classguard.landing.directory",
            "classguard.inquiry.allowed-origins", "classguard.integration.private-addresses",
            "classguard.payment.return-url",
            "classguard.payment.payme.merchant-id", "classguard.payment.payme.login",
            "classguard.payment.payme.checkout-url", "classguard.payment.payme.key-file",
            "classguard.payment.click.merchant-id", "classguard.payment.click.service-id",
            "classguard.payment.click.secret-key-file");

    /** Settings that name a secret file. */
    static final java.util.Set<String> SECRETS = java.util.Set.of(
            ConfigurationValidator.TLS_PRIVATE_KEY_FILE, "classguard.database.application.password-file",
            "classguard.sign-in.failure-key-file", "classguard.rules.signing-key-file",
            "classguard.rules.signing-next-key-file", ConfigurationValidator.AGENT_PRIVATE_KEY_FILE,
            "classguard.monitoring.token-file", "classguard.payment.payme.key-file",
            "classguard.payment.click.secret-key-file");

    @Bean
    StartupSettings startupSettings(Environment environment) {
        List<StartupSettings.Entry> entries = read(environment::getProperty);
        return () -> entries;
    }

    static List<StartupSettings.Entry> read(java.util.function.Function<String, String> property) {
        return KEYS.stream().map(key -> {
            String value = property.apply(key);
            boolean set = value != null && !value.isBlank();
            boolean secret = SECRETS.contains(key);
            return new StartupSettings.Entry(key, set && !secret ? value : null, set, secret);
        }).toList();
    }
}
