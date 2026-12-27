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
import uz.classguard.device.internal.DeviceTasks;
import uz.classguard.device.internal.SoftwarePackages;
import uz.classguard.device.internal.SoftwarePackages.Change;
import uz.classguard.device.internal.SoftwarePackages.Download;
import uz.classguard.device.internal.SoftwarePackages.Package;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.RequestNumber;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * Software deployment (map 9.7 to 9.12, D-258).
 * <ul>
 * <li>{@code GET /api/v1/software-packages} ({@code device.read}): the packages and the part size.</li>
 * <li>{@code POST /api/v1/software-packages} {@code {name, version, fileName, silent?, programName?, size}}
 * ({@code device.manage}, fresh verification): starts an upload, 201; 409 {@code name_used}. With
 * {@code purpose: "file"} (D-269) only {@code fileName} and {@code size}: a plain file for the ClassGuard folder.
 * {@code PUT .../{id}/parts/{part}} {@code {data}} (base64, 512 KiB); {@code POST .../{id}/completion} (409
 * {@code parts_missing}, {@code not_msi}, {@code not_exe}, {@code state_conflict}); {@code DELETE .../{id}} archives
 * a ready package or deletes an unfinished upload.</li>
 * <li>{@code POST /api/v1/software-deployments} {@code {kind, packageId?, programName?, level, targetId?}}, kind
 * {@code install}, {@code uninstall} or {@code file} (D-269, a plain file)
 * ({@code device.manage}, fresh verification): install or uninstall on a computer, room, branch or the organization;
 * 201 {@code {batchId, tasks, skipped}}; 409 {@code device_not_active} when no computer is usable.
 * {@code GET /api/v1/software-deployments?packageId=} and {@code GET /api/v1/software-deployments/{batch}}
 * ({@code device.read}): deployments with the number of computers per state, and the computers of one.</li>
 * <li>{@code GET /agent/v1/software/{id}/file}: the package for the agent of the device key, only while its device
 * has an open install task for it; 503 {@code overloaded} with Retry-After while too many downloads run.</li>
 * </ul>
 */
@RestController
class SoftwareController {

    record StartBody(String purpose, String name, String version, String fileName, String silent, String programName,
            Long size) {
    }

    record PartBody(String data) {
    }

    record DeployBody(String kind, String packageId, String programName, String level, String targetId) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final SoftwarePackages packages;
    private final DeviceTasks tasks;

    SoftwareController(SoftwarePackages packages, DeviceTasks tasks) {
        this.packages = packages;
        this.tasks = tasks;
    }

    @GetMapping(path = "/api/v1/software-packages", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal) {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", packages.list(principal).stream().map(SoftwareController::pkg).toList());
        answer.put("partSize", SoftwarePackages.PART_SIZE);
        answer.put("maxSize", SoftwarePackages.MAX_SIZE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(answer);
    }

    @PostMapping(path = "/api/v1/software-packages", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> start(@RequestBody StartBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        if (body.purpose() != null && !"installer".equals(body.purpose()) && !"file".equals(body.purpose())) {
            return DeviceAnswers.invalid("purpose");
        }
        if ("file".equals(body.purpose())) {
            return answer(packages.startFile(principal, body.fileName(), body.size(), RequestNumber.current(),
                    request.getRemoteAddr()), HttpStatus.CREATED);
        }
        return answer(packages.start(principal, body.name(), body.version(), body.fileName(), body.silent(),
                body.programName(), body.size(), RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.CREATED);
    }

    @PutMapping(path = "/api/v1/software-packages/{id}/parts/{part}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> part(@PathVariable("id") String id, @PathVariable("part") String part,
            @RequestBody PartBody body, @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID pkg = DeviceAnswers.uuid(id);
        if (pkg == null) {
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
        return answer(packages.storePart(principal, pkg, index, body.data()), HttpStatus.NO_CONTENT);
    }

    @PostMapping(path = "/api/v1/software-packages/{id}/completion", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> complete(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID pkg = DeviceAnswers.uuid(id);
        if (pkg == null) {
            return DeviceAnswers.notFound();
        }
        return answer(packages.complete(principal, pkg, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.OK);
    }

    @DeleteMapping(path = "/api/v1/software-packages/{id}")
    ResponseEntity<?> archive(@PathVariable("id") String id, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        UUID pkg = DeviceAnswers.uuid(id);
        if (pkg == null) {
            return DeviceAnswers.notFound();
        }
        return answer(packages.archive(principal, pkg, RequestNumber.current(), request.getRemoteAddr()),
                HttpStatus.NO_CONTENT);
    }

    @PostMapping(path = "/api/v1/software-deployments", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> deploy(@RequestBody DeployBody body, @AuthenticationPrincipal ConsolePrincipal principal,
            HttpServletRequest request) {
        if (body == null) {
            return DeviceAnswers.malformed();
        }
        UUID pkg = null;
        if (body.packageId() != null) {
            pkg = DeviceAnswers.uuid(body.packageId());
            if (pkg == null) {
                return DeviceAnswers.invalid("packageId");
            }
        }
        UUID target = null;
        if (body.targetId() != null) {
            target = DeviceAnswers.uuid(body.targetId());
            if (target == null) {
                return DeviceAnswers.invalid("targetId");
            }
        }
        return switch (tasks.software(principal, body.kind(), pkg, body.programName(), body.level(), target,
                RequestNumber.current(), request.getRemoteAddr())) {
            case DeviceTasks.Creation.Created c -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("batchId", c.tasks().get(0).batch().toString());
                m.put("tasks", c.tasks().size());
                m.put("skipped", c.skipped());
                yield ResponseEntity.status(HttpStatus.CREATED).body(m);
            }
            case DeviceTasks.Creation.NotFound n -> DeviceAnswers.notFound();
            case DeviceTasks.Creation.NoActiveDevice n -> ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiError.of("device_not_active", "No active computer to deploy to."));
            case DeviceTasks.Creation.Invalid i -> DeviceAnswers.invalid(i.field());
            case DeviceTasks.Creation.Unavailable u -> DeviceAnswers.conflict(u.code(), "Not available.", null);
        };
    }

    @GetMapping(path = "/api/v1/software-deployments", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> deployments(@RequestParam(name = "packageId", required = false) String packageId,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID pkg = null;
        if (packageId != null) {
            pkg = DeviceAnswers.uuid(packageId);
            if (pkg == null) {
                return DeviceAnswers.invalid("packageId");
            }
        }
        List<Map<String, Object>> items = tasks.deployments(principal, pkg).stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("batchId", d.batch().toString());
            m.put("kind", d.kind());
            m.put("packageId", d.packageId() == null ? null : d.packageId().toString());
            m.put("programName", d.programName());
            m.put("createdAt", text(d.createdAt()));
            m.put("createdBy", d.createdBy());
            m.put("states", d.states());
            return m;
        }).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("items", items));
    }

    @GetMapping(path = "/api/v1/software-deployments/{batch}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> deployment(@PathVariable("batch") String batch,
            @AuthenticationPrincipal ConsolePrincipal principal) {
        UUID id = DeviceAnswers.uuid(batch);
        if (id == null) {
            return DeviceAnswers.notFound();
        }
        List<DeviceTasks.DeploymentDevice> devices = tasks.deployment(principal, id);
        if (devices.isEmpty()) {
            return DeviceAnswers.notFound();
        }
        List<Map<String, Object>> items = devices.stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("deviceId", d.device().toString());
            m.put("deviceName", d.deviceName());
            m.put("task", DeviceTaskController.task(d.task()));
            return m;
        }).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("items", items));
    }

    @GetMapping(path = "/agent/v1/software/{id}/file")
    void file(@PathVariable("id") String id, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Object certificates = request.getAttribute(DeviceKeys.CERTIFICATE_ATTRIBUTE);
        UUID pkg = DeviceAnswers.uuid(id);
        Download download = pkg == null ? new Download.NotFound() : packages.forAgent(certificates, pkg);
        switch (download) {
            case Download.Refused r -> {
                write(response, HttpStatus.UNAUTHORIZED, ApiError.of("credential_refused", "Credential refused."));
                return;
            }
            case Download.NotFound n -> {
                write(response, HttpStatus.NOT_FOUND, ApiError.of("not_found", "Not found."));
                return;
            }
            case Download.Busy b -> {
                write(response, HttpStatus.SERVICE_UNAVAILABLE, ApiError.of("overloaded", "Try again later."));
                return;
            }
            case Download.File f -> {
                Optional<OrganizationId> org = packages.organizationOf(certificates);
                if (org.isEmpty()) {
                    write(response, HttpStatus.UNAUTHORIZED, ApiError.of("credential_refused", "Credential refused."));
                    return;
                }
                if (!packages.tryDownload()) {
                    response.setHeader("Retry-After", "60");
                    write(response, HttpStatus.SERVICE_UNAVAILABLE,
                            ApiError.of("overloaded", "The server is busy. Try again later."));
                    return;
                }
                try {
                    response.setStatus(200);
                    response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
                    response.setContentLengthLong(f.pkg().size());
                    response.setHeader("Cache-Control", "no-store");
                    packages.write(org.get(), f.pkg(), response.getOutputStream());
                } finally {
                    packages.downloadDone();
                }
            }
        }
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
            case Change.Done d -> d.pkg() == null || done == HttpStatus.NO_CONTENT
                    ? ResponseEntity.status(done).build()
                    : ResponseEntity.status(done).body(pkg(d.pkg()));
            case Change.NotFound n -> DeviceAnswers.notFound();
            case Change.Conflict c -> ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(c.code(),
                    switch (c.code()) {
                        case "parts_missing" -> "Parts of the package are missing.";
                        case "not_msi" -> "The file is not a Windows Installer package.";
                        case "not_exe" -> "The file is not a Windows program.";
                        case "name_used" -> "A package with this name and version exists.";
                        default -> "The package is not in a state that allows this.";
                    }, null, RequestNumber.current()));
            case Change.Invalid i -> DeviceAnswers.invalid(i.field());
        };
    }

    static Map<String, Object> pkg(Package p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id().toString());
        m.put("name", p.name());
        m.put("version", p.version());
        m.put("fileType", p.fileType());
        m.put("fileName", p.fileName());
        m.put("silent", p.silent());
        m.put("programName", p.programName());
        m.put("size", p.size());
        m.put("sha256", p.sha256());
        m.put("state", p.state());
        m.put("createdAt", text(p.createdAt()));
        m.put("createdByName", p.createdByName());
        m.put("readyAt", text(p.readyAt()));
        m.put("archivedAt", text(p.archivedAt()));
        m.put("partsExpected", p.partsExpected());
        m.put("partsStored", p.partsStored());
        return m;
    }

    private static String text(Instant t) {
        return t == null ? null : t.toString();
    }

    /** Route rules (D-258): starting an upload and deploying need device.manage and a fresh verification. */
    @Component
    static class Routes implements RouteRules {
        @Override
        public List<RouteRule> rules() {
            return List.of(
                    RouteRule.permission("GET", "/api/v1/software-packages", "device.read"),
                    RouteRule.verified("POST", "/api/v1/software-packages", "device.manage"),
                    RouteRule.permission("PUT", "/api/v1/software-packages/{id}/parts/{part}", "device.manage"),
                    RouteRule.permission("POST", "/api/v1/software-packages/{id}/completion", "device.manage"),
                    RouteRule.permission("DELETE", "/api/v1/software-packages/{id}", "device.manage"),
                    RouteRule.verified("POST", "/api/v1/software-deployments", "device.manage"),
                    RouteRule.permission("GET", "/api/v1/software-deployments", "device.read"),
                    RouteRule.permission("GET", "/api/v1/software-deployments/{batch}", "device.read"),
                    RouteRule.enrollment("GET", "/agent/v1/software/{id}/file"));
        }
    }
}
