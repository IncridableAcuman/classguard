package uz.classguard.identity.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.identity.internal.users.EmployeeDirectory;
import uz.classguard.identity.internal.users.UserAdministration.ScopeEntry;
import uz.classguard.identity.internal.users.UserAdministration.ScopeView;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of {@code GET /api/v1/directory} (map 4.12) with the service replaced; no database. */
class DirectoryControllerTest {

    private final EmployeeDirectory directory = mock(EmployeeDirectory.class);
    private MockMvc mvc;
    private ConsolePrincipal reader;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new DirectoryController(directory))
                .setControllerAdvice(new StorageExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        reader = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Reader",
                UUID.randomUUID(), Permissions.of("read_only"), Instant.parse("2026-12-26T10:30:00Z"), null);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(reader, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void showsPeopleWithDepartmentAndScopeButNoStateOrRevision() throws Exception {
        UUID id = UUID.randomUUID();
        UUID department = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UUID next = UUID.randomUUID();
        when(directory.list(eq(reader), eq(new EmployeeDirectory.Filter("ali", department, branch)), isNull(),
                eq(20))).thenReturn(new EmployeeDirectory.Page(List.of(new EmployeeDirectory.Person(id, "Ali",
                        "ali@s.test", "Informatika o'qituvchisi", "+998 90 123-45-67", "custom", "Teacher", department, "Informatika",
                        new ScopeView(false, List.of(), List.of(new ScopeEntry(room, "101", branch))))), next));
        mvc.perform(get("/api/v1/directory").param("search", "ali").param("department", department.toString())
                .param("branch", branch.toString()).param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].email").value("ali@s.test"))
                .andExpect(jsonPath("$.items[0].customRoleName").value("Teacher"))
                .andExpect(jsonPath("$.items[0].jobTitle").value("Informatika o'qituvchisi"))
                .andExpect(jsonPath("$.items[0].workPhone").value("+998 90 123-45-67"))
                .andExpect(jsonPath("$.items[0].department.name").value("Informatika"))
                .andExpect(jsonPath("$.items[0].scope.organizationWide").value(false))
                .andExpect(jsonPath("$.items[0].scope.rooms[0].branchId").value(branch.toString()))
                .andExpect(jsonPath("$.items[0].state").doesNotExist())
                .andExpect(jsonPath("$.items[0].revision").doesNotExist())
                .andExpect(jsonPath("$.nextCursor").value(next.toString()));
    }

    @Test
    void aPersonWithoutDepartmentHasNull() throws Exception {
        when(directory.list(eq(reader), eq(EmployeeDirectory.Filter.NONE), isNull(), isNull()))
                .thenReturn(new EmployeeDirectory.Page(List.of(new EmployeeDirectory.Person(UUID.randomUUID(), "B",
                        "b@s.test", null, null, "owner", null, null, null, new ScopeView(true, List.of(), List.of()))), null));
        mvc.perform(get("/api/v1/directory")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].department").value((Object) null))
                .andExpect(jsonPath("$.items[0].jobTitle").value((Object) null))
                .andExpect(jsonPath("$.items[0].scope.organizationWide").value(true))
                .andExpect(jsonPath("$.nextCursor").value((Object) null));
    }

    @Test
    void malformedValuesAnswer422() throws Exception {
        mvc.perform(get("/api/v1/directory").param("department", "x")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("department"));
        mvc.perform(get("/api/v1/directory").param("cursor", "x")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("cursor"));
        mvc.perform(get("/api/v1/directory").param("limit", "many")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("limit"));
        verifyNoInteractions(directory);
        when(directory.list(any(), any(), any(), any())).thenThrow(new InvalidInput("search"));
        mvc.perform(get("/api/v1/directory").param("search", "x")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("search"));
    }
}
