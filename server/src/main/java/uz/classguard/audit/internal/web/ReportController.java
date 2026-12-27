package uz.classguard.audit.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.audit.internal.Reports;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.ServerText;

/** Map section 15: the report catalog, a report as JSON or CSV, scheduled reports and their stored runs. */
@RestController
class ReportController {

    private final Reports reports;

    ReportController(Reports reports) {
        this.reports = reports;
    }

    @GetMapping(path = "/api/v1/reports", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> catalog(@AuthenticationPrincipal ConsolePrincipal principal) {
        String language = reports.language(principal);
        List<Map<String, Object>> items = reports.catalog(principal).stream().map(s -> entry(s, language)).toList();
        return Map.of("items", items, "canExport", principal.permissions().contains("data.export"),
                "canSchedule", principal.scope().organizationWide() && principal.organization() != null);
    }

    @GetMapping(path = "/api/v1/reports/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> build(@PathVariable("id") String id, @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        Optional<Reports.Built> built = reports.build(principal, id, time(from, "from"), time(to, "to"));
        if (built.isEmpty()) {
            return notFound();
        }
        Reports.Built b = built.get();
        Map<String, Object> answer = new LinkedHashMap<>(entry(b.source(), b.language()));
        answer.put("from", b.from() == null ? null : b.from().toString());
        answer.put("to", b.to() == null ? null : b.to().toString());
        answer.put("generatedAt", b.generatedAt().toString());
        answer.put("sections", b.sections().stream().map(s -> {
            Map<String, Object> section = new LinkedHashMap<>();
            section.put("title", s.title());
            section.put("columns", s.columns());
            section.put("rows", s.rows());
            return section;
        }).toList());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    /** 15.9: {@code data.export} by the route; the report's permission here (404 without it, like reading). */
    @GetMapping(path = "/api/v1/reports/{id}/export", produces = "text/csv")
    ResponseEntity<?> export(@PathVariable("id") String id, @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        Optional<Reports.Built> built = reports.build(principal, id, time(from, "from"), time(to, "to"));
        if (built.isEmpty()) {
            return notFound();
        }
        reports.exported(principal, built.get(), RequestNumber.current(), request.getRemoteAddr());
        return csv(Reports.csv(built.get()), id + "-" + built.get().generatedAt().toString().substring(0, 10));
    }

    @GetMapping(path = "/api/v1/report-schedules", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> schedules(@AuthenticationPrincipal ConsolePrincipal principal) {
        return Map.of("items", reports.schedules(principal).stream().map(ReportController::schedule).toList());
    }

    record ScheduleBody(String reportId, String frequency, Integer periodDays, List<String> recipients) {
    }

    record RecipientsBody(List<String> recipients) {
    }

    @PostMapping(path = "/api/v1/report-schedules", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(@RequestBody ScheduleBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return invalid("reportId");
        }
        Optional<List<UUID>> recipients = uuids(body.recipients());
        if (recipients.isEmpty()) {
            return invalid("recipients");
        }
        return switch (reports.createSchedule(principal, body.reportId(), body.frequency(), body.periodDays(),
                recipients.get(), RequestNumber.current(), request.getRemoteAddr())) {
            case Reports.Result.Created c -> ResponseEntity.status(201).body(schedule(c.schedule()));
            case Reports.Result.Invalid i -> invalid(i.field());
            case Reports.Result.MailOff m -> mailOff();
            case Reports.Result.Forbidden f -> ResponseEntity.status(403)
                    .body(ApiError.of("permission_missing", "Not permitted."));
            case Reports.Result.Full f -> ResponseEntity.status(409).body(ApiError.of("too_many_schedules",
                    "An organization has at most 50 report schedules."));
            default -> notFound();
        };
    }

    /** D-237: replaces the recipients of a schedule (data.export and the report's permission). */
    @PatchMapping(path = "/api/v1/report-schedules/{id}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> changeRecipients(@PathVariable("id") String id, @RequestBody RecipientsBody body,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        UUID target = uuid(id);
        if (target == null) {
            return notFound();
        }
        Optional<List<UUID>> recipients = uuids(body == null ? null : body.recipients());
        if (body == null || body.recipients() == null || recipients.isEmpty()) {
            return invalid("recipients");
        }
        return switch (reports.changeRecipients(principal, target, recipients.get(), RequestNumber.current(),
                request.getRemoteAddr())) {
            case Reports.Result.Changed c -> ResponseEntity.ok(schedule(c.schedule()));
            case Reports.Result.Invalid i -> invalid(i.field());
            case Reports.Result.MailOff m -> mailOff();
            case Reports.Result.Forbidden f -> ResponseEntity.status(403)
                    .body(ApiError.of("permission_missing", "Not permitted."));
            default -> notFound();
        };
    }

    /** D-237: the users who may get a report by e-mail, and whether the organization's e-mail is on. */
    @GetMapping(path = "/api/v1/report-recipients", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> recipientChoice(@RequestParam(name = "reportId", required = false) String reportId,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        Reports.RecipientChoice choice = reports.recipientChoice(principal, reportId);
        return Map.of("emailAvailable", choice.emailAvailable(), "users", choice.users().stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.id().toString());
            m.put("name", u.name());
            return m;
        }).toList());
    }

    @DeleteMapping(path = "/api/v1/report-schedules/{id}")
    ResponseEntity<?> remove(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID target = uuid(id);
        if (target == null) {
            return notFound();
        }
        return reports.removeSchedule(principal, target, RequestNumber.current(), request.getRemoteAddr())
                instanceof Reports.Result.Removed ? ResponseEntity.noContent().build() : notFound();
    }

    @GetMapping(path = "/api/v1/report-runs", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> runs(@AuthenticationPrincipal ConsolePrincipal principal) {
        String language = reports.language(principal);
        return Map.of("items", reports.runs(principal).stream().map(r -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", r.id().toString());
            item.put("scheduleId", r.scheduleId() == null ? null : r.scheduleId().toString());
            item.put("reportId", r.reportId());
            item.put("title", reports.source(r.reportId()).map(s -> ServerText.of(language, s.title()))
                    .orElse(r.reportId()));
            item.put("from", r.from() == null ? null : r.from().toString());
            item.put("to", r.to() == null ? null : r.to().toString());
            item.put("generatedAt", r.generatedAt().toString());
            item.put("rows", r.rows());
            return item;
        }).toList());
    }

    @GetMapping(path = "/api/v1/report-runs/{id}/content", produces = "text/csv")
    ResponseEntity<?> runContent(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID target = uuid(id);
        Optional<String> content = target == null ? Optional.empty()
                : reports.runContent(principal, target, RequestNumber.current(), request.getRemoteAddr());
        return content.isEmpty() ? notFound() : csv(content.get(), "report-run-" + target);
    }

    private static ResponseEntity<?> csv(String content, String name) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header("Content-Disposition", "attachment; filename=\"" + name + ".csv\"")
                .cacheControl(CacheControl.noStore()).body(content);
    }

    /** A catalog entry, its title and description in the organization's language (D-236). */
    private static Map<String, Object> entry(ReportSource s, String language) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id());
        m.put("title", ServerText.of(language, s.title()));
        m.put("description", ServerText.of(language, s.description()));
        m.put("permission", s.permission());
        m.put("periodic", s.periodic());
        return m;
    }

    private static Map<String, Object> schedule(Reports.Schedule s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id().toString());
        m.put("reportId", s.reportId());
        m.put("frequency", s.frequency());
        m.put("periodDays", s.periodDays());
        m.put("nextRunAt", s.nextRunAt().toString());
        m.put("createdAt", s.createdAt().toString());
        m.put("createdByName", s.createdByName());
        m.put("recipients", s.recipients().stream().map(r -> {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("id", r.id().toString());
            one.put("name", r.name());
            one.put("receives", r.receives());
            return one;
        }).toList());
        return m;
    }

    private static ResponseEntity<ApiError> mailOff() {
        return ResponseEntity.status(409).body(ApiError.of("email_not_available",
                "The organization's e-mail is not set up or is turned off."));
    }

    /** The ids, or empty when one is not an id; null means none. */
    private static Optional<List<UUID>> uuids(List<String> values) {
        if (values == null) {
            return Optional.of(List.of());
        }
        if (values.size() > 100) {
            return Optional.empty();
        }
        List<UUID> out = new java.util.ArrayList<>();
        for (String v : values) {
            UUID id = uuid(v);
            if (id == null) {
                return Optional.empty();
            }
            out.add(id);
        }
        return Optional.of(out);
    }

    private static Instant time(String value, String field) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw new Reports.InvalidPeriod(field);
        }
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(404).body(ApiError.of("not_found", "Not found."));
    }

    private static ResponseEntity<?> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    @ExceptionHandler(Reports.InvalidPeriod.class)
    ResponseEntity<?> invalidPeriod(Reports.InvalidPeriod e) {
        return invalid(e.field());
    }
}
