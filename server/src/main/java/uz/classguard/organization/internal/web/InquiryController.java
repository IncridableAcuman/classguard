package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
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
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.InquiryService;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RequestLimits;
import uz.classguard.platform.api.SlidingWindowLimit;

/**
 * Inquiries of the landing page.
 * <ul>
 * <li>{@code POST /api/v1/inquiries}: open, no session. 201 with {@code id}; 422 {@code invalid_value} with the field;
 * 429 {@code too_many_requests} past 5 inquiries an hour from one network, or 200 an hour in all. A filled hidden field
 * {@code website} (a form robots fill in) is answered 201 and not stored. The page's address must be allowed by
 * {@code classguard.inquiry.allowed-origins} (checked before this handler).</li>
 * <li>{@code GET /api/v1/inquiries}: Platform Operator with {@code org.manage}; {@code state}, {@code cursor},
 * {@code limit}; answers {@code items}, {@code nextCursor} and {@code open} (number of new ones).</li>
 * <li>{@code PATCH /api/v1/inquiries/{id}}: {@code state} and the {@code revision} that was read; 404, 409
 * {@code revision_conflict}.</li>
 * </ul>
 */
@RestController
class InquiryController {

    /** Typed input; {@link #toString()} shows nothing (personal data). */
    record SubmitBody(String name, String organization, String phone, Integer computers, String message,
            String language, String website) {
        @Override
        public String toString() {
            return "SubmitBody[values hidden]";
        }
    }

    record StateBody(String state, Long revision) {
    }

    private final InquiryService inquiries;
    private final SlidingWindowLimit perNetwork;
    private final SlidingWindowLimit overall;
    private final RequestLimits limits;

    @org.springframework.beans.factory.annotation.Autowired
    InquiryController(InquiryService inquiries, RequestLimits limits) {
        this(inquiries, Clock.systemUTC(), limits);
    }

    InquiryController(InquiryService inquiries, Clock clock) {
        this(inquiries, clock, RequestLimits.NONE);
    }

    InquiryController(InquiryService inquiries, Clock clock, RequestLimits limits) {
        this.inquiries = inquiries;
        this.limits = limits;
        this.perNetwork = new SlidingWindowLimit(5, Duration.ofHours(1), 10_000, clock);
        this.overall = new SlidingWindowLimit(200, Duration.ofHours(1), 1, clock);
    }

    @PostMapping(path = "/api/v1/inquiries", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> submit(@RequestBody SubmitBody body, HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        String network = SlidingWindowLimit.network(request.getRemoteAddr());
        Optional<Duration> wait = perNetwork.tryAcquire(network);
        if (wait.isEmpty()) {
            wait = overall.tryAcquire("all");
            if (wait.isPresent()) {
                perNetwork.release(network);
            }
        }
        if (wait.isPresent()) {
            limits.refused(RequestLimits.Limit.INQUIRY);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", Long.toString(wait.get().toSeconds()))
                    .body(ApiError.of("too_many_requests", "Too many requests."));
        }
        if (body.website() != null && !body.website().isBlank()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", UUID.randomUUID().toString()));
        }
        UUID id = inquiries.submit(new InquiryService.NewInquiry(body.name(), body.organization(), body.phone(),
                body.computers(), body.message(), body.language()));
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id.toString()));
    }

    @GetMapping(path = "/api/v1/inquiries", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@RequestParam(name = "state", required = false) String state,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        Integer size;
        try {
            size = limit == null ? null : Integer.valueOf(limit);
        } catch (NumberFormatException e) {
            return invalid("limit");
        }
        InquiryService.Page page = inquiries.list(state, cursor, size);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", page.items().stream().map(InquiryController::item).toList());
        answer.put("nextCursor", page.next());
        answer.put("open", page.open());
        return ResponseEntity.ok(answer);
    }

    @PatchMapping(path = "/api/v1/inquiries/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> change(@PathVariable("id") String id, @RequestBody StateBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID inquiry;
        try {
            inquiry = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        if (body.revision() == null) {
            return invalid("revision");
        }
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("inquiry routes: not a Platform Operator");
        }
        OperatorActor actor = new OperatorActor(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
        return switch (inquiries.changeState(inquiry, body.state(), body.revision(), actor)) {
            case InquiryService.StateChange.Changed changed -> ResponseEntity.ok(item(changed.inquiry()));
            case InquiryService.StateChange.NotFound n -> notFound();
            case InquiryService.StateChange.Stale s -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("revision_conflict", "Changed by someone else.", "revision",
                            RequestNumber.current()));
        };
    }

    private static Map<String, Object> item(InquiryService.Inquiry i) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", i.id().toString());
        item.put("createdAt", i.createdAt().toString());
        item.put("name", i.name());
        item.put("organization", i.organization());
        item.put("phone", i.phone());
        item.put("computers", i.computers());
        item.put("message", i.message());
        item.put("language", i.language());
        item.put("state", i.state());
        item.put("changedAt", i.changedAt() == null ? null : i.changedAt().toString());
        item.put("changedByName", i.changedByName());
        item.put("revision", i.revision());
        return item;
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

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }
}
