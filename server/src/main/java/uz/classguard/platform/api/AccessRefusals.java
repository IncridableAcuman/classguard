package uz.classguard.platform.api;

import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;

/**
 * Records a refused console request of a signed-in user (SRS §7.4 Access: "permission refusal"; FR-AUD-001/2:
 * refused sensitive actions are recorded too; device map 13.7). The platform decides and answers the refusal; the
 * audit module implements this and writes the record. Recording never changes the answer: a failure is only logged.
 */
public interface AccessRefusals {

    /**
     * @param reason {@code permission_missing} or {@code scope_insufficient}
     * @param route the route pattern, for example {@code GET /api/v1/audit-events}
     */
    void refused(ConsolePrincipal user, String route, String reason, String networkAddress, String requestId);

    AccessRefusals NONE = (user, route, reason, networkAddress, requestId) -> { };
}
