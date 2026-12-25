package fixture.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Storage;

/** Test-only route that makes one storage call (not part of the server; registered by the outage test). */
@RestController
public class StorageProbeController {

    /** Opens only the test route, before the server's own rules (which refuse every unknown route since part 8). */
    @org.springframework.context.annotation.Bean
    @org.springframework.core.annotation.Order(0)
    org.springframework.security.web.SecurityFilterChain storageProbeAccess(
            org.springframework.security.config.annotation.web.builders.HttpSecurity http) throws Exception {
        return http.securityMatcher("/test/storage").authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .csrf(c -> c.disable()).build();
    }

    private final Storage storage;

    public StorageProbeController(Storage storage) {
        this.storage = storage;
    }

    @GetMapping("/test/storage")
    public String probe() {
        return storage.inPlatform(Access.READ_ONLY, session ->
                session.queryOne("SELECT 'ok' AS answer").orElseThrow().getString("answer"));
    }
}
