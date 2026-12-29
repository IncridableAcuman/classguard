package uz.classguard.platform.internal.storage;

import java.time.Duration;

/**
 * Limits of the connection pool and of every transaction (§B13 of the part 3 package). A fixed pool of five
 * connections is enough for one local server; the role limits of the setup (15 s) are above the
 * transaction limit (10 s), so that the server sees its own limit first.
 */
public record PoolSettings(
        int maximumPoolSize,
        Duration connectionTimeout,
        Duration validationTimeout,
        Duration connectTimeout,
        Duration socketTimeout,
        Duration transactionTimeout,
        Duration leakDetectionThreshold) {

    public static PoolSettings defaults() {
        return new PoolSettings(5, Duration.ofSeconds(5), Duration.ofSeconds(2), Duration.ofSeconds(5),
                Duration.ofSeconds(30), Duration.ofSeconds(10), Duration.ofSeconds(30));
    }

    public PoolSettings {
        if (maximumPoolSize < 1) {
            throw new IllegalArgumentException("maximumPoolSize");
        }
        if (transactionTimeout.compareTo(socketTimeout) >= 0) {
            throw new IllegalArgumentException("transactionTimeout must be below socketTimeout");
        }
    }

    public PoolSettings withMaximumPoolSize(int size) {
        return new PoolSettings(size, connectionTimeout, validationTimeout, connectTimeout, socketTimeout,
                transactionTimeout, leakDetectionThreshold);
    }

    public PoolSettings withConnectionTimeout(Duration timeout) {
        return new PoolSettings(maximumPoolSize, timeout, validationTimeout, connectTimeout, socketTimeout,
                transactionTimeout, leakDetectionThreshold);
    }

    /**
     * Problem of an optional connect-timeout setting (whole seconds, 1 to 120), naming the key only; {@code null} when
     * the value is fine or not set. A small shared computer needs more than 5 s for TLS and SCRAM.
     */
    public static String connectTimeoutProblem(String key, String value) {
        if (value == null || value.isBlank()
                || value.matches("[0-9]{1,3}") && Integer.parseInt(value) >= 1 && Integer.parseInt(value) <= 120) {
            return null;
        }
        return key + ": a whole number of seconds from 1 to 120";
    }

    /** These settings with a checked connect-timeout setting ({@link #connectTimeoutProblem}); unset keeps 5 s. */
    public PoolSettings withConnectTimeout(String checkedSeconds) {
        return checkedSeconds == null || checkedSeconds.isBlank() ? this
                : withConnectTimeout(Duration.ofSeconds(Integer.parseInt(checkedSeconds)));
    }

    public PoolSettings withConnectTimeout(Duration timeout) {
        return new PoolSettings(maximumPoolSize, connectionTimeout, validationTimeout, timeout, socketTimeout,
                transactionTimeout, leakDetectionThreshold);
    }

    public PoolSettings withTransactionTimeout(Duration timeout) {
        return new PoolSettings(maximumPoolSize, connectionTimeout, validationTimeout, connectTimeout,
                socketTimeout, timeout, leakDetectionThreshold);
    }
}
