package uz.classguard.platform.api;

import java.util.List;
import java.util.Optional;

/**
 * Handle of one storage transaction. Statements use positional parameters ({@code ?}); values are never
 * put into the SQL text. Allowed parameter types: {@code String}, {@code Integer}, {@code Long},
 * {@code Boolean}, {@code java.util.UUID}, {@code java.time.Instant}, {@link OrganizationId} and
 * {@code null}. One statement per call; transaction control, session settings and comments are refused.
 */
public interface StorageSession {

    List<Row> query(String sql, Object... parameters);

    /** At most one row; more than one is an error. */
    Optional<Row> queryOne(String sql, Object... parameters);

    /** Number of rows changed. */
    int update(String sql, Object... parameters);

    /** The organization of the context; empty in the platform context. */
    Optional<OrganizationId> organization();

    /**
     * Ends the organization context and goes on in the platform context, in the same transaction
     * (DATABASE_ARCHITECTURE §3: creation of an organization writes its own records first, then the platform
     * record). Allowed only once and only from an organization context; there is no way back, so the lock order
     * "organization chains before the platform chain" holds.
     *
     * @throws IllegalStateException in the platform context
     */
    void changeToPlatform();
}
