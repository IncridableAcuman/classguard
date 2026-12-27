package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.RouteRule;

/** Map 18.8 (D-234): the served description says what each route needs, taken from the enforced route rules. */
class ApiDescriptionAccessTest {

    private static Map<String, Object> op() {
        return new LinkedHashMap<>(Map.of("summary", "x"));
    }

    @Test
    void everyOperationWithARuleGetsItsAccessAndWhetherATokenMayCallIt() {
        Map<String, Object> devices = new LinkedHashMap<>(Map.of("get", op(), "post", op()));
        Map<String, Object> password = new LinkedHashMap<>(Map.of("put", op()));
        Map<String, Object> audit = new LinkedHashMap<>(Map.of("get", op()));
        Map<String, Object> me = new LinkedHashMap<>(Map.of("get", op()));
        Map<String, Object> beat = new LinkedHashMap<>(Map.of("post", op()));
        Map<String, Object> unknown = new LinkedHashMap<>(Map.of("get", op()));
        Map<String, Object> paths = new LinkedHashMap<>();
        paths.put("/api/v1/devices", devices);
        paths.put("/api/v1/me/password", password);
        paths.put("/api/v1/audit-events", audit);
        paths.put("/api/v1/me", me);
        paths.put("/agent/v1/heartbeat", beat);
        paths.put("/api/v1/nothing", unknown);
        Map<String, Object> root = new LinkedHashMap<>(Map.of("paths", paths));

        ApiDescriptionController.withAccess(root, List.of(
                RouteRule.permission("GET", "/api/v1/devices", "device.read"),
                RouteRule.permission("POST", "/api/v1/devices", "device.manage"),
                RouteRule.sessionVerified("PUT", "/api/v1/me/password"),
                RouteRule.permission("GET", "/api/v1/audit-events", "audit.read").wholeOrganization(),
                RouteRule.session("GET", "/api/v1/me"),
                RouteRule.enrollment("POST", "/agent/v1/heartbeat")));

        assertThat(access(devices, "get")).containsEntry("access", "permission")
                .containsEntry("permission", "device.read").containsEntry("apiToken", true);
        assertThat(access(devices, "post")).containsEntry("permission", "device.manage")
                .containsEntry("apiToken", false);
        assertThat(access(password, "put")).containsEntry("access", "session").containsEntry("verification", true)
                .containsEntry("apiToken", false);
        assertThat(access(audit, "get")).containsEntry("wholeOrganization", true).containsEntry("apiToken", true);
        assertThat(access(me, "get")).containsEntry("apiToken", false);
        assertThat(access(beat, "post")).containsEntry("access", "device_key").containsEntry("apiToken", false);
        assertThat(((Map<?, ?>) unknown.get("get")).containsKey(ApiDescriptionController.ACCESS)).isFalse();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> access(Map<String, Object> item, String method) {
        return (Map<String, Object>) ((Map<String, Object>) item.get(method)).get(ApiDescriptionController.ACCESS);
    }
}
