package uz.classguard.audit.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.internal.AuditReading;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code GET /api/v1/audit-events} (SRS §6.3, FR-AUD-003): filters {@code from}, {@code to} (ISO-8601 times),
 * {@code actor}, {@code action}, {@code target}, {@code cursor}, {@code limit}. An empty result is an empty list. A
 * wrong filter value gives 422 with the field.
 */
@RestController
class AuditController {

    private final AuditReading reading;
    private final uz.classguard.audit.internal.AuditChains chains;

    AuditController(AuditReading reading, uz.classguard.audit.internal.AuditChains chains) {
        this.reading = reading;
        this.chains = chains;
    }

    /**
     * FR-AUD-002 main flow 5: the owner sees the present value of the own chain to copy it and keep it outside
     * ClassGuard; a later check against that copy is independent of the operator.
     */
    @GetMapping(path = "/api/v1/audit-chain", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> chain(@AuthenticationPrincipal ConsolePrincipal principal) {
        uz.classguard.audit.internal.AuditChains.Head head = chains.head(principal.organization());
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("position", head.position());
        answer.put("value", head.value());
        answer.put("lastRecordAt", head.lastRecordAt() == null ? null : head.lastRecordAt().toString());
        return ResponseEntity.ok(answer);
    }

    /**
     * FR-AUD-002 alternative flow: the last daily chain check for the Platform Operator; {@code warning} when it found
     * something, did not run in the last two days, or values are not saved outside.
     */
    @GetMapping(path = "/api/v1/platform/audit-check", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> lastCheck() {
        uz.classguard.audit.internal.AuditChains.LastCheck last = chains.lastCheck();
        Instant now = Instant.now();
        java.util.List<String> warnings = new java.util.ArrayList<>();
        if (last.checkedAt() == null || last.checkedAt().isBefore(now.minus(java.time.Duration.ofHours(48)))) {
            warnings.add("check_missing");
        }
        if (last.result() != null && !"success".equals(last.result())) {
            warnings.add("check_failed");
        }
        if ("none".equals(last.details().get("outside"))) {
            warnings.add("outside_not_configured");
        }
        if ("failed".equals(last.anchorResult())) {
            warnings.add("outside_save_failed");
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("checkedAt", last.checkedAt() == null ? null : last.checkedAt().toString());
        answer.put("result", last.result());
        answer.put("details", last.details());
        answer.put("lastOutsideSaveAt", last.anchorFinishedAt() == null ? null : last.anchorFinishedAt().toString());
        answer.put("lastOutsideSaveResult", last.anchorResult());
        answer.put("warnings", warnings);
        return ResponseEntity.ok(answer);
    }

    @GetMapping(path = "/api/v1/audit-events", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "actor", required = false) String actor,
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "target", required = false) String target,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit,
            HttpServletRequest request) {
        AuditReading.Filter filter = new AuditReading.Filter(time(from, "from"), time(to, "to"), uuid(actor, "actor"),
                action, uuid(target, "target"), number(cursor, "cursor"),
                limit == null ? null : Math.toIntExact(number(limit, "limit")));
        AuditReading.Page page = reading.read(principal, filter, RequestNumber.current(), request.getRemoteAddr());
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", page.items().stream().map(AuditController::item).toList());
        answer.put("nextCursor", page.nextCursor() == null ? null : page.nextCursor().toString());
        answer.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(answer);
    }

    /**
     * Device map 13.9: the filtered audit log as a CSV file (UTF-8 with a byte order mark, so spreadsheet programs
     * read it correctly). {@code data.export} by the route, {@code audit.read} checked here (403 like the route).
     * Values that start like a formula are written as text (AC-14.3). 422 {@code export_too_large} above
     * {@value AuditReading#MAX_EXPORT} records.
     */
    @GetMapping(path = "/api/v1/audit-export", produces = "text/csv")
    ResponseEntity<?> export(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "actor", required = false) String actor,
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "target", required = false) String target,
            HttpServletRequest request) {
        if (!principal.permissions().contains("audit.read")) {
            return ResponseEntity.status(403).contentType(MediaType.APPLICATION_JSON)
                    .body(ApiError.of("permission_missing", "Not permitted."));
        }
        AuditReading.Filter filter = new AuditReading.Filter(time(from, "from"), time(to, "to"), uuid(actor, "actor"),
                action, uuid(target, "target"), null, null);
        List<AuditReading.Entry> entries;
        try {
            entries = reading.export(principal, filter, RequestNumber.current(), request.getRemoteAddr());
        } catch (AuditReading.ExportTooLarge e) {
            return ResponseEntity.unprocessableContent().contentType(MediaType.APPLICATION_JSON)
                    .body(new ApiError("export_too_large", "More than " + AuditReading.MAX_EXPORT
                            + " records match; narrow the filter.", "from", RequestNumber.current()));
        }
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("time,actor_kind,actor_name,actor_id,action,result,target_kind,target_name,target_id,address,"
                + "position,chain_value\r\n");
        for (AuditReading.Entry e : entries) {
            csv.append(Csv.row(e.time().toString(), e.actorKind(), e.actorName(), text(e.actorId()), e.action(),
                    e.result(), e.targetKind(), e.targetName(), text(e.targetId()), e.address(),
                    Long.toString(e.position()), e.chainValue()));
        }
        String name = "audit-" + java.time.LocalDate.now(java.time.ZoneOffset.UTC) + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .header("Content-Disposition", "attachment; filename=\"" + name + "\"")
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .body(csv.toString());
    }

    /** Device map 13.7: security events of the last {@code days} (default 7, at most 90). */
    @GetMapping(path = "/api/v1/security-events", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> security(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "days", required = false) String days, HttpServletRequest request) {
        int n = days == null ? 7 : Math.toIntExact(Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE,
                number(days, "days"))));
        AuditReading.SecuritySummary summary = reading.security(principal, n, RequestNumber.current(),
                request.getRemoteAddr());
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("days", summary.days());
        answer.put("since", summary.since().toString());
        answer.put("counts", summary.counts());
        answer.put("recent", summary.recent().stream().map(AuditController::item).toList());
        return ResponseEntity.ok(answer);
    }

    private static String text(UUID id) {
        return id == null ? null : id.toString();
    }

    private static Map<String, Object> item(AuditReading.Entry e) {
        Map<String, Object> actor = new LinkedHashMap<>();
        actor.put("kind", e.actorKind());
        actor.put("id", e.actorId() == null ? null : e.actorId().toString());
        actor.put("name", e.actorName());
        Map<String, Object> target = new LinkedHashMap<>();
        target.put("kind", e.targetKind());
        target.put("id", e.targetId() == null ? null : e.targetId().toString());
        target.put("name", e.targetName());
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", e.id().toString());
        item.put("time", e.time().toString());
        item.put("actor", actor);
        item.put("action", e.action());
        item.put("target", target);
        item.put("result", e.result());
        item.put("address", e.address());
        item.put("chainValue", e.chainValue());
        return item;
    }

    private static Instant time(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw new AuditReading.InvalidFilter(field);
        }
    }

    private static UUID uuid(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new AuditReading.InvalidFilter(field);
        }
    }

    private static Long number(String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            long n = Long.parseLong(value);
            if (field.equals("limit") && (n < Integer.MIN_VALUE || n > Integer.MAX_VALUE)) {
                throw new AuditReading.InvalidFilter(field);
            }
            return n;
        } catch (NumberFormatException e) {
            throw new AuditReading.InvalidFilter(field);
        }
    }

    @ExceptionHandler(AuditReading.InvalidFilter.class)
    ResponseEntity<ApiError> invalid(AuditReading.InvalidFilter e) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", e.field(),
                RequestNumber.current()));
    }
}
