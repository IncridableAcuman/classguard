package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.FirstOwnerAccounts;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.api.OrganizationCreation;
import uz.classguard.organization.internal.OrganizationAdministration;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * Organization routes of the Platform Operator (SRS §6.2, FR-ORG-001). Session, {@code org.manage} and "V" are checked
 * before a handler runs ({@link OrganizationRoutes}); the handler checks the values. Answers:
 * <ul>
 * <li>{@code POST /api/v1/organizations}: 201 with {@code id} and the invitation link (shown once); 409
 * {@code already_exists} for a used sign-in name, 422 {@code invalid_value} with the field.</li>
 * <li>{@code GET /api/v1/organizations}: one page ({@code items}, {@code nextCursor}, {@code serverTime}).</li>
 * <li>{@code PATCH /api/v1/organizations/{id}}: suspend or reactivate; 404 {@code not_found} for an unknown or
 * malformed identifier, 409 {@code state_conflict} when already in that state.</li>
 * </ul>
 */
@RestController
class OrganizationController {

    /** Typed input; {@link #toString()} shows nothing (personal data, recovery contact). */
    record CreateBody(String name, String signInName, String ownerEmail, String ownerName, String recoveryContact) {
        @Override
        public String toString() {
            return "CreateBody[values hidden]";
        }
    }

    record StateBody(String state, String reason) {
        @Override
        public String toString() {
            return "StateBody[values hidden]";
        }
    }

    private final OrganizationCreation creation;
    private final OrganizationAdministration administration;
    private final FirstOwnerAccounts firstOwners;

    OrganizationController(OrganizationCreation creation, OrganizationAdministration administration,
            FirstOwnerAccounts firstOwners) {
        this.creation = creation;
        this.administration = administration;
        this.firstOwners = firstOwners;
    }

    @PostMapping(path = "/api/v1/organizations", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody CreateBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        // D-232: the first owner gets an account with a one-time password, so the name is needed before anything.
        String ownerName = body.ownerName() == null ? "" : body.ownerName().strip();
        if (ownerName.isEmpty() || ownerName.length() > 200 || ownerName.chars().anyMatch(Character::isISOControl)) {
            return invalid("ownerName");
        }
        CreationResult result = creation.create(new NewOrganization(body.name(), body.signInName(),
                body.ownerEmail(), body.recoveryContact()), actor(principal, request));
        return switch (result) {
            case CreationResult.Created created -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("id", created.organization().value().toString());
                FirstOwnerAccounts.Outcome owner = firstOwner(created, ownerName, request);
                if (owner instanceof FirstOwnerAccounts.Outcome.Issued issued) {
                    answer.put("ownerTemporaryPassword", issued.temporaryPassword());
                    yield ResponseEntity.status(HttpStatus.CREATED).header("Cache-Control", "no-store").body(answer);
                }
                yield ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiError("temporarily_unavailable",
                        "The organization exists, but its owner account could not be created now.", null,
                        RequestNumber.current()));
            }
            case CreationResult.Refused refused -> refused.reason() == CreationResult.Reason.SIGN_IN_NAME_USED
                    ? ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("already_exists",
                            "Sign-in name already used.", refused.field(), RequestNumber.current()))
                    : invalid(refused.field());
        };
    }

    @GetMapping(path = "/api/v1/organizations", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        UUID after;
        Integer size;
        try {
            after = cursor == null ? null : UUID.fromString(cursor);
        } catch (IllegalArgumentException e) {
            return invalid("cursor");
        }
        try {
            size = limit == null ? null : Integer.valueOf(limit);
        } catch (NumberFormatException e) {
            return invalid("limit");
        }
        OrganizationAdministration.Page page = administration.list(after, size);
        List<Map<String, Object>> items = page.items().stream().map(o -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", o.id().toString());
            item.put("name", o.name());
            item.put("signInName", o.signInName());
            item.put("state", o.state());
            // No device can exist before enrollment is built (M3); the count is then read from the device table.
            item.put("deviceCount", 0);
            return item;
        }).toList();
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", items);
        answer.put("nextCursor", page.nextCursor() == null ? null : page.nextCursor().toString());
        answer.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(answer);
    }

    @PatchMapping(path = "/api/v1/organizations/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeState(@PathVariable("id") String id, @RequestBody StateBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID organization;
        try {
            organization = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        return switch (administration.changeState(organization, body.state(), body.reason(),
                actor(principal, request))) {
            case OrganizationAdministration.StateChange.Changed changed ->
                    ResponseEntity.ok(Map.of("id", changed.id().toString(), "state", changed.state()));
            case OrganizationAdministration.StateChange.NotFound n -> notFound();
            case OrganizationAdministration.StateChange.AlreadyInState a -> ResponseEntity
                    .status(HttpStatus.CONFLICT).body(new ApiError("state_conflict", "Already in this state.",
                            "state", RequestNumber.current()));
        };
    }

    /** The route rule lets only Platform Operators (no organization) reach these handlers. */
    private static OperatorActor actor(ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("organization routes: not a Platform Operator");
        }
        return new OperatorActor(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
    }

    @ExceptionHandler(InvalidInput.class)
    ResponseEntity<ApiError> invalidInput(InvalidInput e) {
        return invalid(e.field());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    /** Pauses before the second and third try when the password gate is full. */
    static final long[] RETRY_PAUSE_MILLIS = {200, 600};

    /**
     * D-232: issues the first owner account. A full password gate refuses before the invitation is used, so the same
     * invitation is tried again up to twice; only then the organization stays without an owner account (503).
     */
    private FirstOwnerAccounts.Outcome firstOwner(CreationResult.Created created, String ownerName,
            HttpServletRequest request) {
        FirstOwnerAccounts.Outcome owner = firstOwners.issue(created.invitationToken(), ownerName,
                RequestNumber.current(), request.getRemoteAddr());
        for (int i = 0; i < RETRY_PAUSE_MILLIS.length && owner instanceof FirstOwnerAccounts.Outcome.Busy; i++) {
            try {
                Thread.sleep(RETRY_PAUSE_MILLIS[i]);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            owner = firstOwners.issue(created.invitationToken(), ownerName, RequestNumber.current(),
                    request.getRemoteAddr());
        }
        return owner;
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }
}
