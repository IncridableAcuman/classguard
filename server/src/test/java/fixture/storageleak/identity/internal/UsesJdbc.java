package fixture.storageleak.identity.internal;

import java.sql.Connection;
import javax.sql.DataSource;

/** Violates part 3: a business module takes a connection itself. */
public class UsesJdbc {
    public Connection take(DataSource source) throws java.sql.SQLException {
        return source.getConnection();
    }
}
