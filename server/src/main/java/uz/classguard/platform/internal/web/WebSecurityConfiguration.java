package uz.classguard.platform.internal.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import java.util.List;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import uz.classguard.platform.api.AgentKey;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;

/**
 * Access rules of every route (BACKEND_ARCHITECTURE §1, SECURITY_ARCHITECTURE §2, FR-IAM-007): the default is
 * "refuse". Each module names the access of its routes as {@link RouteRule} entries; a route without an entry is
 * refused. The decision is {@link RouteAccess}: 401 {@code session_ended}, 403 {@code permission_missing} or 403
 * {@code verification_required}. Sessions come from {@link SessionCookieFilter}. Spring Security's own sessions, forms, basic sign-in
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
    SecurityFilterChain securityFilterChain(HttpSecurity http, ConsoleAuthentication authentication,
            List<RouteRules> modules, RecentVerification verification, ClassGuardConfiguration configuration)
            throws Exception {
        List<RouteRule> rules = RouteAccess.collect(modules);
        String agentName = configuration.agentTls() == null ? null : configuration.agentTls().serverName();
        http.csrf(c -> c.disable())
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(r -> r.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new AgentRequestFilter(agentName), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new ConsoleRequestFilter(), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new SessionCookieFilter(authentication), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(a -> {
                    for (RouteRule rule : rules) {
                        a.requestMatchers(HttpMethod.valueOf(rule.method()), rule.pattern())
                                .access(manager(rule, verification));
                    }
                    a.anyRequest().denyAll();
                })
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, failure) -> {
                            if (request.getRequestURI().startsWith(AgentRequestFilter.PREFIX)) {
                                ApiErrorWriter.write(response, 401, "credential_refused", "Credential refused.");
                            } else {
                                ApiErrorWriter.write(response, 401, "session_ended", "No valid session.");
                            }
                        })
                        .accessDeniedHandler((request, response, failure) -> {
                            if (Boolean.TRUE.equals(request.getAttribute(VERIFICATION_MISSING))) {
                                ApiErrorWriter.write(response, 403, "verification_required",
                                        "Verification required.");
                            } else {
                                ApiErrorWriter.write(response, 403, "permission_missing", "Not permitted.");
                            }
                        }))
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

    /** Request attribute set when only the recent verification is missing (SRS §6.1 "V"). */
    static final String VERIFICATION_MISSING = "uz.classguard.verificationMissing";

    /**
     * Spring's check for one entry. An anonymous caller is denied, so Spring answers through the entry point (401);
     * a signed-in caller without the permission or the verification is denied with 403.
     */
    private static AuthorizationManager<RequestAuthorizationContext> manager(RouteRule rule,
            RecentVerification verification) {
        return (authentication, context) -> {
            Object principal = authentication.get() == null ? null : authentication.get().getPrincipal();
            ConsolePrincipal console = principal instanceof ConsolePrincipal p ? p : null;
            Object key = context.getRequest().getAttribute(AgentKey.ATTRIBUTE);
            RouteAccess.Decision decision = RouteAccess.decide(rule, console, key instanceof AgentKey k ? k : null,
                    verification);
            if (decision == RouteAccess.Decision.VERIFICATION_REQUIRED) {
                context.getRequest().setAttribute(VERIFICATION_MISSING, Boolean.TRUE);
            }
            return new AuthorizationDecision(decision == RouteAccess.Decision.ALLOW);
        };
    }
}
