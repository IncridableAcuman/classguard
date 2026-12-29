package uz.classguard.platform.internal.config;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.core.env.PropertyResolver;
import uz.classguard.platform.internal.secret.Secret;
import uz.classguard.platform.internal.secret.SecretFileException;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * Checks every configuration value at the start (M1 part 2). Every value is read as text and checked here,
 * so that no error message of a converter can show a value. A message names the key and the reason only.
 */
public final class ConfigurationValidator {

    public static final String SERVER_ADDRESS = "classguard.server.address";
    public static final String SERVER_PORT = "classguard.server.port";
    public static final String TLS_CERTIFICATE_FILE = "classguard.tls.certificate-file";
    public static final String TLS_PRIVATE_KEY_FILE = "classguard.tls.private-key-file";
    public static final String APP_DB_URL = "classguard.database.application.url";
    public static final String APP_DB_USERNAME = "classguard.database.application.username";
    public static final String APP_DB_PASSWORD_FILE = "classguard.database.application.password-file";
    /** Public certificate of the authority that signed the database certificate (part 3, P3-7 A). */
    public static final String DB_CA_CERTIFICATE_FILE = "classguard.database.ca-certificate-file";
    /** Key of the protected hash of failed sign-ins, outside the database (DATABASE_ARCHITECTURE §4, D-61). */
    public static final String SIGN_IN_FAILURE_KEY_FILE = "classguard.sign-in.failure-key-file";
    /**
     * Optional (classroom track C-4): the Ed25519 private key that signs the effective rules of the devices, a PEM
     * file ({@code openssl genpkey -algorithm ed25519}). Without it the agent rules route answers 503; where the key
     * lives in production is D-35.
     */
    public static final String RULES_SIGNING_KEY_FILE = "classguard.rules.signing-key-file";
    /** Map 7.17 (D-249): the key the server hands over to; announced inside documents signed by the current key. */
    public static final String RULES_SIGNING_NEXT_KEY_FILE = "classguard.rules.signing-next-key-file";

    /** Agent TLS name of D-158 (optional; all three agent keys together or none). */
    public static final String AGENT_SERVER_NAME = "classguard.agent.server-name";
    public static final String AGENT_CERTIFICATE_FILE = "classguard.agent.certificate-file";
    public static final String AGENT_PRIVATE_KEY_FILE = "classguard.agent.private-key-file";
    /**
     * D-179: an own network port for the agent name only (both keys together or none). The address is one IPv4 address
     * of the computer, never a wildcard; the console keeps the loopback address of D-81.
     */
    public static final String AGENT_NETWORK_ADDRESS = "classguard.agent.network-address";
    public static final String AGENT_NETWORK_PORT = "classguard.agent.network-port";
    /**
     * D-289: the public host names (space or comma separated) for which agents may sign each request instead of
     * presenting the device key in the TLS handshake, behind a proxy that ends TLS. Needs the agent name.
     */
    public static final String AGENT_SIGNED_AUDIENCES = "classguard.agent.signed-audiences";
    private static final Pattern IPV4 = Pattern.compile(
            "(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])(\\.(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])){3}");
    /** A DNS name with at least two labels, lower case (the console name stays {@code localhost} in M1). */
    private static final Pattern DNS_NAME = Pattern.compile(
            "(?=.{1,253}$)[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+");

    /** M1 is local only: the server listens only on a loopback address (D-81, D-91). */
    private static final List<String> LOOPBACK = List.of("127.0.0.1", "::1");
    private static final Pattern DB_USER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    /**
     * D-287 (changes D-81 for the database): a loopback or a remote host, such as a hosted PostgreSQL; every
     * connection still uses TLS verify-full, SCRAM and channel binding ({@code DataSourceFactory}).
     */
    private static final Pattern JDBC_URL = Pattern.compile(
            "jdbc:postgresql://([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*|\\[[0-9A-Fa-f:]+\\])(:[0-9]{1,5})?/[A-Za-z0-9_]+");

    private final SecretFilePolicy secretFiles;

    public ConfigurationValidator(SecretFilePolicy secretFiles) {
        this.secretFiles = secretFiles;
    }

    /**
     * Checks all values and returns them.
     *
     * @throws ConfigurationException listing every refused key with its reason
     */
    public ClassGuardConfiguration validate(PropertyResolver properties) {
        List<String> problems = new ArrayList<>();

        String address = required(properties, SERVER_ADDRESS, problems);
        if (address != null && !LOOPBACK.contains(address)) {
            problems.add(SERVER_ADDRESS + ": must be a loopback address (127.0.0.1 or ::1)");
        }
        Integer port = port(properties, problems);

        Path certificate = plainFile(properties, TLS_CERTIFICATE_FILE, problems);
        Path privateKey = secretFile(properties, TLS_PRIVATE_KEY_FILE, problems);

        DatabaseAccount application = account(properties, APP_DB_URL, APP_DB_USERNAME, APP_DB_PASSWORD_FILE,
                problems);
        // The server has only the application account (P3-3 M-3). Keys of the migration account are refused
        // before this check (StorageConfigurationGuard, C2); the migration program checks its own (part 4).

        Path databaseCa = plainFile(properties, DB_CA_CERTIFICATE_FILE, problems);
        Path failureKey = secretFile(properties, SIGN_IN_FAILURE_KEY_FILE, problems);
        Path rulesKey = properties.getProperty(RULES_SIGNING_KEY_FILE) == null ? null
                : secretFile(properties, RULES_SIGNING_KEY_FILE, problems);
        Path rulesNextKey = properties.getProperty(RULES_SIGNING_NEXT_KEY_FILE) == null ? null
                : secretFile(properties, RULES_SIGNING_NEXT_KEY_FILE, problems);
        if (rulesNextKey != null && properties.getProperty(RULES_SIGNING_KEY_FILE) == null) {
            problems.add(RULES_SIGNING_NEXT_KEY_FILE + ": needs " + RULES_SIGNING_KEY_FILE);
        }

        ClassGuardConfiguration.AgentName agent = agent(properties, problems);
        if (agent != null && agent.onNetwork() && port != null && agent.networkPort().equals(port)) {
            problems.add(AGENT_NETWORK_PORT + ": must differ from the server port");
        }

        if (!problems.isEmpty()) {
            throw new ConfigurationException(problems);
        }
        return new ClassGuardConfiguration(address, port, certificate, privateKey, application, databaseCa,
                failureKey, agent, rulesKey, rulesNextKey);
    }

    /** The agent name (D-158): absent when none of its keys is given; all three are needed when one is given. */
    private ClassGuardConfiguration.AgentName agent(PropertyResolver properties, List<String> problems) {
        String name = properties.getProperty(AGENT_SERVER_NAME);
        boolean any = name != null || properties.getProperty(AGENT_CERTIFICATE_FILE) != null
                || properties.getProperty(AGENT_PRIVATE_KEY_FILE) != null;
        String audiencesValue = properties.getProperty(AGENT_SIGNED_AUDIENCES);
        if (!any) {
            if (audiencesValue != null && !audiencesValue.isBlank()) {
                problems.add(AGENT_SIGNED_AUDIENCES + ": needs " + AGENT_SERVER_NAME);
            }
            return null;
        }
        java.util.Set<String> audiences = new java.util.LinkedHashSet<>();
        if (audiencesValue != null) {
            for (String a : audiencesValue.trim().split("[\\s,]+")) {
                if (a.isEmpty()) {
                    continue;
                }
                a = a.toLowerCase(Locale.ROOT);
                if (!DNS_NAME.matcher(a).matches()) {
                    problems.add(AGENT_SIGNED_AUDIENCES + ": '" + a + "' is not a DNS name with at least two labels");
                } else {
                    audiences.add(a);
                }
            }
        }
        int before = problems.size();
        String checked = required(properties, AGENT_SERVER_NAME, problems);
        if (checked != null) {
            checked = checked.toLowerCase(Locale.ROOT);
            if (!DNS_NAME.matcher(checked).matches()) {
                problems.add(AGENT_SERVER_NAME + ": not a DNS name with at least two labels");
            } else if (checked.equals("localhost")) {
                problems.add(AGENT_SERVER_NAME + ": must differ from the console name");
            }
        }
        Path certificate = plainFile(properties, AGENT_CERTIFICATE_FILE, problems);
        Path key = secretFile(properties, AGENT_PRIVATE_KEY_FILE, problems);
        String networkAddress = properties.getProperty(AGENT_NETWORK_ADDRESS);
        String networkPort = properties.getProperty(AGENT_NETWORK_PORT);
        Integer checkedPort = null;
        if (networkAddress != null || networkPort != null) {
            if (networkAddress == null || networkPort == null) {
                problems.add(AGENT_NETWORK_ADDRESS + ": needs " + AGENT_NETWORK_PORT + " and the other way round");
            } else {
                networkAddress = networkAddress.trim();
                if (!IPV4.matcher(networkAddress).matches() || networkAddress.equals("0.0.0.0")
                        || networkAddress.startsWith("127.") || networkAddress.equals("255.255.255.255")) {
                    problems.add(AGENT_NETWORK_ADDRESS + ": must be one IPv4 address of the local network, not a"
                            + " wildcard or loopback address");
                }
                try {
                    checkedPort = Integer.valueOf(networkPort.trim());
                    if (checkedPort < 1024 || checkedPort > 65535) {
                        problems.add(AGENT_NETWORK_PORT + ": must be between 1024 and 65535");
                    }
                } catch (NumberFormatException e) {
                    problems.add(AGENT_NETWORK_PORT + ": not a number");
                }
            }
        }
        if (problems.size() != before) {
            return null;
        }
        return new ClassGuardConfiguration.AgentName(checked, certificate, key, networkAddress, checkedPort, audiences);
    }

    private static String required(PropertyResolver properties, String key, List<String> problems) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            problems.add(key + ": missing");
            return null;
        }
        return value.trim();
    }

    private static Integer port(PropertyResolver properties, List<String> problems) {
        String value = required(properties, SERVER_PORT, problems);
        if (value == null) {
            return null;
        }
        try {
            int port = Integer.parseInt(value);
            if (port < 0 || port > 65535) {
                problems.add(SERVER_PORT + ": out of range (0 to 65535)");
                return null;
            }
            return port;
        } catch (NumberFormatException e) {
            problems.add(SERVER_PORT + ": not a number");
            return null;
        }
    }

    private static Path plainFile(PropertyResolver properties, String key, List<String> problems) {
        String value = required(properties, key, problems);
        if (value == null) {
            return null;
        }
        try {
            Path path = Path.of(value);
            if (!path.isAbsolute()) {
                problems.add(key + ": not an absolute path");
                return null;
            }
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !Files.isReadable(path)) {
                problems.add(key + ": not a readable regular file");
                return null;
            }
            return path;
        } catch (InvalidPathException e) {
            problems.add(key + ": not a valid path");
            return null;
        }
    }

    private Path secretFile(PropertyResolver properties, String key, List<String> problems) {
        try {
            return secretFiles.check(key, properties.getProperty(key));
        } catch (SecretFileException e) {
            problems.add(e.getMessage());
            return null;
        }
    }

    private DatabaseAccount account(PropertyResolver properties, String urlKey, String userKey, String fileKey,
            List<String> problems) {
        String url = required(properties, urlKey, problems);
        if (url != null) {
            if (url.toLowerCase(Locale.ROOT).contains("password") || url.contains("?")) {
                problems.add(urlKey + ": must not contain parameters or credentials");
                url = null;
            } else if (!JDBC_URL.matcher(url).matches()) {
                problems.add(urlKey + ": not a PostgreSQL JDBC address (jdbc:postgresql://host:port/database)");
                url = null;
            }
        }
        String username = required(properties, userKey, problems);
        if (username != null && !DB_USER.matcher(username).matches()) {
            problems.add(userKey + ": not a valid database account name");
            username = null;
        }
        Path passwordFile = null;
        try {
            Secret secret = secretFiles.read(fileKey, properties.getProperty(fileKey));
            secret.destroy(); // only checked here; the database connection reads it again (part 3)
            passwordFile = secretFiles.check(fileKey, properties.getProperty(fileKey));
        } catch (SecretFileException e) {
            problems.add(e.getMessage());
        }
        if (url == null || username == null || passwordFile == null) {
            return null;
        }
        return new DatabaseAccount(url, username, passwordFile);
    }
}
