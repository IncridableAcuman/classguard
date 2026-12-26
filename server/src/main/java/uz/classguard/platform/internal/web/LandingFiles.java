package uz.classguard.platform.internal.web;

import java.io.IOException;
import java.net.URI;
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
 * Delivers the public landing page ({@code landing/}) under {@code /welcome/}, from the directory of the optional
 * setting {@code classguard.landing.directory}; without it every {@code /welcome} route answers 404. On the console's
 * own address the page's contact form reaches {@code POST /api/v1/inquiries} without cross-origin access, its "Sign
 * in" button opens the console and the console's "Sign out" leads back here.
 * <ul>
 * <li>{@code /welcome} redirects to {@code /welcome/}, which answers {@code index.html} (the page's relative links
 * then resolve under {@code /welcome/}).</li>
 * <li>{@code /welcome/<name>} and {@code /welcome/assets/<name>} answer one file: only plain names
 * ({@code [A-Za-z0-9._-]}, no leading dot, no path separator), only known types, only regular files that are not
 * links. Everything else 404.</li>
 * </ul>
 * The response headers (content policy of own files only, no embedding) are those of every answer; the page has no
 * inline script, inline style or {@code data:} address.
 */
@RestController
class LandingFiles {

    static final String SETTING = "classguard.landing.directory";

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]{0,127}");
    private static final Map<String, MediaType> TYPES = Map.of(
            "html", MediaType.valueOf("text/html;charset=UTF-8"),
            "js", MediaType.valueOf("text/javascript;charset=UTF-8"),
            "css", MediaType.valueOf("text/css;charset=UTF-8"),
            "svg", MediaType.valueOf("image/svg+xml"),
            "png", MediaType.IMAGE_PNG,
            "jpg", MediaType.IMAGE_JPEG,
            "webp", MediaType.valueOf("image/webp"),
            "woff2", MediaType.valueOf("font/woff2"));

    private final Path directory;

    LandingFiles(@Value("${" + SETTING + ":}") String directory) {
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
            throw new IllegalStateException(SETTING + ": must be the landing page's directory (index.html)");
        }
        return path;
    }

    @GetMapping("/welcome")
    ResponseEntity<?> withoutSlash() {
        if (directory == null) {
            return notFound();
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/welcome/")).build();
    }

    @GetMapping("/welcome/")
    ResponseEntity<?> page() {
        if (directory == null) {
            return notFound();
        }
        return file(directory, "index.html");
    }

    @GetMapping("/welcome/{name}")
    ResponseEntity<?> topFile(@PathVariable("name") String name) {
        if (directory == null) {
            return notFound();
        }
        return file(directory, name);
    }

    @GetMapping("/welcome/assets/{name}")
    ResponseEntity<?> asset(@PathVariable("name") String name) {
        if (directory == null) {
            return notFound();
        }
        return file(directory.resolve("assets"), name);
    }

    private static ResponseEntity<?> file(Path folder, String name) {
        if (!NAME.matcher(name).matches() || name.contains("..")) {
            return notFound();
        }
        int dot = name.lastIndexOf('.');
        MediaType type = dot < 0 ? null : TYPES.get(name.substring(dot + 1));
        if (type == null) {
            return notFound();
        }
        Path file = folder.resolve(name).normalize();
        if (!folder.equals(file.getParent()) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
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
