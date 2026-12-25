package uz.classguard.platform.internal.web;

import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.internal.storage.DatabaseHealth;

/**
 * The only health route (M1 part 5; SRS §6.4, NFR-OBS-002, D-91, D-96, AT-099): {@code GET /health}, over TLS, no
 * sign-in. The answer holds {@code status} only: {@code ok} with 200, or {@code failed} with 503. No version, no
 * component, no reason. There is no {@code /readiness} and no {@code /live}.
 */
@RestController
class HealthController {

    static final Map<String, String> OK = Map.of("status", "ok");
    static final Map<String, String> FAILED = Map.of("status", "failed");

    private final DatabaseHealth database;

    HealthController(DatabaseHealth database) {
        this.database = database;
    }

    @GetMapping(path = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Map<String, String>> health() {
        boolean healthy = database.healthy();
        return ResponseEntity.status(healthy ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(CacheControl.noStore())
                .body(healthy ? OK : FAILED);
    }
}
