package uz.classguard.platform.internal.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;
import uz.classguard.platform.internal.config.DatabaseAccount;
import uz.classguard.platform.internal.secret.Secret;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/**
 * Builds the connection pool of the application account (P3-7 A). Every connection uses TLS with
 * {@code sslmode=verify-full}: the certificate of the database must be signed by the given authority and
 * name the host; only a SCRAM-SHA-256 sign-in is accepted, bound to the TLS channel. The settings are set
 * here, never from the address (the address may carry no parameters, part 2). The password is read from its
 * secret file at this moment and is never logged.
 */
public final class DataSourceFactory {

    /** Name of the pool and of the application in {@code pg_stat_activity}. */
    static final String NAME = "classguard-server";

    private final SecretFilePolicy secretFiles;

    public DataSourceFactory(SecretFilePolicy secretFiles) {
        this.secretFiles = secretFiles;
    }

    /**
     * Opens the pool and one connection to prove that the database can be used.
     *
     * @throws DatabaseStartupException if no connection can be made
     */
    public HikariDataSource create(DatabaseAccount account, Path caCertificate, PoolSettings settings) {
        HikariConfig config = new HikariConfig();
        config.setPoolName(NAME);
        config.setDriverClassName("org.postgresql.Driver");
        config.setJdbcUrl(account.url());
        config.setUsername(account.username());
        Secret secret = secretFiles.read("classguard.database.application.password-file",
                account.passwordFile().toString());
        char[] value = secret.copyValue();
        try {
            config.setPassword(new String(value)); // HikariCP keeps a String (R-6, accepted)
        } finally {
            Arrays.fill(value, '\0');
            secret.destroy();
        }
        config.setMaximumPoolSize(settings.maximumPoolSize());
        config.setMinimumIdle(settings.maximumPoolSize());
        config.setConnectionTimeout(settings.connectionTimeout().toMillis());
        config.setValidationTimeout(settings.validationTimeout().toMillis());
        config.setLeakDetectionThreshold(settings.leakDetectionThreshold().toMillis());
        config.setInitializationFailTimeout(1); // one attempt at the start; no start without a database
        config.setTransactionIsolation("TRANSACTION_READ_COMMITTED");
        config.setRegisterMbeans(false);

        config.addDataSourceProperty("ssl", "true");
        config.addDataSourceProperty("sslmode", "verify-full");
        config.addDataSourceProperty("sslrootcert", caCertificate.toString());
        config.addDataSourceProperty("channelBinding", "require");
        // A fake server may ask for the plain password; the driver answers only a SCRAM request (pgjdbc 42.7.15).
        config.addDataSourceProperty("requireAuth", "scram-sha-256");
        config.addDataSourceProperty("gssEncMode", "disable");
        config.addDataSourceProperty("connectTimeout", Long.toString(settings.connectTimeout().toSeconds()));
        config.addDataSourceProperty("loginTimeout", Long.toString(settings.connectTimeout().toSeconds()));
        config.addDataSourceProperty("socketTimeout", Long.toString(settings.socketTimeout().toSeconds()));
        config.addDataSourceProperty("tcpKeepAlive", "true");
        config.addDataSourceProperty("ApplicationName", NAME);
        try {
            return new HikariDataSource(config);
        } catch (RuntimeException e) {
            throw new DatabaseStartupException("database: cannot connect with the application account ("
                    + reason(e) + ")", e);
        }
    }

    /** SQLSTATE of the first database error in the chain, or the type of the failure. */
    static String reason(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return "SQLSTATE " + sql.getSQLState();
            }
        }
        return failure.getClass().getSimpleName();
    }
}
