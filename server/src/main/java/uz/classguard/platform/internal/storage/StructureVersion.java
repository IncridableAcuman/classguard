package uz.classguard.platform.internal.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.OptionalInt;

/**
 * Version of the database structure (change file 1, D-95). The migration program sets it; the server only
 * reads it and refuses to start unless it is exactly {@link #EXPECTED} (D-94: the server never runs before the
 * migration of its own build has ended). Both programs use this class, so they always agree on the number.
 * Uses only the JDK, because the migration program has no Spring.
 */
public final class StructureVersion {

    /** Raised by every new change file; equal to the version that the last change file sets. */
    public static final int EXPECTED = 48;

    static final String QUERY = "SELECT version FROM app.structure_version";

    private StructureVersion() {
    }

    /**
     * Reads the version.
     *
     * @return the version, or empty if the structure does not exist yet (no schema, no table, or no right)
     * @throws SQLException for any other database failure, or if the table does not hold exactly one row
     */
    public static OptionalInt read(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(QUERY);
                ResultSet rows = statement.executeQuery()) {
            if (!rows.next()) {
                throw new SQLException("structure version: no row");
            }
            int version = rows.getInt(1);
            if (rows.next()) {
                throw new SQLException("structure version: more than one row");
            }
            return OptionalInt.of(version);
        } catch (SQLException e) {
            // 3F000: schema missing, 42P01: table missing, 42501: no right on schema or table
            if ("3F000".equals(e.getSQLState()) || "42P01".equals(e.getSQLState())
                    || "42501".equals(e.getSQLState())) {
                return OptionalInt.empty();
            }
            throw e;
        }
    }

    /** The reason why the server may not start with this version, or {@code null} if it is the expected one. */
    static String refusal(OptionalInt version) {
        if (version.isEmpty()) {
            return "database: no structure version found; run the migration program of this build first (part 4)";
        }
        int found = version.getAsInt();
        if (found < EXPECTED) {
            return "database: structure version " + found + " is older than " + EXPECTED
                    + "; run the migration program of this build first";
        }
        if (found > EXPECTED) {
            return "database: structure version " + found + " is newer than " + EXPECTED
                    + "; this server is older than the database";
        }
        return null;
    }
}
