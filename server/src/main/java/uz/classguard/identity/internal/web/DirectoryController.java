package uz.classguard.identity.internal.web;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.users.EmployeeDirectory;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.RequestNumber;

/**
 * {@code GET /api/v1/directory} (map 4.12, register §1.35): one page of the active people of the own organization with
 * their work details, for every open session ({@link DirectoryRoutes}). Filters {@code search}, {@code department},
 * {@code branch}; a malformed identity or a wrong text answers 422 {@code invalid_value}.
 */
@RestController
class DirectoryController {

    private final EmployeeDirectory directory;

    DirectoryController(EmployeeDirectory directory) {
        this.directory = directory;
    }

    @GetMapping(path = "/api/v1/directory", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> list(@AuthenticationPrincipal ConsolePrincipal principal,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "department", required = false) String department,
            @RequestParam(name = "branch", required = false) String branch,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "limit", required = false) String limit) {
        Integer size;
        try {
            size = limit == null ? null : Integer.valueOf(limit);
        } catch (NumberFormatException e) {
            return invalid("limit");
        }
        EmployeeDirectory.Page page = directory.list(principal,
                new EmployeeDirectory.Filter(search, uuid(department, "department"), uuid(branch, "branch")),
                uuid(cursor, "cursor"), size);
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("items", page.items().stream().map(DirectoryController::person).toList());
        answer.put("nextCursor", page.nextCursor() == null ? null : page.nextCursor().toString());
        answer.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(answer);
    }

    private static Map<String, Object> person(EmployeeDirectory.Person p) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", p.id().toString());
        item.put("name", p.name());
        item.put("email", p.email());
        item.put("jobTitle", p.jobTitle());
        item.put("workPhone", p.workPhone());
        item.put("role", p.role());
        item.put("customRoleName", p.customRoleName());
        Map<String, Object> department = null;
        if (p.departmentId() != null) {
            department = new LinkedHashMap<>();
            department.put("id", p.departmentId().toString());
            department.put("name", p.departmentName());
        }
        item.put("department", department);
        item.put("scope", UserController.scope(p.scope()));
        return item;
    }

    private static UUID uuid(String value, String field) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new InvalidInput(field);
        }
    }

    @ExceptionHandler(InvalidInput.class)
    ResponseEntity<ApiError> invalidInput(InvalidInput e) {
        return invalid(e.field());
    }

    private static ResponseEntity<ApiError> invalid(String field) {
        return ResponseEntity.unprocessableContent().body(new ApiError("invalid_value", "Invalid value.", field,
                RequestNumber.current()));
    }
}
