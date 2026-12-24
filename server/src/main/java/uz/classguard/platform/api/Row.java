package uz.classguard.platform.api;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

/** One result row, read completely; column names in lower case. Values may be {@code null}. */
public final class Row {

    private final Map<String, Object> values;

    public Row(Map<String, Object> values) {
        this.values = Collections.unmodifiableMap(values);
    }

    public String getString(String column) {
        return as(column, String.class);
    }

    public UUID getUuid(String column) {
        return as(column, UUID.class);
    }

    public Long getLong(String column) {
        Number number = as(column, Number.class);
        return number == null ? null : number.longValue();
    }

    public Integer getInteger(String column) {
        Number number = as(column, Number.class);
        return number == null ? null : Math.toIntExact(number.longValue());
    }

    public Boolean getBoolean(String column) {
        return as(column, Boolean.class);
    }

    public Instant getInstant(String column) {
        return as(column, Instant.class);
    }

    public Map<String, Object> values() {
        return values;
    }

    private <V> V as(String column, Class<V> type) {
        if (!values.containsKey(column)) {
            throw new NoSuchElementException("no column " + column);
        }
        Object value = values.get(column);
        if (value == null) {
            return null;
        }
        if (!type.isInstance(value)) {
            throw new ClassCastException("column " + column + " is not of type " + type.getSimpleName());
        }
        return type.cast(value);
    }

    @Override
    public String toString() {
        return "Row" + values.keySet();
    }
}
