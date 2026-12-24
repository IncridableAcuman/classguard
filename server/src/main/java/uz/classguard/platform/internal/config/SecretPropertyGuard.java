package uz.classguard.platform.internal.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

/**
 * Refuses the start when a secret is offered as a property: from an environment variable, a command
 * argument, a system property, or a file of the application (D-105). Secrets come only from files, whose
 * paths are given in keys ending with {@code -file}, {@code -dir}, {@code -directory}
 * or {@code -path}. Only names are reported, never values.
 */
public final class SecretPropertyGuard {

    private static final List<String> PREFIXES = List.of("classguard.", "spring.", "server.", "management.",
            "liquibase.", "javax.net.ssl.");
    private static final List<String> SECRET_WORDS = List.of("password", "secret", "privatekey", "credential",
            "token", "passphrase");

    /** Name of the property source made from checked values; it is not inspected. */
    private final String ownSource;

    public SecretPropertyGuard(String ownSource) {
        this.ownSource = ownSource;
    }

    public void check(ConfigurableEnvironment environment) {
        Set<String> refused = new TreeSet<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (source.getName().equals(ownSource) || !(source instanceof EnumerablePropertySource<?> names)) {
                continue;
            }
            for (String name : names.getPropertyNames()) {
                if (isSecretValueKey(name)) {
                    refused.add(name);
                }
            }
        }
        if (!refused.isEmpty()) {
            List<String> problems = new ArrayList<>();
            for (String name : refused) {
                problems.add(name + ": a secret may not be given as a value; use a secret file (D-105)");
            }
            throw new ConfigurationException(problems);
        }
    }

    /** True for a property that would carry a secret value, in dotted or environment form. */
    static boolean isSecretValueKey(String name) {
        String dotted = name.toLowerCase(Locale.ROOT).replace('_', '.');
        if (PREFIXES.stream().noneMatch(dotted::startsWith)) {
            return false;
        }
        String compact = dotted.replace("-", "").replace(".", "");
        // Names of paths carry no secret: a secret file, or the directory of the secret files.
        if (compact.endsWith("file") || compact.endsWith("dir") || compact.endsWith("directory")
                || compact.endsWith("path")) {
            return false;
        }
        return SECRET_WORDS.stream().anyMatch(compact::contains);
    }
}
