package uz.classguard.platform.internal.storage;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.TransactionStatus;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/** Session handle of one transaction: valid only inside the call and only on its thread (§B8.1). */
final class JdbcSession implements StorageSession {

    private final JdbcClient jdbc;
    private final TransactionStatus status;
    private OrganizationId organization;
    private final Thread owner = Thread.currentThread();
    private boolean open = true;
    private boolean failed;

    JdbcSession(JdbcClient jdbc, TransactionStatus status, OrganizationId organization) {
        this.jdbc = jdbc;
        this.status = status;
        this.organization = organization;
    }

    @Override
    public List<Row> query(String sql, Object... parameters) {
        prepare(sql);
        // Checked before the statement: a type that is not allowed is a programming error, not a database failure.
        List<Object> values = convert(parameters);
        try {
            return jdbc.sql(sql).params(values).query(JdbcSession::row).list();
        } catch (RuntimeException e) {
            throw fail(e);
        }
    }

    @Override
    public Optional<Row> queryOne(String sql, Object... parameters) {
        List<Row> rows = query(sql, parameters);
        if (rows.size() > 1) {
            throw new IllegalStateException("more than one row");
        }
        return rows.stream().findFirst();
    }

    @Override
    public int update(String sql, Object... parameters) {
        prepare(sql);
        List<Object> values = convert(parameters);
        try {
            return jdbc.sql(sql).params(values).update();
        } catch (RuntimeException e) {
            throw fail(e);
        }
    }

    @Override
    public Optional<OrganizationId> organization() {
        usable();
        return Optional.ofNullable(organization);
    }

    @Override
    public void changeToPlatform() {
        usable();
        if (organization == null) {
            throw new IllegalStateException("changeToPlatform: the context is already the platform context");
        }
        try {
            jdbc.sql(JdbcStorage.SET_CONTEXT).param("").param("platform").query().singleRow();
        } catch (RuntimeException e) {
            throw fail(e);
        }
        organization = null;
    }

    void close() {
        open = false;
    }

    private void prepare(String sql) {
        usable();
        SqlTextCheck.check(sql);
    }

    private void usable() {
        if (!open) {
            throw new IllegalStateException("storage session used after its transaction");
        }
        if (Thread.currentThread() != owner) {
            throw new IllegalStateException("storage session used from another thread");
        }
        if (failed) {
            throw new IllegalStateException("storage session used after a failed statement");
        }
    }

    private StorageException fail(RuntimeException e) {
        failed = true;
        status.setRollbackOnly();
        return ErrorMapping.map(e);
    }

    private static List<Object> convert(Object[] parameters) {
        Object[] values = new Object[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            values[i] = switch (parameters[i]) {
                case null -> null;
                case String s -> s;
                case Integer n -> n;
                case Long n -> n;
                case Boolean b -> b;
                case UUID u -> u;
                case OrganizationId o -> o.value();
                case Instant t -> t.atOffset(ZoneOffset.UTC);
                default -> throw new IllegalArgumentException(
                        "parameter " + (i + 1) + ": type not allowed: " + parameters[i].getClass().getSimpleName());
            };
        }
        return java.util.Arrays.asList(values);
    }

    private static Row row(ResultSet rs, int number) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            Object value = rs.getObject(i);
            if (value instanceof OffsetDateTime time) {
                value = time.toInstant();
            } else if (value instanceof Timestamp time) {
                value = time.toInstant();
            }
            values.put(meta.getColumnLabel(i).toLowerCase(Locale.ROOT), value);
        }
        return new Row(values);
    }
}
