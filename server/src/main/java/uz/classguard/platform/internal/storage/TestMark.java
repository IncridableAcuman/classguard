package uz.classguard.platform.internal.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Test mark of a database (SECURITY_ARCHITECTURE §2.2, AT-004): set only by the administrator; every product account
 * can only read it. Shared by the server and the migration program.
 */
public final class TestMark {

    static final String QUERY = "SELECT count(*) FROM mark.test_mark";

    public static final String NORMAL_REFUSAL = "database: this database has the test mark; the normal program does not"
            + " start on a test database (only the insecure-test build does)";

    private TestMark() {
    }

    /**
     * True when the database has the test mark.
     *
     * @throws SQLException when the mark cannot be read (the setup was not run): the program then refuses to start,
     *         because it cannot tell a test database from a normal one
     */
    public static boolean present(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(QUERY);
                ResultSet rows = statement.executeQuery()) {
            rows.next();
            return rows.getLong(1) > 0;
        }
    }
}
