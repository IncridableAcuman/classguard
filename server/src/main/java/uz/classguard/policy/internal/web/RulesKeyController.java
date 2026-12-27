package uz.classguard.policy.internal.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.policy.internal.RulesKeyChange;

/**
 * {@code GET /api/v1/platform/rules-key} (Platform Operator, service.view; map 7.17, D-249): the key that signs the
 * rules, the next key during a key change, and how many computers seen in the last 7 days trust each.
 */
@RestController
class RulesKeyController {

    private final RulesKeyChange change;

    RulesKeyController(RulesKeyChange change) {
        this.change = change;
    }

    @GetMapping(path = "/api/v1/platform/rules-key", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> status() {
        RulesKeyChange.Status s = change.status();
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("signing", s.signing());
        answer.put("keyId", s.keyId());
        answer.put("nextKeyId", s.nextKeyId());
        answer.put("computers", s.computers());
        answer.put("trustCurrent", s.trustCurrent());
        answer.put("trustNext", s.trustNext());
        answer.put("notReporting", s.notReporting());
        return ResponseEntity.ok(answer);
    }

    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.permission("GET", "/api/v1/platform/rules-key", "service.view"));
        }
    }
}
