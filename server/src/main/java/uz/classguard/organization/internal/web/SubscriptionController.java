package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.SubscriptionService;
import uz.classguard.organization.internal.SubscriptionService.Change;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.SlidingWindowLimit;

/**
 * Map section 17, subscription and licensing (D-218 to D-221).
 * <ul>
 * <li>{@code GET /api/v1/subscription}: any user; the state of the own subscription and the computers counted.</li>
 * <li>{@code GET /api/v1/subscription/history}: owner; events and invoices.</li>
 * <li>{@code POST /api/v1/subscription/activation} {@code {code}}: owner; 200 with the new state, 422
 * {@code code_refused} for an unknown, used, cancelled or expired code (one answer), 429 past 10 tries an hour.</li>
 * <li>Platform Operator: {@code GET/POST /api/v1/subscription-plans}, {@code PUT /api/v1/subscription-plans/{id}}
 * (with {@code revision}); {@code GET /api/v1/subscriptions} (overview and usage); {@code GET/POST
 * /api/v1/organizations/{id}/subscription} (detail; apply a plan); {@code POST .../activation-codes} (the code is in
 * the answer once), {@code DELETE .../activation-codes/{codeId}}; {@code POST .../invoices}, {@code POST
 * .../invoices/{invoiceId}/payment}, {@code POST .../invoices/{invoiceId}/cancellation} (with {@code revision}).
 * 404 {@code not_found} with the field naming what is missing; 409 {@code plan_archived}, {@code state_conflict},
 * {@code revision_conflict}, {@code name_used}.</li>
 * </ul>
 */
@RestController
class SubscriptionController {

    record PlanBody(String name, Integer deviceLimit, Integer periodDays, Long priceUzs, Boolean archived,
            Long revision) {
    }

    record ActivateBody(String planId, Integer periods, String note) {
    }

    record CodeBody(String planId, Integer periods) {
    }

    record InvoiceBody(String planId, Integer periods, Long amountUzs) {
    }

    record PaymentBody(String method, String reference, Long revision) {
    }

    record RevisionBody(Long revision) {
    }

    record OrderBody(Integer computers, Integer months) {
    }

    /** {@link #toString()} hides the code. */
    record RedeemBody(String code) {
        @Override
        public String toString() {
            return "RedeemBody[code hidden]";
        }
    }

    private final SubscriptionService subscriptions;
    private final SlidingWindowLimit redeemTries;

    @org.springframework.beans.factory.annotation.Autowired
    SubscriptionController(SubscriptionService subscriptions) {
        this(subscriptions, Clock.systemUTC());
    }

    SubscriptionController(SubscriptionService subscriptions, Clock clock) {
        this.subscriptions = subscriptions;
        this.redeemTries = new SlidingWindowLimit(10, Duration.ofHours(1), 10_000, clock);
    }

    // ------------------------------------------------------------------------------------------ organization

    @GetMapping(path = "/api/v1/subscription", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> own(@AuthenticationPrincipal ConsolePrincipal user) {
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        return ResponseEntity.ok(status(subscriptions.status(user.organization())));
    }

    @GetMapping(path = "/api/v1/subscription/history", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> ownHistory(@AuthenticationPrincipal ConsolePrincipal user) {
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        SubscriptionService.OwnHistory history = subscriptions.ownHistory(user.organization());
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("events", history.events().stream().map(SubscriptionController::event).toList());
        answer.put("invoices", history.invoices().stream().map(SubscriptionController::invoice).toList());
        return ResponseEntity.ok(answer);
    }

    @PostMapping(path = "/api/v1/subscription/activation", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> redeem(@RequestBody RedeemBody body, @AuthenticationPrincipal ConsolePrincipal user,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        Optional<Duration> wait = redeemTries.tryAcquire(user.actor().toString());
        if (wait.isPresent()) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", Long.toString(wait.get().toSeconds()))
                    .body(ApiError.of("too_many_requests", "Too many tries. Try again later."));
        }
        return switch (subscriptions.redeem(user.organization(), body.code(), user.actor(), user.actorName(),
                request.getRemoteAddr(), RequestNumber.current())) {
            case SubscriptionService.Redemption.Done done -> {
                Map<String, Object> answer = new LinkedHashMap<>(status(done.status()));
                answer.put("activatedPlan", done.planName());
                yield ResponseEntity.ok(answer);
            }
            case SubscriptionService.Redemption.Refused r -> ResponseEntity.unprocessableContent()
                    .body(new ApiError("code_refused", "This activation code is not valid.", "code",
                            RequestNumber.current()));
        };
    }

    /** D-285: the price of N computers for M months now (5,000 UZS per computer and month). */
    @GetMapping(path = "/api/v1/subscription/quote", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> quote(@RequestParam(name = "computers", required = false) String computers,
            @RequestParam(name = "months", required = false) String months,
            @AuthenticationPrincipal ConsolePrincipal user) {
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        return ResponseEntity.ok(quote(subscriptions.quote(user.organization(), number(computers, "computers"),
                number(months, "months"))));
    }

    /** D-285: the owner's order becomes an invoice to pay online. */
    @PostMapping(path = "/api/v1/subscription/invoices", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> order(@RequestBody OrderBody body, @AuthenticationPrincipal ConsolePrincipal user,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        return switch (subscriptions.order(user.organization(), body.computers(), body.months(), user.actor(),
                user.actorName(), request.getRemoteAddr(), RequestNumber.current())) {
            case SubscriptionService.Order.Done done -> ResponseEntity.status(HttpStatus.CREATED)
                    .body(invoice(done.invoice()));
            case SubscriptionService.Order.BelowUsed b -> ResponseEntity.unprocessableContent()
                    .body(new ApiError("below_devices_used", "At least " + b.used()
                            + " computers are enrolled; order at least that many.", "computers",
                            RequestNumber.current()));
            case SubscriptionService.Order.TooManyOpen t -> conflict("too_many_open_invoices",
                    "Pay or cancel an open invoice first.", null);
        };
    }

    /** D-285: the owner cancels an own open per-computer invoice. */
    @PostMapping(path = "/api/v1/subscription/invoices/{id}/cancellation")
    ResponseEntity<?> cancelOrder(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal user,
            HttpServletRequest request) {
        if (user == null || user.organization() == null) {
            return notFound("organization");
        }
        Optional<UUID> invoiceId = uuid(id);
        if (invoiceId.isEmpty()) {
            return notFound("invoice");
        }
        return switch (subscriptions.cancelOrder(user.organization(), invoiceId.get(), user.actor(), user.actorName(),
                request.getRemoteAddr(), RequestNumber.current())) {
            case Change.Done d -> ResponseEntity.noContent().build();
            case Change.NotFound n -> notFound("invoice");
            case Change.Conflict c -> conflict("state_conflict", "This invoice is no longer open.", null);
            default -> throw new IllegalStateException("cancel order");
        };
    }

    private static Integer number(String value, String field) {
        if (value == null || !value.matches("[0-9]{1,6}")) {
            throw new InvalidInput(field);
        }
        return Integer.valueOf(value);
    }

    private static Map<String, Object> quote(SubscriptionService.Quote q) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("computers", q.computers());
        m.put("months", q.months());
        m.put("pricePerComputerMonthUzs", q.pricePerComputerMonthUzs());
        m.put("monthsUzs", q.monthsUzs());
        m.put("addedUzs", q.addedUzs());
        m.put("addedDays", q.addedDays());
        m.put("amountUzs", q.amountUzs());
        m.put("minimumComputers", q.minimumComputers());
        m.put("startsAt", text(q.startsAt()));
        m.put("endsAt", text(q.endsAt()));
        return m;
    }

    // ------------------------------------------------------------------------------------------ plans

    @GetMapping(path = "/api/v1/subscription-plans", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> plans() {
        return ResponseEntity.ok(Map.of("items", subscriptions.plans().stream().map(SubscriptionController::plan)
                .toList()));
    }

    @PostMapping(path = "/api/v1/subscription-plans", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> createPlan(@RequestBody PlanBody body, @AuthenticationPrincipal ConsolePrincipal operator,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return switch (subscriptions.createPlan(new SubscriptionService.PlanInput(body.name(), body.deviceLimit(),
                body.periodDays(), body.priceUzs(), false), actor(operator, request))) {
            case SubscriptionService.PlanChange.Done done -> ResponseEntity.status(HttpStatus.CREATED)
                    .body(plan(done.plan()));
            case SubscriptionService.PlanChange.NameUsed u -> conflict("name_used", "A plan with this name exists.",
                    "name");
            default -> throw new IllegalStateException("plan creation: unexpected result");
        };
    }

    @PutMapping(path = "/api/v1/subscription-plans/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changePlan(@PathVariable("id") String id, @RequestBody PlanBody body,
            @AuthenticationPrincipal ConsolePrincipal operator, HttpServletRequest request) {
        Optional<UUID> plan = uuid(id);
        if (plan.isEmpty()) {
            return notFound("plan");
        }
        if (body == null) {
            return malformed();
        }
        if (body.revision() == null) {
            return invalid("revision");
        }
        return switch (subscriptions.changePlan(plan.get(), new SubscriptionService.PlanInput(body.name(),
                body.deviceLimit(), body.periodDays(), body.priceUzs(), body.archived()), body.revision(),
                actor(operator, request))) {
            case SubscriptionService.PlanChange.Done done -> ResponseEntity.ok(plan(done.plan()));
            case SubscriptionService.PlanChange.NotFound n -> notFound("plan");
            case SubscriptionService.PlanChange.Stale s -> conflict("revision_conflict", "Changed by someone else.",
                    "revision");
            case SubscriptionService.PlanChange.NameUsed u -> conflict("name_used", "A plan with this name exists.",
                    "name");
        };
    }

    // ------------------------------------------------------------------------------------------ operator

    @GetMapping(path = "/api/v1/subscriptions", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> overview() {
        SubscriptionService.Overview o = subscriptions.overview();
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", o.items().stream().map(i -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("organizationId", i.organizationId().toString());
            item.put("name", i.name());
            item.put("signInName", i.signInName());
            item.put("organizationState", i.organizationState());
            item.put("subscription", status(i.status()));
            item.put("openInvoices", i.openInvoices());
            item.put("paidLast365Days", i.paidLast365Days());
            return item;
        }).toList());
        answer.put("byState", o.byState());
        answer.put("devicesUsed", o.devicesUsed());
        answer.put("paidLast30Days", o.paidLast30Days());
        answer.put("paidLast365Days", o.paidLast365Days());
        answer.put("openInvoices", o.openInvoices());
        answer.put("openInvoicesAmount", o.openInvoicesAmount());
        answer.put("truncated", o.truncated());
        return ResponseEntity.ok(answer);
    }

    @GetMapping(path = "/api/v1/organizations/{id}/subscription", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> detail(@PathVariable("id") String id) {
        Optional<UUID> organization = uuid(id);
        if (organization.isEmpty()) {
            return notFound("organization");
        }
        return subscriptions.detail(organization.get()).<ResponseEntity<?>>map(d -> ResponseEntity.ok(detail(d)))
                .orElseGet(() -> notFound("organization"));
    }

    @PostMapping(path = "/api/v1/organizations/{id}/subscription", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> activate(@PathVariable("id") String id, @RequestBody ActivateBody body,
            @AuthenticationPrincipal ConsolePrincipal operator, HttpServletRequest request) {
        Optional<UUID> organization = uuid(id);
        if (organization.isEmpty()) {
            return notFound("organization");
        }
        if (body == null) {
            return malformed();
        }
        Optional<UUID> plan = uuid(body.planId());
        if (plan.isEmpty()) {
            return invalid("planId");
        }
        return answer(subscriptions.activate(organization.get(), plan.get(), body.periods(), body.note(),
                actor(operator, request)));
    }

    @PostMapping(path = "/api/v1/organizations/{id}/activation-codes", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> issueCode(@PathVariable("id") String id, @RequestBody CodeBody body,
            @AuthenticationPrincipal ConsolePrincipal operator, HttpServletRequest request) {
        Optional<UUID> organization = uuid(id);
        if (organization.isEmpty()) {
            return notFound("organization");
        }
        if (body == null) {
            return malformed();
        }
        Optional<UUID> plan = uuid(body.planId());
        if (plan.isEmpty()) {
            return invalid("planId");
        }
        return answer(subscriptions.issueCode(organization.get(), plan.get(), body.periods(),
                actor(operator, request)));
    }

    @DeleteMapping(path = "/api/v1/organizations/{id}/activation-codes/{codeId}",
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> cancelCode(@PathVariable("id") String id, @PathVariable("codeId") String codeId,
            @AuthenticationPrincipal ConsolePrincipal operator, HttpServletRequest request) {
        Optional<UUID> organization = uuid(id);
        Optional<UUID> code = uuid(codeId);
        if (organization.isEmpty()) {
            return notFound("organization");
        }
        if (code.isEmpty()) {
            return notFound("code");
        }
        return answer(subscriptions.cancelCode(organization.get(), code.get(), actor(operator, request)));
    }

    @PostMapping(path = "/api/v1/organizations/{id}/invoices", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> issueInvoice(@PathVariable("id") String id, @RequestBody InvoiceBody body,
            @AuthenticationPrincipal ConsolePrincipal operator, HttpServletRequest request) {
        Optional<UUID> organization = uuid(id);
        if (organization.isEmpty()) {
            return notFound("organization");
        }
        if (body == null) {
            return malformed();
        }
        Optional<UUID> plan = uuid(body.planId());
        if (plan.isEmpty()) {
            return invalid("planId");
        }
        return answer(subscriptions.issueInvoice(organization.get(), plan.get(), body.periods(), body.amountUzs(),
                actor(operator, request)));
    }

    @PostMapping(path = "/api/v1/organizations/{id}/invoices/{invoiceId}/payment",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> pay(@PathVariable("id") String id, @PathVariable("invoiceId") String invoiceId,
            @RequestBody PaymentBody body, @AuthenticationPrincipal ConsolePrincipal operator,
            HttpServletRequest request) {
        Optional<UUID> organization = uuid(id);
        Optional<UUID> invoice = uuid(invoiceId);
        if (organization.isEmpty()) {
            return notFound("organization");
        }
        if (invoice.isEmpty()) {
            return notFound("invoice");
        }
        if (body == null) {
            return malformed();
        }
        if (body.revision() == null) {
            return invalid("revision");
        }
        return answer(subscriptions.recordPayment(organization.get(), invoice.get(), body.method(), body.reference(),
                body.revision(), actor(operator, request)));
    }

    @PostMapping(path = "/api/v1/organizations/{id}/invoices/{invoiceId}/cancellation",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> cancelInvoice(@PathVariable("id") String id, @PathVariable("invoiceId") String invoiceId,
            @RequestBody RevisionBody body, @AuthenticationPrincipal ConsolePrincipal operator,
            HttpServletRequest request) {
        Optional<UUID> organization = uuid(id);
        Optional<UUID> invoice = uuid(invoiceId);
        if (organization.isEmpty()) {
            return notFound("organization");
        }
        if (invoice.isEmpty()) {
            return notFound("invoice");
        }
        if (body == null) {
            return malformed();
        }
        if (body.revision() == null) {
            return invalid("revision");
        }
        return answer(subscriptions.cancelInvoice(organization.get(), invoice.get(), body.revision(),
                actor(operator, request)));
    }

    // ------------------------------------------------------------------------------------------ answers

    private static ResponseEntity<?> answer(Change change) {
        return switch (change) {
            case Change.Done done -> ResponseEntity.ok(detail(done.detail()));
            case Change.CodeIssued issued -> {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("code", issued.code());
                answer.put("issued", code(issued.issued()));
                answer.put("subscription", detail(issued.detail()));
                yield ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(answer);
            }
            case Change.NotFound n -> notFound(n.what());
            case Change.PlanArchived a -> conflict("plan_archived", "This plan is archived.", "planId");
            case Change.Conflict c -> "revision_conflict".equals(c.reason())
                    ? conflict("revision_conflict", "Changed by someone else.", "revision")
                    : conflict("state_conflict", "code_not_open".equals(c.reason())
                            ? "This activation code is no longer open." : "This invoice is no longer open.", null);
        };
    }

    private static Map<String, Object> status(SubscriptionService.Status s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("state", s.state());
        m.put("planName", s.planName());
        m.put("trial", s.trial());
        m.put("deviceLimit", s.deviceLimit());
        m.put("devicesUsed", s.devicesUsed());
        m.put("startsAt", text(s.startsAt()));
        m.put("endsAt", text(s.endsAt()));
        m.put("blockedFrom", text(s.blockedFrom()));
        m.put("daysLeft", s.daysLeft());
        return m;
    }

    private static Map<String, Object> detail(SubscriptionService.Detail d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("organizationId", d.organizationId().toString());
        m.put("name", d.organizationName());
        m.put("signInName", d.signInName());
        m.put("organizationState", d.organizationState());
        m.put("subscription", status(d.status()));
        m.put("events", d.events().stream().map(SubscriptionController::event).toList());
        m.put("codes", d.codes().stream().map(SubscriptionController::code).toList());
        m.put("invoices", d.invoices().stream().map(SubscriptionController::invoice).toList());
        return m;
    }

    private static Map<String, Object> plan(SubscriptionService.Plan p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id().toString());
        m.put("name", p.name());
        m.put("deviceLimit", p.deviceLimit());
        m.put("periodDays", p.periodDays());
        m.put("priceUzs", p.priceUzs());
        m.put("archived", p.archived());
        m.put("changedAt", text(p.changedAt()));
        m.put("changedByName", p.changedByName());
        m.put("revision", p.revision());
        return m;
    }

    private static Map<String, Object> event(SubscriptionService.Event e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.id().toString());
        m.put("occurredAt", text(e.occurredAt()));
        m.put("kind", e.kind());
        m.put("actorName", e.actorName());
        m.put("planName", e.planName());
        m.put("deviceLimit", e.deviceLimit());
        m.put("endsAt", text(e.endsAt()));
        m.put("amountUzs", e.amountUzs());
        m.put("note", e.note());
        return m;
    }

    private static Map<String, Object> code(SubscriptionService.Code c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.id().toString());
        m.put("planName", c.planName());
        m.put("deviceLimit", c.deviceLimit());
        m.put("periodDays", c.periodDays());
        m.put("state", c.state());
        m.put("createdAt", text(c.createdAt()));
        m.put("createdByName", c.createdByName());
        m.put("expiresAt", text(c.expiresAt()));
        m.put("finishedAt", text(c.finishedAt()));
        m.put("finishedByName", c.finishedByName());
        return m;
    }

    private static Map<String, Object> invoice(SubscriptionService.Invoice i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.id().toString());
        m.put("number", i.number());
        m.put("issuedAt", text(i.issuedAt()));
        m.put("planName", i.planName());
        m.put("deviceLimit", i.deviceLimit());
        m.put("periodDays", i.periodDays());
        m.put("periods", i.periods());
        m.put("amountUzs", i.amountUzs());
        m.put("state", i.state());
        m.put("issuedByName", i.issuedByName());
        m.put("paidAt", text(i.paidAt()));
        m.put("paymentMethod", i.paymentMethod());
        m.put("paymentReference", i.paymentReference());
        m.put("finishedAt", text(i.finishedAt()));
        m.put("finishedByName", i.finishedByName());
        m.put("revision", i.revision());
        m.put("perComputer", i.perComputer());
        return m;
    }

    private static String text(Instant t) {
        return t == null ? null : t.toString();
    }

    private static OperatorActor actor(ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("subscription routes: not a Platform Operator");
        }
        return new OperatorActor(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
    }

    private static Optional<UUID> uuid(String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @ExceptionHandler(InvalidInput.class)
    ResponseEntity<ApiError> invalidInput(InvalidInput e) {
        return invalid(e.field());
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    private static ResponseEntity<ApiError> notFound(String what) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("not_found", "Not found.", what,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> conflict(String code, String message, String field) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(code, message, field,
                RequestNumber.current()));
    }
}
