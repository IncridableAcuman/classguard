package uz.classguard.policy.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;
import uz.classguard.policy.internal.SiteCategories;

/**
 * Site categories (map 8.6, D-263).
 * <ul>
 * <li>{@code GET /api/v1/site-categories} ({@code policy.read}): the catalog, whether each category has a list, and
 * the attribution of the lists.</li>
 * <li>Platform Operator ({@code release.manage}): {@code GET /api/v1/site-category-lists} (catalog, lists, unfinished
 * uploads, part size), {@code POST /api/v1/site-category-uploads} {@code {category, size}},
 * {@code PUT .../{id}/parts/{part}} {@code {data}} (base64), {@code POST .../{id}/completion},
 * {@code DELETE /api/v1/site-category-lists/{category}}.</li>
 * <li>{@code GET /agent/v1/site-categories/{id}}: the list for the agent's DNS filter, device key in TLS; ETag is the
 * SHA-256, 304 when the agent has it; 429 with Retry-After while 8 downloads run.</li>
 * </ul>
 */
@RestController
class SiteCategoryController {

    record StartBody(String category, Long size) {
    }

    record PartBody(String data) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final SiteCategories categories;

    SiteCategoryController(SiteCategories categories) {
        this.categories = categories;
    }

    @GetMapping(path = "/api/v1/site-categories", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> catalog() {
        Map<String, SiteCategories.Ready> ready = categories.ready();
        List<Map<String, Object>> items = new ArrayList<>();
        for (SiteCategories.Category c : SiteCategories.CATALOG) {
            SiteCategories.Ready r = ready.get(c.id());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.id());
            m.put("name", c.name());
            m.put("domains", r == null ? null : r.domains());
            m.put("importedAt", r == null ? null : r.importedAt().toString());
            items.add(m);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("items", items, "attribution", SiteCategories.ATTRIBUTION));
    }

    @GetMapping(path = "/api/v1/site-category-lists", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> lists() {
        Map<String, SiteCategories.Ready> ready = categories.ready();
        Map<String, SiteCategories.Upload> uploads = new LinkedHashMap<>();
        categories.uploads().forEach(u -> uploads.putIfAbsent(u.category(), u));
        List<Map<String, Object>> items = new ArrayList<>();
        for (SiteCategories.Category c : SiteCategories.CATALOG) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.id());
            m.put("name", c.name());
            m.put("source", c.source());
            m.put("list", list(ready.get(c.id())));
            SiteCategories.Upload u = uploads.get(c.id());
            m.put("upload", u == null ? null : upload(u));
            items.add(m);
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", items);
        answer.put("partSize", SiteCategories.PART_SIZE);
        answer.put("maxSize", SiteCategories.MAX_UPLOAD);
        answer.put("attribution", SiteCategories.ATTRIBUTION);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    @PostMapping(path = "/api/v1/site-category-uploads", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> start(@RequestBody StartBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return malformed();
        }
        return answer(categories.start(body.category(), body.size(), actor(principal, request)));
    }

    @PutMapping(path = "/api/v1/site-category-uploads/{id}/parts/{part}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> part(@PathVariable("id") String id, @PathVariable("part") String part,
            @RequestBody PartBody body) {
        UUID upload = uuid(id);
        if (upload == null) {
            return notFound();
        }
        if (body == null) {
            return malformed();
        }
        int index;
        try {
            index = Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return invalid("part");
        }
        return answer(categories.storePart(upload, index, body.data()));
    }

    @PostMapping(path = "/api/v1/site-category-uploads/{id}/completion", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> complete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID upload = uuid(id);
        if (upload == null) {
            return notFound();
        }
        return answer(categories.complete(upload, actor(principal, request)));
    }

    @DeleteMapping(path = "/api/v1/site-category-lists/{category}")
    ResponseEntity<?> delete(@PathVariable("category") String category,
            @AuthenticationPrincipal ConsolePrincipal principal, HttpServletRequest request) {
        return answer(categories.delete(category, actor(principal, request)));
    }

    @GetMapping(path = "/agent/v1/site-categories/{id}")
    void agentList(@PathVariable("id") String id, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        switch (categories.mayDownload(id, request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE))) {
            case SiteCategories.Download.Refused r ->
                write(response, HttpStatus.UNAUTHORIZED, ApiError.of("credential_refused", "Credential refused."));
            case SiteCategories.Download.Suspended s -> write(response, HttpStatus.FORBIDDEN,
                    ApiError.of("organization_suspended", "The organization is suspended."));
            case SiteCategories.Download.NotActive n ->
                write(response, HttpStatus.CONFLICT, ApiError.of("device_not_active", "The device is not active."));
            case SiteCategories.Download.NotFound n ->
                write(response, HttpStatus.NOT_FOUND, ApiError.of("not_found", "No list for this category."));
            case SiteCategories.Download.Allowed a -> {
                String tag = "\"" + a.list().sha256() + "\"";
                response.setHeader("ETag", tag);
                response.setHeader("Cache-Control", "no-store");
                if (tag.equals(request.getHeader("If-None-Match"))) {
                    response.setStatus(HttpStatus.NOT_MODIFIED.value());
                    return;
                }
                if (!categories.tryDownload()) {
                    response.setHeader("Retry-After", "30");
                    write(response, HttpStatus.TOO_MANY_REQUESTS, ApiError.of("too_soon", "Too many downloads."));
                    return;
                }
                try {
                    response.setStatus(HttpStatus.OK.value());
                    response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
                    response.setContentLengthLong(a.list().size());
                    categories.write(a.list(), response.getOutputStream());
                } finally {
                    categories.downloadDone();
                }
            }
        }
    }

    // ---------------------------------------------------------------- answers

    private static ResponseEntity<?> answer(SiteCategories.Change change) {
        return switch (change) {
            case SiteCategories.Change.Started s -> ResponseEntity.status(HttpStatus.CREATED)
                    .cacheControl(CacheControl.noStore()).body(upload(s.upload()));
            case SiteCategories.Change.Imported i -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(list(i.list()));
            case SiteCategories.Change.Stored s -> ResponseEntity.noContent().build();
            case SiteCategories.Change.NotFound n -> notFound();
            case SiteCategories.Change.Conflict c -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of(c.code(), "Not all parts are stored."));
            case SiteCategories.Change.Invalid i -> invalid(i.field());
        };
    }

    private static Map<String, Object> list(SiteCategories.Ready r) {
        if (r == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("domains", r.domains());
        m.put("size", r.size());
        m.put("sha256", r.sha256());
        m.put("importedAt", text(r.importedAt()));
        m.put("importedByName", r.importedByName());
        return m;
    }

    private static Map<String, Object> upload(SiteCategories.Upload u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.id().toString());
        m.put("category", u.category());
        m.put("size", u.size());
        m.put("partsExpected", u.partsExpected());
        m.put("partsStored", u.partsStored());
        m.put("createdAt", text(u.createdAt()));
        m.put("createdByName", u.createdByName());
        return m;
    }

    private static String text(Instant t) {
        return t == null ? null : t.toString();
    }

    private static SiteCategories.Operator actor(ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("site category routes: not a Platform Operator");
        }
        return new SiteCategories.Operator(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
    }

    private static UUID uuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return value.length() == 36 ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void write(HttpServletResponse response, HttpStatus status, ApiError error) throws IOException {
        response.setStatus(status.value());
        response.setHeader("Cache-Control", "no-store");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getOutputStream().write(JSON.writeValueAsBytes(error));
    }

    private static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    private static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return malformed();
    }

    /** Route rules of this controller. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(RouteRule.permission("GET", "/api/v1/site-categories", "policy.read"),
                    RouteRule.permission("GET", "/api/v1/site-category-lists", "release.manage"),
                    RouteRule.permission("POST", "/api/v1/site-category-uploads", "release.manage"),
                    RouteRule.permission("PUT", "/api/v1/site-category-uploads/{id}/parts/{part}", "release.manage"),
                    RouteRule.permission("POST", "/api/v1/site-category-uploads/{id}/completion", "release.manage"),
                    RouteRule.permission("DELETE", "/api/v1/site-category-lists/{category}", "release.manage"),
                    RouteRule.enrollment("GET", "/agent/v1/site-categories/{id}"));
        }
    }
}
