package uz.classguard.organization.api;

import java.util.Objects;
import java.util.UUID;

/**
 * The signed-in Platform Operator with {@code org.manage} who asks for an operation (way 7 of DATABASE_ARCHITECTURE
 * §3). The route of M2 checks the session, the permission and the verification before it builds this value.
 *
 * @param networkAddress literal address of the request, or {@code null}
 * @param requestId request number of the server
 */
public record OperatorActor(UUID operatorId, String operatorName, String networkAddress, String requestId) {

    public OperatorActor {
        Objects.requireNonNull(operatorId, "operatorId");
        Objects.requireNonNull(operatorName, "operatorName");
    }
}
