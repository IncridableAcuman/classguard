package uz.classguard.identity.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.identity.internal.users.WorkDetails;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of the work details routes (D-194) with the service replaced; no database. */
class WorkDetailsControllerTest {

    private final WorkDetails details = mock(WorkDetails.class);
    private MockMvc mvc;
    private ConsolePrincipal owner;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new WorkDetailsController(details))
                .setControllerAdvice(new StorageExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        owner = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Owner",
                UUID.randomUUID(), Permissions.of("owner"), Instant.parse("2026-12-26T10:30:00Z"), null);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ownDetailsAreReadAndChanged() throws Exception {
        when(details.own(owner)).thenReturn(new WorkDetails.Details(null, "12345", 4));
        mvc.perform(get("/api/v1/me/details")).andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value((Object) null))
                .andExpect(jsonPath("$.workPhone").value("12345"))
                .andExpect(jsonPath("$.revision").value(4));
        when(details.changeOwn(eq(owner), eq("Direktor"), eq(null), any(), any()))
                .thenReturn(new WorkDetails.Change.Changed(new WorkDetails.Details("Direktor", null, 5)));
        mvc.perform(put("/api/v1/me/details").contentType(MediaType.APPLICATION_JSON)
                .content("{\"jobTitle\":\"Direktor\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("Direktor")).andExpect(jsonPath("$.revision").value(5));
        when(details.changeOwn(eq(owner), any(), eq("abc"), any(), any())).thenThrow(new InvalidInput("workPhone"));
        mvc.perform(put("/api/v1/me/details").contentType(MediaType.APPLICATION_JSON)
                .content("{\"workPhone\":\"abc\"}")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("workPhone"));
        mvc.perform(put("/api/v1/me/details").contentType(MediaType.APPLICATION_JSON).content("[1"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("malformed"));
    }

    @Test
    void anotherUsersDetailsAnswer() throws Exception {
        UUID id = UUID.randomUUID();
        when(details.of(owner, id)).thenReturn(Optional.of(new WorkDetails.Details("T", null, 2)));
        mvc.perform(get("/api/v1/users/" + id + "/details")).andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("T"));
        when(details.of(owner, id)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/users/" + id + "/details")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/x/details")).andExpect(status().isNotFound());

        String body = "{\"jobTitle\":\"T\",\"revision\":2}";
        when(details.changeOf(eq(owner), eq(id), eq("T"), eq(null), eq(2L), any(), any()))
                .thenReturn(new WorkDetails.Change.OldRevision());
        mvc.perform(put("/api/v1/users/" + id + "/details").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("old_revision"));
        when(details.changeOf(eq(owner), eq(id), eq("T"), eq(null), eq(2L), any(), any()))
                .thenReturn(new WorkDetails.Change.NotPermitted());
        mvc.perform(put("/api/v1/users/" + id + "/details").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("permission_missing"));
        when(details.changeOf(eq(owner), eq(id), eq("T"), eq(null), eq(2L), any(), any()))
                .thenReturn(new WorkDetails.Change.NotFound());
        mvc.perform(put("/api/v1/users/" + id + "/details").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        when(details.changeOf(eq(owner), eq(id), eq("T"), eq(null), eq(2L), any(), any()))
                .thenReturn(new WorkDetails.Change.Changed(new WorkDetails.Details("T", null, 3)));
        mvc.perform(put("/api/v1/users/" + id + "/details").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(3));
    }
}
