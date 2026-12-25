package uz.classguard.platform.internal.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import uz.classguard.platform.api.ConsoleAuthentication;

/**
 * Access rules of every route (BACKEND_ARCHITECTURE §1, SECURITY_ARCHITECTURE §2): the default is "refuse". Open
 * without a session: {@code GET /health} and the two sign-in routes. With a session ({@link SessionCookieFilter}):
 * {@code GET /api/v1/me} and sign-out; these need no permission of SRS §5. Spring Security's own sessions, forms, basic sign-in
 * and CSRF tokens are off: sessions are the server's own (stored as hashes), and forged requests are refused by the
 * exact {@code Origin} and JSON only ({@link ConsoleRequestFilter}). Response headers: HSTS, no type guessing, no
 * embedding, referrer only to the own address, no storing, a content policy of own scripts and styles only.
 */
@Configuration(proxyBeanMethods = false)
class WebSecurityConfiguration {

    /**
     * No user of Spring Security exists. Without this bean Spring Boot would create a default user with a generated
     * password and write it to the log: a default credential, which ClassGuard never has.
     */
    @Bean
    org.springframework.security.core.userdetails.UserDetailsService noUsers() {
        return username -> {
            throw new org.springframework.security.core.userdetails.UsernameNotFoundException("no users");
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ConsoleAuthentication authentication)
            throws Exception {
        http.csrf(c -> c.disable())
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(r -> r.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new ConsoleRequestFilter(), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new SessionCookieFilter(authentication), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/session", "/api/v1/operator-session").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/me").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/session").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, failure) ->
                                ApiErrorWriter.write(response, 401, "session_ended", "No valid session."))
                        .accessDeniedHandler((request, response, failure) ->
                                ApiErrorWriter.write(response, 403, "permission_missing", "Not permitted.")))
                .headers(h -> h
                        .httpStrictTransportSecurity(t -> t.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                        .contentTypeOptions(c -> { })
                        .frameOptions(f -> f.deny())
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
                        .cacheControl(c -> { })
                        .contentSecurityPolicy(c -> c.policyDirectives(
                                "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")));
        return http.build();
    }
}
