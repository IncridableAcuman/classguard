package uz.classguard.device.internal.web;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import uz.classguard.device.internal.DeviceDirectory;
import uz.classguard.device.internal.DeviceGroups;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.RequestNumber;

/** JSON shapes and error answers shared by the device controllers (SRS §6.3 fields only). */
final class DeviceAnswers {

    private DeviceAnswers() {
    }

    static Map<String, Object> listed(DeviceDirectory.Listed d) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", d.id().toString());
        item.put("name", d.name());
        item.put("os", d.os());
        item.put("connection", d.connection());
        item.put("stale", d.stale());
        item.put("lastSeen", time(d.lastSeen()));
        item.put("state", d.state());
        item.put("agentVersion", d.agentVersion());
        item.put("tags", d.tags());
        // D-273: only in the list.
        if (d.seen() != null) {
            DeviceDirectory.Seen seen = d.seen();
            item.put("room", seen.room() == null ? null : Map.of("id", seen.room().id().toString(), "name",
                    seen.room().name(), "branchId", seen.room().branchId().toString(), "branchName",
                    seen.room().branchName()));
            item.put("session", seen.sessionAccount() == null ? null : Map.of("account", seen.sessionAccount(),
                    "administrator", seen.sessionAdministrator()));
            item.put("addresses", seen.addresses());
        }
        return item;
    }

    static Map<String, Object> details(DeviceDirectory.Details d) {
        Map<String, Object> item = listed(d.device());
        item.put("osVersion", d.osVersion());
        item.put("ownership", d.ownership());
        item.put("groups", d.groups().stream().map(g -> Map.of("id", g.id().toString(), "name", g.name())).toList());
        item.put("keyProtection", d.keyProtection());
        item.put("suspectedCopy", d.suspectedCopy());
        item.put("possibleEarlierDevice", d.possibleEarlierDevice() == null ? null
                : d.possibleEarlierDevice().toString());
        item.put("createdAt", time(d.createdAt()));
        item.put("activatedAt", time(d.activatedAt()));
        item.put("revokedAt", time(d.revokedAt()));
        item.put("retirementRequestedAt", time(d.retirementRequestedAt()));
        item.put("retiredAt", time(d.retiredAt()));
        item.put("removalConfirmed", d.removalConfirmed());
        item.put("revision", d.revision());
        item.put("credential", d.credential() == null ? null : credential(d.credential()));
        item.put("room", d.room() == null ? null : Map.of("id", d.room().id().toString(), "name", d.room().name(),
                "branchId", d.room().branchId().toString(), "branchName", d.room().branchName()));
        item.put("session", d.session() == null ? null : Map.of("account", d.session().account(), "administrator",
                d.session().administrator()));
        return item;
    }

    /** Credential metadata (fingerprint of the key, times, state); never the key itself. */
    static Map<String, Object> credential(DeviceDirectory.Credential c) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("fingerprint", c.fingerprint());
        item.put("state", c.state());
        item.put("startedAt", time(c.startedAt()));
        item.put("expiresAt", time(c.expiresAt()));
        item.put("firstUsedAt", time(c.firstUsedAt()));
        item.put("endedAt", time(c.endedAt()));
        item.put("endReason", c.endReason());
        item.put("keyProtection", c.keyProtection());
        return item;
    }

    static Map<String, Object> group(DeviceGroups.Group g) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", g.id().toString());
        item.put("name", g.name());
        item.put("deviceCount", g.deviceCount());
        item.put("policies", g.policies());
        item.put("revision", g.revision());
        return item;
    }

    static Map<String, Object> page(List<?> items, String nextCursor) {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", items);
        answer.put("nextCursor", nextCursor);
        answer.put("serverTime", Instant.now().toString());
        return answer;
    }

    static String time(Instant value) {
        return value == null ? null : value.toString();
    }

    static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("not_found", "Not found."));
    }

    static ResponseEntity<ApiError> conflict(String code, String message, String field) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(code, message, field,
                RequestNumber.current()));
    }

    static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }

    static ResponseEntity<ApiError> malformed() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }
}
