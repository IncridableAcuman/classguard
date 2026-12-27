package uz.classguard.organization.internal.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.platform.api.ServerLog;

/**
 * {@code GET /api/v1/operations/log} (Platform Operator, service.view; map 18.9, D-266): the newest log lines of this
 * server, newest first. Parameters, all optional: {@code level} (ERROR, WARN, INFO, DEBUG, TRACE: that level and
 * higher), {@code text} (in the message or logger name, at most 200 characters), {@code request} (one request
 * number), {@code before} (a line number, for older pages), {@code limit} (1 to 500, default 200). 422
 * {@code invalid_value} names a wrong parameter.
 */
@RestController
class ServerLogController {

    static final Set<String> LEVELS = Set.of("ERROR", "WARN", "INFO", "DEBUG", "TRACE");

    private final ServerLog log;

    ServerLogController(ServerLog log) {
        this.log = log;
    }

    @GetMapping(path = "/api/v1/operations/log", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> read(@RequestParam(name = "level", required = false) String level,
            @RequestParam(name = "text", required = false) String text,
            @RequestParam(name = "request", required = false) String request,
            @RequestParam(name = "before", required = false) String before,
            @RequestParam(name = "limit", required = false) String limit) {
        if (level != null && !level.isEmpty() && !LEVELS.contains(level)) {
            return invalid("level");
        }
        if (text != null && text.length() > 200) {
            return invalid("text");
        }
        if (request != null && (request.length() > 100 || !request.matches("[A-Za-z0-9_.:-]*"))) {
            return invalid("request");
        }
        Long beforeNumber = null;
        if (before != null && !before.isEmpty()) {
            beforeNumber = number(before);
            if (beforeNumber == null || beforeNumber < 1) {
                return invalid("before");
            }
        }
        int size = 200;
        if (limit != null && !limit.isEmpty()) {
            Long n = number(limit);
            if (n == null || n < 1 || n > ServerLog.MAX_PAGE) {
                return invalid("limit");
            }
            size = n.intValue();
        }
        ServerLog.Page page = log.read(new ServerLog.Query(level == null || level.isEmpty() ? null : level, text,
                request, beforeNumber, size));
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("lines", page.lines().stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("number", l.number());
            m.put("time", l.time().toString());
            m.put("level", l.level());
            m.put("logger", l.logger());
            m.put("message", l.message());
            m.put("request", l.request());
            m.put("organization", l.organization());
            m.put("failure", l.failure());
            m.put("json", l.json());
            return m;
        }).toList());
        answer.put("more", page.more());
        answer.put("kept", page.kept());
        answer.put("capacity", ServerLog.CAPACITY);
        answer.put("keptSince", page.keptSince() == null ? null : page.keptSince().toString());
        answer.put("startedAt", page.startedAt() == null ? null : page.startedAt().toString());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    private static Long number(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.permission("GET", "/api/v1/operations/log", "service.view"));
        }
    }
}
