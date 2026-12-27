package uz.classguard.device.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.device.internal.DeviceDirectory;
import uz.classguard.device.internal.DeviceExport;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code GET /api/v1/device-export} (FR-ADM-003, {@code data.export}): the filtered device list as CSV, UTF-8 with a
 * byte order mark, the same filters as {@code GET /api/v1/devices} (without cursor and limit). No devices: the
 * heading line only. A value a spreadsheet would read as a formula gets a leading apostrophe (AC-14.3). 403 without
 * {@code device.read}; 422 {@code export_too_large} above {@link DeviceExport#MAX_DEVICES} devices (narrow the filter).
 */
@RestController
class DeviceExportController {

    private final DeviceExport export;

    DeviceExportController(DeviceExport export) {
        this.export = export;
    }

    @GetMapping(path = "/api/v1/device-export")
    ResponseEntity<?> export(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "state", required = false) String state,
            @RequestParam(name = "connection", required = false) String connection,
            @RequestParam(name = "os", required = false) String os,
            @RequestParam(name = "groupId", required = false) String groupId,
            @RequestParam(name = "roomId", required = false) String roomId,
            @RequestParam(name = "branchId", required = false) String branchId,
            @RequestParam(name = "tag", required = false) String tag,
            @RequestParam(name = "sort", required = false) String sort,
            HttpServletRequest request) {
        UUID group = null;
        if (groupId != null && (group = DeviceAnswers.uuid(groupId)) == null) {
            return DeviceAnswers.invalid("groupId");
        }
        UUID room = null;
        if (roomId != null && (room = DeviceAnswers.uuid(roomId)) == null) {
            return DeviceAnswers.invalid("roomId");
        }
        UUID branch = null;
        if (branchId != null && (branch = DeviceAnswers.uuid(branchId)) == null) {
            return DeviceAnswers.invalid("branchId");
        }
        DeviceDirectory.Filter filter = new DeviceDirectory.Filter(search, state, connection, os, group, room, tag,
                sort, null, null, branch);
        try {
            return export.export(principal, filter, RequestNumber.current(), request.getRemoteAddr())
                    .<ResponseEntity<?>>map(t -> {
                        StringBuilder csv = new StringBuilder("\uFEFF").append(row(DeviceExport.COLUMNS));
                        t.rows().forEach(r -> csv.append(row(r)));
                        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                                .header(HttpHeaders.CONTENT_DISPOSITION,
                                        "attachment; filename=\"classguard-devices.csv\"")
                                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                                .body(csv.toString());
                    })
                    .orElseGet(() -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                            .body(new ApiError("forbidden", "Not permitted.", null, RequestNumber.current())));
        } catch (DeviceExport.TooMany e) {
            return ResponseEntity.unprocessableContent().body(new ApiError("export_too_large",
                    "More than " + DeviceExport.MAX_DEVICES + " devices match; narrow the filter.", null,
                    RequestNumber.current()));
        }
    }

    /** One CSV line (RFC 4180, CRLF); a formula-like value stays text (AC-14.3), values come from devices. */
    static String row(List<String> values) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                line.append(',');
            }
            line.append(cell(values.get(i)));
        }
        return line.append("\r\n").toString();
    }

    static String cell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String v = value;
        char first = v.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            v = "'" + v;
        }
        if (v.indexOf(',') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0
                || v.startsWith("'")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    @ExceptionHandler(InvalidInput.class)
    ResponseEntity<ApiError> invalidInput(InvalidInput e) {
        return DeviceAnswers.invalid(e.field());
    }
}
