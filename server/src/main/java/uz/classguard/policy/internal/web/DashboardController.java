package uz.classguard.policy.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.api.FleetStatistics;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.policy.internal.Dashboard;

/**
 * Dashboard routes (map section 14, D-209 to D-212). Every console user of an organization may call them; each
 * section is answered only with its permission ({@code null} otherwise).
 * <ul>
 * <li>{@code GET /api/v1/dashboard}: the numbers.</li>
 * <li>{@code GET /api/v1/dashboard/history?days=30|90|365}: daily lines (empty for a reader limited to rooms or without
 * {@code device.read}).</li>
 * <li>{@code GET/PUT /api/v1/me/dashboard-widgets}: the widgets the user chose (PUT with revision; 409
 * {@code revision_conflict}).</li>
 * <li>{@code GET /api/v1/dashboard/export?report=...&days=...}: one report as CSV (UTF-8 with byte order mark), 403
 * without its permission; recorded as {@code dashboard.exported}.</li>
 * </ul>
 */
@RestController
class DashboardController {

    record WidgetsBody(List<String> widgets, Long revision) {
    }

    private final Dashboard dashboard;

    DashboardController(Dashboard dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping(path = "/api/v1/dashboard", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> overview(@RequestParam(name = "branchId", required = false) String branchId,
            @RequestParam(name = "roomId", required = false) String roomId,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        if (principal == null || principal.organization() == null) {
            return forbidden();
        }
        FleetStatistics.Place place = place(branchId, roomId);
        if (place == null) {
            return invalid(roomId != null && uuid(roomId) == null ? "roomId" : "branchId");
        }
        Dashboard.Overview o = dashboard.overview(principal, place);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("serverTime", o.serverTime().toString());
        FleetStatistics.Fleet f = o.fleet();
        answer.put("devices", f == null ? null : devices(f.devices()));
        answer.put("organization", f == null ? null : structure(f.structure()));
        answer.put("connections", f == null ? null : connections(f.connections()));
        answer.put("security", f == null ? null : security(f.security()));
        answer.put("applications", f == null ? null : applications(f.applications()));
        answer.put("compliance", o.compliance() == null ? null : compliance(o.compliance()));
        answer.put("webFiltering", o.webFiltering() == null ? null : webFiltering(o.webFiltering()));
        answer.put("history", o.history());
        return ok(answer);
    }

    @GetMapping(path = "/api/v1/dashboard/history", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> history(@RequestParam(name = "days", required = false, defaultValue = "30") String days,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        if (principal == null || principal.organization() == null) {
            return forbidden();
        }
        Integer n = number(days);
        if (n == null || !Dashboard.HISTORY_DAYS.contains(n)) {
            return invalid("days");
        }
        List<Map<String, Object>> items = dashboard.history(principal, n).stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("day", d.day().toString());
            m.put("devices", d.devices());
            m.put("active", d.active());
            m.put("online", d.online());
            m.put("seenLastDay", d.seenLastDay());
            m.put("openCritical", d.openCritical());
            m.put("openWarning", d.openWarning());
            m.put("devicesUnwanted", d.devicesUnwanted());
            m.put("rulesCurrent", d.rulesCurrent());
            m.put("rulesTotal", d.rulesTotal());
            return m;
        }).toList();
        return ok(Map.of("days", n, "items", items));
    }

    @GetMapping(path = "/api/v1/me/dashboard-widgets", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> widgets(@AuthenticationPrincipal ConsolePrincipal principal) {
        if (principal == null || principal.organization() == null) {
            return forbidden();
        }
        return ok(widgets(dashboard.widgets(principal)));
    }

    @PutMapping(path = "/api/v1/me/dashboard-widgets", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> saveWidgets(@RequestBody WidgetsBody body, @AuthenticationPrincipal ConsolePrincipal principal) {
        if (principal == null || principal.organization() == null) {
            return forbidden();
        }
        if (body == null) {
            return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
        }
        return switch (dashboard.saveWidgets(principal, body.widgets(), body.revision())) {
            case Dashboard.Saved.Done d -> ok(widgets(d.widgets()));
            case Dashboard.Saved.Conflict c -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("revision_conflict", "Changed meanwhile.", "revision", RequestNumber.current()));
            case Dashboard.Saved.Invalid i -> invalid(i.field());
        };
    }

    @GetMapping(path = "/api/v1/dashboard/export")
    ResponseEntity<?> export(@RequestParam(name = "report", required = false) String report,
            @RequestParam(name = "days", required = false, defaultValue = "30") String days,
            @RequestParam(name = "branchId", required = false) String branchId,
            @RequestParam(name = "roomId", required = false) String roomId,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() == null) {
            return forbidden();
        }
        if (report == null || !Dashboard.REPORTS.contains(report)) {
            return invalid("report");
        }
        Integer n = number(days);
        if (n == null || !Dashboard.HISTORY_DAYS.contains(n)) {
            return invalid("days");
        }
        FleetStatistics.Place place = place(branchId, roomId);
        if (place == null) {
            return invalid(roomId != null && uuid(roomId) == null ? "roomId" : "branchId");
        }
        return dashboard.export(principal, report, n, place, RequestNumber.current(), request.getRemoteAddr())
                .<ResponseEntity<?>>map(t -> {
                    StringBuilder csv = new StringBuilder("\uFEFF");
                    csv.append(row(t.columns()));
                    t.rows().forEach(r -> csv.append(row(r)));
                    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"classguard-" + t.name()
                                    + ".csv\"")
                            .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                            .body(csv.toString());
                }).orElseGet(DashboardController::forbidden);
    }

    // ---------------------------------------------------------------- answers

    /** One CSV line; a text that a spreadsheet would read as a formula starts with an apostrophe. */
    static String row(List<String> values) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            String v = values.get(i) == null ? "" : values.get(i);
            if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+")) {
                v = "'" + v;
            }
            if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
                v = "\"" + v.replace("\"", "\"\"") + "\"";
            }
            b.append(v);
        }
        return b.append("\r\n").toString();
    }

    private static Map<String, Object> devices(FleetStatistics.Devices d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", d.total());
        m.put("byState", d.byState());
        m.put("byOs", d.byOs());
        m.put("byOwnership", d.byOwnership());
        m.put("agentVersions", counts(d.agentVersions()));
        return m;
    }

    private static Map<String, Object> structure(FleetStatistics.Structure s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("branches", s.branches());
        m.put("rooms", s.rooms());
        m.put("departments", s.departments());
        m.put("groups", s.groups());
        m.put("devicesWithoutRoom", s.devicesWithoutRoom());
        return m;
    }

    private static Map<String, Object> connections(FleetStatistics.Connections c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("online", c.online());
        m.put("offline", c.offline());
        m.put("neverConnected", c.neverConnected());
        m.put("seenLast24Hours", c.seenLast24Hours());
        m.put("seenLast7Days", c.seenLast7Days());
        return m;
    }

    private static Map<String, Object> security(FleetStatistics.Security s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("suspectedCopies", s.suspectedCopies());
        m.put("keyProtection", s.keyProtection());
        m.put("openCritical", s.openCritical());
        m.put("openWarning", s.openWarning());
        m.put("openAlertsByKind", s.openAlertsByKind());
        m.put("revokedLast30Days", s.revokedLast30Days());
        m.put("devicesWithUnwanted", s.devicesWithUnwanted());
        return m;
    }

    private static Map<String, Object> applications(FleetStatistics.Applications a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("devicesWithInventory", a.devicesWithInventory());
        m.put("distinctPrograms", a.distinctPrograms());
        m.put("topPrograms", counts(a.topPrograms()));
        m.put("unwantedPatterns", a.unwantedPatterns());
        m.put("devicesWithUnwanted", a.devicesWithUnwanted());
        m.put("topUnwanted", counts(a.topUnwanted()));
        return m;
    }

    private static Map<String, Object> compliance(Dashboard.ComplianceStats c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", c.total());
        m.put("states", c.states());
        m.put("branches", c.branches().stream().map(b -> Map.<String, Object>of("id", b.branch().toString(),
                "name", b.name() == null ? "" : b.name(), "current", b.current(), "total", b.total())).toList());
        return m;
    }

    private static Map<String, Object> webFiltering(Dashboard.WebFiltering w) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ruleSets", w.ruleSets());
        m.put("published", w.published());
        m.put("archived", w.archived());
        m.put("modes", w.modes());
        m.put("domains", w.domains());
        m.put("pages", w.pages());
        m.put("assignments", w.assignments());
        m.put("roomsWithTimetable", w.roomsWithTimetable());
        m.put("lessons", w.lessons());
        m.put("devicesWithRules", w.devicesWithRules());
        m.put("devicesWithoutRules", w.devicesWithoutRules());
        m.put("topSets", w.topSets().stream().map(u -> Map.<String, Object>of("id", u.id().toString(),
                "name", u.name(), "devices", u.devices())).toList());
        return m;
    }

    private static List<Map<String, Object>> counts(List<FleetStatistics.Count> counts) {
        return counts.stream().map(c -> Map.<String, Object>of("name", c.name(), "devices", c.devices())).toList();
    }

    private static Map<String, Object> widgets(Dashboard.Widgets w) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("widgets", w.widgets());
        m.put("available", Dashboard.WIDGETS);
        m.put("chosen", w.chosen());
        m.put("revision", w.revision());
        return m;
    }

    /**
     * The place of {@code branchId} and {@code roomId} (D-250): a room wins over its branch, as on the monitoring page;
     * null when an id is not a UUID.
     */
    static FleetStatistics.Place place(String branchId, String roomId) {
        java.util.UUID branch = branchId == null || branchId.isEmpty() ? null : uuid(branchId);
        java.util.UUID room = roomId == null || roomId.isEmpty() ? null : uuid(roomId);
        if ((branch == null && branchId != null && !branchId.isEmpty())
                || (room == null && roomId != null && !roomId.isEmpty())) {
            return null;
        }
        return room != null ? new FleetStatistics.Place(null, room) : new FleetStatistics.Place(branch, null);
    }

    private static java.util.UUID uuid(String value) {
        try {
            java.util.UUID u = java.util.UUID.fromString(value);
            return u.toString().equals(value.toLowerCase(java.util.Locale.ROOT)) ? u : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Integer number(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static ResponseEntity<?> ok(Object body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field, RequestNumber.current()));
    }

    private static ResponseEntity<?> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiError.of("forbidden", "Not allowed."));
    }

    /** Route rules of this controller: any console session; the sections check their permissions. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.session("GET", "/api/v1/dashboard"),
                    RouteRule.session("GET", "/api/v1/dashboard/history"),
                    RouteRule.session("GET", "/api/v1/dashboard/export"),
                    RouteRule.session("GET", "/api/v1/me/dashboard-widgets"),
                    RouteRule.session("PUT", "/api/v1/me/dashboard-widgets"));
        }
    }
}
