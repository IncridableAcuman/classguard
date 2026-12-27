package uz.classguard.platform.api;

import java.util.Optional;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;

/**
 * Check of an API token of an organization (map 19.1, D-227), sent as {@code Authorization: Bearer cg_...}. A business
 * module provides it; platform only reads the header. A token reads only: platform lets it use GET routes and never
 * the routes of the own account ({@code /api/v1/me...}) or of the tokens themselves.
 */
public interface TokenAuthentication {

    /** The prefix every token value starts with. */
    String PREFIX = "cg_";

    /**
     * @return the principal of an active token (permissions of the token, the whole organization, ends at the
     *         token's expiry), or empty for an unknown, malformed, revoked or expired value
     * @throws StorageException when the token cannot be read
     */
    Optional<ConsolePrincipal> authenticateToken(String value);

    /** For servers and tests without tokens. */
    TokenAuthentication NONE = value -> Optional.empty();
}
