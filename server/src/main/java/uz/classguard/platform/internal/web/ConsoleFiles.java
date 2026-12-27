package uz.classguard.platform.internal.web;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.RequestNumber;

/**
 * Delivers the web console (ADR-003: React and TypeScript, static files inside the server's own origin), so the
 * console and the API share one HTTPS address and the exact-Origin rule of {@link ConsoleRequestFilter} stays the only
 * rule for changing requests. The files are the output of {@code console/} ({@code npm run build}) in the directory
 * of the optional setting {@code classguard.console.directory}; without it, the console routes answer 404.
 * <ul>
 * <li>The page routes of the console answer its {@code index.html}; the browser's router shows the page.</li>
 * <li>{@code /assets/<name>} answers one built file: only plain names of the build ({@code [A-Za-z0-9._-]}, no
 * leading dot, no path separator), only known types, only regular files that are not links. Everything else 404.</li>
 * </ul>
 * The response headers of every answer (content policy of own files only, HSTS, no embedding, no storing) are set by
 * {@link WebSecurityConfiguration}; the build has no inline script or style.
 */
@RestController
class ConsoleFiles {

    static final String SETTING = "classguard.console.directory";

    private static final Pattern ASSET = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]{0,127}");
    private static final Map<String, MediaType> TYPES = Map.of(
            "js", MediaType.valueOf("text/javascript;charset=UTF-8"),
            "css", MediaType.valueOf("text/css;charset=UTF-8"),
            "svg", MediaType.valueOf("image/svg+xml"),
            "png", MediaType.IMAGE_PNG,
            "woff2", MediaType.valueOf("font/woff2"));

    private final Path directory;

    ConsoleFiles(@Value("${" + SETTING + ":}") String directory) {
        this.directory = check(directory);
    }

    /** Null when the setting is empty; a set but unusable directory stops the start with the key and the reason. */
    static Path check(String setting) {
        if (setting == null || setting.isBlank()) {
            return null;
        }
        Path path = Path.of(setting);
        if (!path.isAbsolute()) {
            throw new IllegalStateException(SETTING + ": must be an absolute path");
        }
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(path.resolve("index.html"), LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalStateException(SETTING + ": must be a directory with the built console (index.html)");
        }
        return path;
    }

    @GetMapping("/")
    ResponseEntity<?> start() {
        return page();
    }

    @GetMapping("/sign-in")
    ResponseEntity<?> signIn() {
        return page();
    }

    @GetMapping("/devices")
    ResponseEntity<?> devices() {
        return page();
    }

    @GetMapping("/devices/{id}")
    ResponseEntity<?> device() {
        return page();
    }

    @GetMapping("/groups")
    ResponseEntity<?> groups() {
        return page();
    }

    @GetMapping("/groups/{id}")
    ResponseEntity<?> group() {
        return page();
    }

    @GetMapping("/rooms")
    ResponseEntity<?> rooms() {
        return page();
    }

    @GetMapping("/rooms/{id}")
    ResponseEntity<?> room() {
        return page();
    }

    @GetMapping("/structure")
    ResponseEntity<?> structure() {
        return page();
    }

    @GetMapping("/departments")
    ResponseEntity<?> departments() {
        return page();
    }

    @GetMapping("/departments/{id}")
    ResponseEntity<?> department() {
        return page();
    }

    @GetMapping("/site-rules")
    ResponseEntity<?> siteRules() {
        return page();
    }

    @GetMapping("/site-rules/{id}")
    ResponseEntity<?> siteRule() {
        return page();
    }

    @GetMapping("/dashboard")
    ResponseEntity<?> dashboard() {
        return page();
    }

    @GetMapping("/monitoring")
    ResponseEntity<?> monitoring() {
        return page();
    }

    @GetMapping("/site-rule-levels")
    ResponseEntity<?> siteRuleLevels() {
        return page();
    }

    @GetMapping("/site-rule-compliance")
    ResponseEntity<?> siteRuleCompliance() {
        return page();
    }

    @GetMapping("/policies")
    ResponseEntity<?> policies() {
        return page();
    }

    @GetMapping("/policies/{id}")
    ResponseEntity<?> policy() {
        return page();
    }

    @GetMapping("/enrollment-tokens")
    ResponseEntity<?> enrollmentTokens() {
        return page();
    }

    @GetMapping("/organization")
    ResponseEntity<?> organization() {
        return page();
    }

    @GetMapping("/organizations")
    ResponseEntity<?> organizations() {
        return page();
    }

    @GetMapping("/backup")
    ResponseEntity<?> backup() {
        return page();
    }

    @GetMapping("/inquiries")
    ResponseEntity<?> inquiries() {
        return page();
    }

    /** Map section 17: the organization's own subscription. */
    @GetMapping("/subscription")
    ResponseEntity<?> subscription() {
        return page();
    }

    /** Map section 17: the operator's subscriptions. */
    @GetMapping("/subscriptions")
    ResponseEntity<?> subscriptions() {
        return page();
    }

    @GetMapping("/subscriptions/{id}")
    ResponseEntity<?> subscriptionDetails() {
        return page();
    }

    /** Map section 19: API tokens, webhooks and the SIEM export of an organization. */
    @GetMapping("/integrations")
    ResponseEntity<?> integrations() {
        return page();
    }

    @GetMapping("/audit")
    ResponseEntity<?> audit() {
        return page();
    }

    @GetMapping("/roles")
    ResponseEntity<?> roles() {
        return page();
    }

    @GetMapping("/users")
    ResponseEntity<?> users() {
        return page();
    }

    @GetMapping("/directory")
    ResponseEntity<?> directory() {
        return page();
    }

    @GetMapping("/profile")
    ResponseEntity<?> profile() {
        return page();
    }

    private ResponseEntity<?> page() {
        if (directory == null) {
            return notFound();
        }
        return file(directory.resolve("index.html"), MediaType.valueOf("text/html;charset=UTF-8"));
    }

    @GetMapping("/assets/{name}")
    ResponseEntity<?> asset(@PathVariable("name") String name) {
        if (directory == null || !ASSET.matcher(name).matches() || name.contains("..")) {
            return notFound();
        }
        int dot = name.lastIndexOf('.');
        MediaType type = dot < 0 ? null : TYPES.get(name.substring(dot + 1));
        if (type == null) {
            return notFound();
        }
        Path assets = directory.resolve("assets");
        Path file = assets.resolve(name).normalize();
        if (!file.getParent().equals(assets)) {
            return notFound();
        }
        return file(file, type);
    }

    private static ResponseEntity<?> file(Path file, MediaType type) {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return notFound();
        }
        try {
            return ResponseEntity.ok().contentType(type).body(Files.readAllBytes(file));
        } catch (IOException e) {
            return notFound();
        }
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("not_found", "Not found.", null, RequestNumber.current()));
    }
}
