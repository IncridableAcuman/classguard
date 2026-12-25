package fixture.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test-only route that fails unexpectedly with an internal detail in its message (not part of the server). */
@RestController
public class UnexpectedFailureController {

    public static final String DETAIL = "internal-detail-7f3a jdbc:postgresql://127.0.0.1 classguard_app";

    /** Opens only the test route, before the server's own rules. */
    @org.springframework.context.annotation.Bean
    @org.springframework.core.annotation.Order(0)
    org.springframework.security.web.SecurityFilterChain unexpectedFailureAccess(
            org.springframework.security.config.annotation.web.builders.HttpSecurity http) throws Exception {
        return http.securityMatcher("/test/failure").authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .csrf(c -> c.disable()).build();
    }

    @GetMapping("/test/failure")
    public String fail() {
        throw new IllegalStateException(DETAIL);
    }
}
