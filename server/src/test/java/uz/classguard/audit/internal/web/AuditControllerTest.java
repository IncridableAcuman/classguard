package uz.classguard.audit.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import uz.classguard.audit.internal.AuditReading;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of {@code GET /api/v1/audit-events} (SRS §6.3) with the service replaced. */
class AuditControllerTest {

    private final AuditReading reading = mock(AuditReading.class);
    private MockMvc mvc;
    private ConsolePrincipal owner;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AuditController(reading, org.mockito.Mockito.mock(uz.classguard.audit.internal.AuditChains.class)))
                .setControllerAdvice(new StorageExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        owner = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Owner",
                UUID.randomUUID(), Set.of("audit.read"), Instant.parse("2026-12-25T10:30:00Z"), null);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void filtersArePassedAndTheFieldsOfSrsAreShown() throws Exception {
        UUID actor = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        AuditReading.Filter filter = new AuditReading.Filter(Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-26T00:00:00Z"), actor, "user.disabled", null, 50L, 10);
        when(reading.read(eq(owner), eq(filter), any(), any())).thenReturn(new AuditReading.Page(List.of(
                new AuditReading.Entry(id, 49, Instant.parse("2026-12-25T09:00:00Z"), "user", actor, "Owner",
                        "user.disabled", "user", UUID.randomUUID(), "t@x.org", "success", "10.0.0.1",
                        "a".repeat(64))), 49L));
        mvc.perform(get("/api/v1/audit-events").param("from", "2026-12-01T00:00:00Z")
                .param("to", "2026-12-26T00:00:00Z").param("actor", actor.toString())
                .param("action", "user.disabled").param("cursor", "50").param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].time").value("2026-12-25T09:00:00Z"))
                .andExpect(jsonPath("$.items[0].actor.name").value("Owner"))
                .andExpect(jsonPath("$.items[0].action").value("user.disabled"))
                .andExpect(jsonPath("$.items[0].result").value("success"))
                .andExpect(jsonPath("$.items[0].address").value("10.0.0.1"))
                .andExpect(jsonPath("$.items[0].chainValue").value("a".repeat(64)))
                .andExpect(jsonPath("$.items[0].details").doesNotExist())
                .andExpect(jsonPath("$.nextCursor").value("49"));
    }

    @Test
    void anEmptyResultIsAnEmptyList() throws Exception {
        when(reading.read(eq(owner), any(), any(), any())).thenReturn(new AuditReading.Page(List.of(), null));
        mvc.perform(get("/api/v1/audit-events")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void malformedFiltersAre422WithTheField() throws Exception {
        mvc.perform(get("/api/v1/audit-events").param("from", "yesterday"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("from"));
        mvc.perform(get("/api/v1/audit-events").param("actor", "me"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("actor"));
        mvc.perform(get("/api/v1/audit-events").param("cursor", "x"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("cursor"));
        mvc.perform(get("/api/v1/audit-events").param("limit", "99999999999"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("limit"));
        verifyNoInteractions(reading);
    }
}
