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
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ConsoleRequestLimit;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Access rules of every route (BACKEND_ARCHITECTURE §1, SECURITY_ARCHITECTURE §2, FR-IAM-007): the default is
 * "refuse". Each module names the access of its routes as {@link RouteRule} entries; a route without an entry is
 * refused. The decision is {@link RouteAccess}: 401 {@code session_ended}, 403 {@code permission_missing}, 403 {@code scope_insufficient} or 403
 * {@code verification_required}. Sessions come from {@link SessionCookieFilter}. Spring Security's own sessions, forms, basic sign-in
 * and CSRF tokens are off: sessions are the server's own (stored as hashes), and forged requests are refused by the
 * exact {@code Origin} and JSON only ({@link ConsoleRequestFilter}). Response headers: HSTS, no type guessing, no
 * embedding, referrer only to the own address, no storing, a content policy of own scripts and styles only.
 */
@Configuration(proxyBeanMethods = false)
class WebSecurityConfiguration {

    /**
     * No user of Spring Security exists. Without this bean Spring Boot would create a default user with a generated
     * password and write it to the log: a default credential, which Guardix never has.
     */
    @Bean
    org.springframework.security.core.userdetails.UserDetailsService noUsers() {
        return username -> {
            throw new org.springframework.security.core.userdetails.UsernameNotFoundException("no users");
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ConsoleAuthentication authentication,
            List<RouteRules> modules, RecentVerification verification, ConsoleRequestLimit consoleLimit,
            uz.classguard.platform.api.AgentRequestLimit agentLimit,
            org.springframework.beans.factory.ObjectProvider<uz.classguard.platform.internal.config.ClassGuardConfiguration>
                    configuration,
            org.springframework.beans.factory.ObjectProvider<uz.classguard.platform.api.AccessRefusals> refusalLog,
            org.springframework.beans.factory.ObjectProvider<uz.classguard.platform.api.TokenAuthentication> tokenCheck,
            org.springframework.core.env.Environment environment)
            throws Exception {
        java.util.Set<String> inquiryOrigins = InquiryOrigins.parse(environment.getProperty(InquiryOrigins.KEY));
        uz.classguard.platform.api.AccessRefusals refusals =
                refusalLog.getIfAvailable(() -> uz.classguard.platform.api.AccessRefusals.NONE);
        List<RouteRule> rules = RouteAccess.collect(modules);
        uz.classguard.platform.internal.config.ClassGuardConfiguration checked = configuration.getIfAvailable();
        String agentName = checked == null ? null : checked.agentServerName().orElse(null);
        Integer agentPort = checked == null || checked.agent() == null ? null : checked.agent().networkPort();
        java.util.Set<String> signedAudiences = checked == null || checked.agent() == null ? java.util.Set.of()
                : checked.agent().signedAudiences();
        http.csrf(c -> c.disable())
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(r -> r.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // D-158: agent routes only on the agent name, nothing else there (first, before any console check).
                .addFilterBefore(new AgentNameFilter(agentName, agentPort), AnonymousAuthenticationFilter.class)
                // NFR-SEC-005, D-233: the agent limit per device key, before any route work.
                // D-289: behind a proxy that ends TLS, the device key comes with a signed request instead.
                .addFilterAfter(new SignedAgentRequestFilter(signedAudiences), AgentNameFilter.class)
                .addFilterAfter(new AgentLimitFilter(agentLimit), SignedAgentRequestFilter.class)
                // The landing page's contact form from its own address (only /api/v1/inquiries).
                .addFilterBefore(new InquiryCorsFilter(inquiryOrigins), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new ConsoleRequestFilter(inquiryOrigins), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new SessionCookieFilter(authentication, tokenCheck.getIfAvailable(
                        () -> uz.classguard.platform.api.TokenAuthentication.NONE)), AnonymousAuthenticationFilter.class)
                // D-159, Q5: the general console limit for every signed-in /api request.
                .addFilterAfter(new ConsoleLimitFilter(consoleLimit), SessionCookieFilter.class)
                .authorizeHttpRequests(a -> {
                    for (RouteRule rule : rules) {
                        a.requestMatchers(HttpMethod.valueOf(rule.method()), rule.pattern())
                                .access(manager(rule, verification, agentName));
                    }
                    a.anyRequest().denyAll();
                })
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, failure) -> {
                            if (Boolean.TRUE.equals(request.getAttribute(CREDENTIAL_MISSING))) {
                                ApiErrorWriter.write(response, 401, "credential_refused", "Enrollment refused.");
                            } else {
                                ApiErrorWriter.write(response, 401, "session_ended", "No valid session.");
                            }
                        })
                        .accessDeniedHandler((request, response, failure) -> {
                            if (Boolean.TRUE.equals(request.getAttribute(PASSWORD_CHANGE_MISSING))) {
                                ApiErrorWriter.write(response, 403, "password_change_required",
                                        "Set your own password first.");
                            } else if (Boolean.TRUE.equals(request.getAttribute(VERIFICATION_MISSING))) {
                                ApiErrorWriter.write(response, 403, "verification_required",
                                        "Verification required.");
                            } else if (Boolean.TRUE.equals(request.getAttribute(SCOPE_MISSING))) {
                                record(refusals, request, "scope_insufficient");
                                ApiErrorWriter.write(response, 403, "scope_insufficient",
                                        "Needs the whole organization.");
                            } else {
                                record(refusals, request, "permission_missing");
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

    /** Request attribute with the route rule of the request ({@code METHOD pattern}), for the refusal record. */
    static final String ROUTE = "uz.classguard.route";

    /** Device map 13.7: a refusal of a signed-in user is recorded; recording never changes the answer. */
    private static void record(uz.classguard.platform.api.AccessRefusals refusals,
            jakarta.servlet.http.HttpServletRequest request, String reason) {
        Object principal = org.springframework.security.core.context.SecurityContextHolder.getContext()
                .getAuthentication() == null ? null : org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication().getPrincipal();
        Object route = request.getAttribute(ROUTE);
        if (principal instanceof ConsolePrincipal user && user.organization() != null && route instanceof String r) {
            try {
                refusals.refused(user, r, reason, request.getRemoteAddr(),
                        uz.classguard.platform.api.RequestNumber.current());
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(WebSecurityConfiguration.class)
                        .warn("refusal not recorded: {}", e.getClass().getSimpleName());
            }
        }
    }

    /** Request attribute set when an agent route has no device key in the connection (ADR-009). */
    static final String CREDENTIAL_MISSING = "uz.classguard.credentialMissing";

    /** Request attribute set when only the recent verification is missing (SRS §6.1 "V"). */
    static final String VERIFICATION_MISSING = "uz.classguard.verificationMissing";

    /** Request attribute set when a session with a one-time password asks for another route (PO 2026-12-26). */
    static final String PASSWORD_CHANGE_MISSING = "uz.classguard.passwordChangeMissing";

    /** Request attribute set when a route for the whole organization meets a limited scope (D-186). */
    static final String SCOPE_MISSING = "uz.classguard.scopeMissing";

    /**
     * Spring's check for one entry. An anonymous caller is denied, so Spring answers through the entry point (401);
     * a signed-in caller without the permission or the verification is denied with 403.
     */
    private static AuthorizationManager<RequestAuthorizationContext> manager(RouteRule rule,
            RecentVerification verification, String agentName) {
        return (authentication, context) -> {
            Object principal = authentication.get() == null ? null : authentication.get().getPrincipal();
            ConsolePrincipal console = principal instanceof ConsolePrincipal p ? p : null;
            boolean deviceKey = uz.classguard.platform.api.DeviceKeys.fromConnection(
                    context.getRequest().getAttribute(uz.classguard.platform.api.DeviceKeys.CERTIFICATE_ATTRIBUTE))
                    .isPresent();
            String host = context.getRequest().getServerName();
            boolean onAgentName = agentName != null && host != null && agentName.equalsIgnoreCase(host);
            RouteAccess.Decision decision = RouteAccess.decide(rule, console, deviceKey, onAgentName, verification);
            context.getRequest().setAttribute(ROUTE, rule.method() + " " + rule.pattern());
            if (decision == RouteAccess.Decision.CREDENTIAL_REFUSED) {
                context.getRequest().setAttribute(CREDENTIAL_MISSING, Boolean.TRUE);
            }
            if (decision == RouteAccess.Decision.SCOPE_INSUFFICIENT) {
                context.getRequest().setAttribute(SCOPE_MISSING, Boolean.TRUE);
            }
            if (decision == RouteAccess.Decision.VERIFICATION_REQUIRED) {
                context.getRequest().setAttribute(VERIFICATION_MISSING, Boolean.TRUE);
            }
            if (decision == RouteAccess.Decision.PASSWORD_CHANGE_REQUIRED) {
                context.getRequest().setAttribute(PASSWORD_CHANGE_MISSING, Boolean.TRUE);
            }
            return new AuthorizationDecision(decision == RouteAccess.Decision.ALLOW);
        };
    }
}
