package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.device.internal.AgentInstallers;
import uz.classguard.device.internal.AgentInstallers.Change;
import uz.classguard.device.internal.AgentInstallers.Installer;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * The installers of this server (map 6.4, D-177): the Windows MSI and the Linux Debian package (D-264).
 * <ul>
 * <li>Platform Operator ({@code release.manage}): {@code GET /api/v1/agent-installers}; {@code POST} {@code {system?,
 * version, size, notes?}} starts an upload (201; system windows, the default, or linux); {@code PUT .../{id}/parts/{part}} {@code {data}} (base64, 512 KiB parts);
 * {@code POST .../{id}/completion} (409 {@code parts_missing}, {@code not_msi}, {@code not_deb},
 * {@code state_conflict}) makes it the
 * installer organizations get; {@code DELETE .../{id}}.</li>
 * <li>Organization users who may enroll computers ({@code device.enroll}): {@code GET /api/v1/agent-installer} (404
 * {@code not_found} when none is ready) and {@code GET /api/v1/agent-installer/file} (the file; 503 {@code overloaded}
 * with Retry-After while too many downloads run), both with {@code ?system=windows} (the default) or
 * {@code linux}.</li>
 * <li>Anyone, without a session (D-282): {@code GET /api/v1/public/agent-installer} and
 * {@code GET /api/v1/public/agent-installer/file}, the same answers, for the download buttons of the landing page. The
 * installer holds only public things (server name, its certificate authority, public keys); a computer still joins
 * only with a room code.</li>
 * </ul>
 */
@RestController
class AgentInstallerController {

    record StartBody(String system, String version, Long size, String notes) {
    }

    record PartBody(String data) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AgentInstallers installers;

    AgentInstallerController(AgentInstallers installers) {
        this.installers = installers;
    }

    @GetMapping(path = "/api/v1/agent-installers", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list() {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", installers.list().stream().map(AgentInstallerController::installer).toList());
        answer.put("partSize", AgentInstallers.PART_SIZE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    @PostMapping(path = "/api/v1/agent-installers", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> start(@RequestBody StartBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        return answer(installers.start(body.system(), body.version(), body.size(), body.notes(), actor(principal, request)),
                HttpStatus.CREATED);
    }

    @PutMapping(path = "/api/v1/agent-installers/{id}/parts/{part}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> part(@PathVariable("id") String id, @PathVariable("part") String part,
            @RequestBody PartBody body) {
        UUID installer = DeviceAnswers.uuid(id);
        if (installer == null) {
            return DeviceAnswers.notFound();
        }
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        int index;
        try {
            index = Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return DeviceAnswers.invalid("part");
        }
        return answer(installers.storePart(installer, index, body.data()), HttpStatus.NO_CONTENT);
    }

    @PostMapping(path = "/api/v1/agent-installers/{id}/completion", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> complete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID installer = DeviceAnswers.uuid(id);
        if (installer == null) {
            return DeviceAnswers.notFound();
        }
        return answer(installers.complete(installer, actor(principal, request)), HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/agent-installers/{id}")
    ResponseEntity<?> delete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID installer = DeviceAnswers.uuid(id);
        if (installer == null) {
            return DeviceAnswers.notFound();
        }
        return answer(installers.delete(installer, actor(principal, request)), HttpStatus.NO_CONTENT);
    }

    @GetMapping(path = "/api/v1/agent-installer", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> ready(@RequestParam(name = "system", required = false) String system) {
        String sys = system == null ? "windows" : system;
        if (!AgentInstallers.SYSTEMS.contains(sys)) {
            return DeviceAnswers.invalid("system");
        }
        return installers.ready(sys).<ResponseEntity<?>>map(i -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("system", i.system());
            m.put("version", i.version());
            m.put("fileName", i.fileName());
            m.put("size", i.size());
            m.put("sha256", i.sha256());
            m.put("readyAt", text(i.readyAt()));
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(m);
        }).orElseGet(DeviceAnswers::notFound);
    }

    @GetMapping(path = "/api/v1/agent-installer/file")
    void file(@RequestParam(name = "system", required = false) String system, HttpServletResponse response)
            throws IOException {
        String sys = system == null ? "windows" : system;
        if (!AgentInstallers.SYSTEMS.contains(sys)) {
            write(response, HttpStatus.UNPROCESSABLE_CONTENT, DeviceAnswers.invalid("system").getBody());
            return;
        }
        Optional<Installer> ready = installers.ready(sys);
        if (ready.isEmpty()) {
            write(response, HttpStatus.NOT_FOUND, ApiError.of("not_found", "No installer has been uploaded yet."));
            return;
        }
        if (!installers.tryDownload()) {
            response.setHeader("Retry-After", "60");
            write(response, HttpStatus.SERVICE_UNAVAILABLE,
                    ApiError.of("overloaded", "The server is busy. Try again later."));
            return;
        }
        try {
            Installer i = ready.get();
            response.setStatus(200);
            response.setContentType(i.contentType());
            response.setContentLengthLong(i.size());
            response.setHeader("Cache-Control", "no-store");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + i.fileName() + "\"");
            installers.write(i, response.getOutputStream());
        } finally {
            installers.downloadDone();
        }
    }

    /** The same answer as {@link #ready}, without a session, for the landing page (D-282). */
    @GetMapping(path = "/api/v1/public/agent-installer", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> publicReady(@RequestParam(name = "system", required = false) String system) {
        return ready(system);
    }

    /** The same file as {@link #file}, without a session, for the landing page (D-282). */
    @GetMapping(path = "/api/v1/public/agent-installer/file")
    void publicFile(@RequestParam(name = "system", required = false) String system, HttpServletResponse response)
            throws IOException {
        file(system, response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return DeviceAnswers.malformed();
    }

    private static void write(HttpServletResponse response, HttpStatus status, ApiError error) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Cache-Control", "no-store");
        response.getOutputStream().write(JSON.writeValueAsBytes(error));
    }

    private static ResponseEntity<?> answer(Change change, HttpStatus done) {
        return switch (change) {
            case Change.Done d -> d.installer() == null || done == HttpStatus.NO_CONTENT
                    ? ResponseEntity.status(done).build()
                    : ResponseEntity.status(done).body(installer(d.installer()));
            case Change.NotFound n -> DeviceAnswers.notFound();
            case Change.Conflict c -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(c.code(),
                    switch (c.code()) {
                        case "parts_missing" -> "Parts of the installer are missing.";
                        case "not_msi" -> "The file is not a Windows Installer package.";
                        case "not_deb" -> "The file is not a Debian package.";
                        default -> "The installer is not in a state that allows this.";
                    }, null, RequestNumber.current()));
            case Change.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    private static Map<String, Object> installer(Installer i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.id().toString());
        m.put("system", i.system());
        m.put("version", i.version());
        m.put("fileName", i.fileName());
        m.put("size", i.size());
        m.put("sha256", i.sha256());
        m.put("notes", i.notes());
        m.put("state", i.state());
        m.put("createdAt", text(i.createdAt()));
        m.put("createdByName", i.createdByName());
        m.put("readyAt", text(i.readyAt()));
        m.put("partsExpected", i.partsExpected());
        m.put("partsStored", i.partsStored());
        return m;
    }

    private static String text(Instant t) {
        return t == null ? null : t.toString();
    }

    private static OperatorActor actor(ConsolePrincipal principal, HttpServletRequest request) {
        if (principal == null || principal.organization() != null) {
            throw new IllegalStateException("agent installer routes: not a Platform Operator");
        }
        return new OperatorActor(principal.actor(), principal.actorName(), request.getRemoteAddr(),
                RequestNumber.current());
    }

    /**
     * Route rules: uploads by the Platform Operator, downloads by those who enroll computers and, for the landing page,
     * by anyone (D-282).
     */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/agent-installers", "release.manage"),
                    RouteRule.permission("POST", "/api/v1/agent-installers", "release.manage"),
                    RouteRule.permission("PUT", "/api/v1/agent-installers/{id}/parts/{part}", "release.manage"),
                    RouteRule.permission("POST", "/api/v1/agent-installers/{id}/completion", "release.manage"),
                    RouteRule.permission("DELETE", "/api/v1/agent-installers/{id}", "release.manage"),
                    RouteRule.permission("GET", "/api/v1/agent-installer", "device.enroll"),
                    RouteRule.permission("GET", "/api/v1/agent-installer/file", "device.enroll"),
                    RouteRule.open("GET", "/api/v1/public/agent-installer"),
                    RouteRule.open("GET", "/api/v1/public/agent-installer/file"));
        }
    }
}
