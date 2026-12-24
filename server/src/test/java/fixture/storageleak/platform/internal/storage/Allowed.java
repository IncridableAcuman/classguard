package fixture.storageleak.platform.internal.storage;

import javax.sql.DataSource;

/** Allowed: the storage package may use JDBC. */
public class Allowed {
    DataSource source;
}
