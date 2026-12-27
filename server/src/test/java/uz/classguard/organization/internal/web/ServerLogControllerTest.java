package uz.classguard.organization.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ServerLog;

/** Map 18.9 (D-266): parameters and answer of GET /api/v1/operations/log. */
class ServerLogControllerTest {

    private final AtomicReference<ServerLog.Query> asked = new AtomicReference<>();
    private final ServerLogController controller = new ServerLogController(q -> {
        asked.set(q);
        return new ServerLog.Page(List.of(new ServerLog.Line(42, Instant.parse("2027-01-01T10:00:00Z"), "WARN",
                "uz.classguard.X", "hello", "req-1", null, false, "{\"message\":\"hello\"}")), true, 1,
                Instant.parse("2027-01-01T09:00:00Z"), Instant.parse("2027-01-01T08:00:00Z"));
    });

    @Test
    @SuppressWarnings("unchecked")
    void passesTheFiltersAndAnswersTheLines() {
        ResponseEntity<?> answer = controller.read("WARN", "mail", "req-1", "100", "50");
        assertThat(answer.getStatusCode().value()).isEqualTo(200);
        assertThat(asked.get()).isEqualTo(new ServerLog.Query("WARN", "mail", "req-1", 100L, 50));
        Map<String, Object> body = (Map<String, Object>) answer.getBody();
        assertThat(body).containsEntry("more", true).containsEntry("kept", 1L)
                .containsEntry("capacity", ServerLog.CAPACITY).containsEntry("startedAt", "2027-01-01T08:00:00Z");
        Map<String, Object> line = ((List<Map<String, Object>>) body.get("lines")).get(0);
        assertThat(line).containsEntry("number", 42L).containsEntry("level", "WARN")
                .containsEntry("request", "req-1").containsEntry("json", "{\"message\":\"hello\"}");
        assertThat(answer.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    void defaultsToTwoHundredLinesOfEveryLevel() {
        controller.read(null, null, null, null, null);
        assertThat(asked.get()).isEqualTo(new ServerLog.Query(null, null, null, null, 200));
        controller.read("", "", "", "", "");
        assertThat(asked.get().level()).isNull();
        assertThat(asked.get().limit()).isEqualTo(200);
    }

    @Test
    void refusesWrongParametersByName() {
        assertThat(field(controller.read("NOTICE", null, null, null, null))).isEqualTo("level");
        assertThat(field(controller.read(null, "x".repeat(201), null, null, null))).isEqualTo("text");
        assertThat(field(controller.read(null, null, "a b", null, null))).isEqualTo("request");
        assertThat(field(controller.read(null, null, null, "0", null))).isEqualTo("before");
        assertThat(field(controller.read(null, null, null, "x", null))).isEqualTo("before");
        assertThat(field(controller.read(null, null, null, null, "501"))).isEqualTo("limit");
        assertThat(field(controller.read(null, null, null, null, "0"))).isEqualTo("limit");
    }

    private static String field(ResponseEntity<?> answer) {
        assertThat(answer.getStatusCode().value()).isEqualTo(422);
        return ((ApiError) answer.getBody()).field();
    }
}
