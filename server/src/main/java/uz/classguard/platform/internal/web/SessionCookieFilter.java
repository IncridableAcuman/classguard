package uz.classguard.platform.internal.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.classguard.platform.api.ConsoleAuthentication;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.SessionCookies;
import uz.classguard.platform.api.StorageException;

/**
 * Reads the session cookies of console routes (SECURITY_ARCHITECTURE §2). An open session becomes the signed-in
 * principal with its permissions as authorities; anything else stays anonymous and the access rules answer 401
 * {@code session_ended}. If both session cookies arrive, both sessions end, both cookies are removed and the answer is
 * 401. Sign-in routes never use a session cookie as proof, so the filter skips them. A storage failure while the
 * session is read gives 503.
 */
final class SessionCookieFilter extends OncePerRequestFilter {

    /**
     * Routes that use no session cookie as proof (the rule for two cookies does not apply to them): sign-in, and the
     * routes whose proof is a link (SRS §6.2).
     */
    private static final Set<String> SIGN_IN = Set.of("/api/v1/session", "/api/v1/operator-session",
            "/api/v1/invitations/accept", "/api/v1/password-resets/complete");

    private final ConsoleAuthentication authentication;
    private final uz.classguard.platform.api.TokenAuthentication tokens;

    SessionCookieFilter(ConsoleAuthentication authentication) {
        this(authentication, uz.classguard.platform.api.TokenAuthentication.NONE);
    }

    SessionCookieFilter(ConsoleAuthentication authentication, uz.classguard.platform.api.TokenAuthentication tokens) {
        this.authentication = authentication;
        this.tokens = tokens;
    }

    /**
     * Map 19.1 (D-227): an API token reads only, so it is refused on anything but GET, on the own account routes and on
     * the token routes (403 {@code token_not_allowed}); with a session cookie as well, 401.
     */
    static boolean tokenAllowed(String method, String path) {
        return ("GET".equals(method) || "HEAD".equals(method)) && !path.equals("/api/v1/me")
                && !path.startsWith("/api/v1/me/") && !path.startsWith("/api/v1/api-tokens")
                && !path.startsWith("/api/v1/operator");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/")
                || ("POST".equals(request.getMethod()) && SIGN_IN.contains(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String user = cookie(request, ConsoleAuthentication.USER_COOKIE);
        String operator = cookie(request, ConsoleAuthentication.OPERATOR_COOKIE);
        String header = request.getHeader("Authorization");
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            if (user != null || operator != null) {
                ApiErrorWriter.write(response, 401, "session_ended", "Send a token or a session, not both.");
                return;
            }
            if (!tokenAllowed(request.getMethod(), request.getRequestURI())) {
                ApiErrorWriter.write(response, 403, "token_not_allowed", "An API token only reads.");
                return;
            }
            Optional<ConsolePrincipal> principal;
            try {
                principal = tokens.authenticateToken(header.substring(7).strip());
            } catch (StorageException e) {
                response.setHeader("Retry-After", "5");
                ApiErrorWriter.write(response, 503, "overloaded", "Service unavailable.");
                return;
            }
            if (principal.isEmpty()) {
                ApiErrorWriter.write(response, 401, "token_refused", "Unknown, revoked or expired token.");
                return;
            }
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal.get(), null,
                    principal.get().permissions().stream().sorted().map(SimpleGrantedAuthority::new).toList()));
            SecurityContextHolder.setContext(context);
            try {
                chain.doFilter(request, response);
            } finally {
                SecurityContextHolder.clearContext();
            }
            return;
        }
        if (user != null && operator != null) {
            authentication.endUser(user, "two_sessions");
            authentication.endOperator(operator, "two_sessions");
            response.addHeader("Set-Cookie", SessionCookies.clear(ConsoleAuthentication.USER_COOKIE));
            response.addHeader("Set-Cookie", SessionCookies.clear(ConsoleAuthentication.OPERATOR_COOKIE));
            ApiErrorWriter.write(response, 401, "session_ended", "No valid session.");
            return;
        }
        if (user != null || operator != null) {
            Optional<ConsolePrincipal> principal;
            try {
                principal = user != null ? authentication.authenticateUser(user)
                        : authentication.authenticateOperator(operator);
            } catch (StorageException e) {
                response.setHeader("Retry-After", "5");
                ApiErrorWriter.write(response, 503, "overloaded", "Service unavailable.");
                return;
            }
            principal.ifPresent(p -> {
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p, null,
                        p.permissions().stream().sorted().map(SimpleGrantedAuthority::new).toList()));
                SecurityContextHolder.setContext(context);
            });
        }
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static String cookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
