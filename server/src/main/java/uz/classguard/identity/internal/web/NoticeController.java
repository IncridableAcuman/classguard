package uz.classguard.identity.internal.web;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.notice.SecurityNotices;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.platform.api.Storage;

/**
 * Security notices of the own account (D-182): {@code GET /api/v1/me/notices} lists the latest 50 with the unread
 * count; {@code POST /api/v1/me/notices/read} {@code {ids}} marks the given ones read, or all when {@code ids} is left
 * out. An operator has none.
 */
@RestController
class NoticeController {

    record ReadBody(List<String> ids) {
    }

    private final SecurityNotices notices;

    NoticeController(SecurityNotices notices) {
        this.notices = notices;
    }

    @GetMapping(path = "/api/v1/me/notices", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        SecurityNotices.Listing listing = notices.list(principal, 50);
        List<Map<String, Object>> items = new ArrayList<>();
        for (SecurityNotices.Notice n : listing.items()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", n.id().toString());
            item.put("kind", n.kind());
            item.put("details", n.details());
            item.put("createdAt", n.createdAt().toString());
            item.put("readAt", n.readAt() == null ? null : n.readAt().toString());
            items.add(item);
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", items);
        answer.put("unread", listing.unread());
        return answer;
    }

    @PostMapping(path = "/api/v1/me/notices/read", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> read(@RequestBody(required = false) ReadBody body,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        List<UUID> ids = new ArrayList<>();
        if (body != null && body.ids() != null) {
            if (body.ids().size() > 100) {
                return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.",
                        "ids", RequestNumber.current()));
            }
            for (String id : body.ids()) {
                try {
                    ids.add(UUID.fromString(id));
                } catch (IllegalArgumentException | NullPointerException e) {
                    return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value",
                            "Invalid value.", "ids", RequestNumber.current()));
                }
            }
            if (ids.isEmpty()) {
                return ResponseEntity.ok(Map.of("marked", 0));
            }
        }
        return ResponseEntity.ok(Map.of("marked", notices.markRead(principal, ids)));
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.session("GET", "/api/v1/me/notices"),
                    RouteRule.session("POST", "/api/v1/me/notices/read"));
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Beans {
        @Bean
        SecurityNotices securityNotices(Storage storage) {
            return new SecurityNotices(storage, Clock.systemUTC());
        }

        /** Notices of other modules (map 12.10: alert escalation) go into the same store. */
        @Bean
        uz.classguard.platform.api.UserNotices userNotices() {
            return SecurityNotices::add;
        }
    }
}
