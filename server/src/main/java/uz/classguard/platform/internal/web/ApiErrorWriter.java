package uz.classguard.platform.internal.web;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.json.JsonWriter;
import uz.classguard.platform.api.ApiError;

/** Writes the error body of SRS §6.1 from filters, where no controller runs. */
final class ApiErrorWriter {

    private ApiErrorWriter() {
    }

    static void write(HttpServletResponse response, int status, String code, String message) throws IOException {
        ApiError error = ApiError.of(code, message);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", error.code());
        body.put("message", error.message());
        body.put("requestId", error.requestId());
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(JsonWriter.standard().writeToString(body));
    }
}
