package uz.classguard.identity.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.reset.PendingResets;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * A waiting second reset (FR-IAM-009/4, map 1.11), for the user concerned or anyone who may manage the user (D-187):
 * <ul>
 * <li>{@code GET /api/v1/users/{id}/pending-reset}: {@code {pending}} with kind ({@code password} or
 * {@code factor}), times and who started it, or {@code null} when none waits.</li>
 * <li>{@code DELETE /api/v1/users/{id}/pending-reset}: stops it, 204; 409 {@code not_waiting} when none waits or it
 * has already taken effect.</li>
 * </ul>
 * Another user's id outside the actor's reach, or of another organization, is 404.
 */
@RestController
class PendingResetController {

    private final PendingResets resets;

    PendingResetController(PendingResets resets) {
        this.resets = resets;
    }

    @GetMapping(path = "/api/v1/users/{id}/pending-reset", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> get(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID user = parse(id);
        if (user == null) {
            return notFound();
        }
        return resets.waiting(principal, user).<ResponseEntity<?>>map(found -> {
            Map<String, Object> pending = found.map(p -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", p.id().toString());
                item.put("kind", p.kind());
                item.put("requestedAt", p.requestedAt().toString());
                item.put("effectiveAt", p.effectiveAt().toString());
                item.put("requestedByName", p.requestedByName());
                return item;
            }).orElse(null);
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("pending", pending);
            return ResponseEntity.ok(answer);
        }).orElseGet(PendingResetController::notFound);
    }

    @DeleteMapping(path = "/api/v1/users/{id}/pending-reset")
    ResponseEntity<?> stop(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID user = parse(id);
        if (user == null) {
            return notFound();
        }
        return switch (resets.stop(principal, user, RequestNumber.current(), request.getRemoteAddr())) {
            case PendingResets.Stop.Stopped s -> ResponseEntity.noContent().build();
            case PendingResets.Stop.NotWaiting n -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(
                    "not_waiting", "No reset waits: none was started, or it has already taken effect.", null,
                    RequestNumber.current()));
            case PendingResets.Stop.NotFound n -> notFound();
        };
    }

    private static UUID parse(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("not_found", "Not found.", null, RequestNumber.current()));
    }

    /** SRS §6: "own account or user.manage", decided by the service. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.session("GET", "/api/v1/users/{id}/pending-reset"),
                    RouteRule.session("DELETE", "/api/v1/users/{id}/pending-reset"));
        }
    }
}
