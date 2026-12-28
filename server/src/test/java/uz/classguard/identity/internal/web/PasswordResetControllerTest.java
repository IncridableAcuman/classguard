package uz.classguard.identity.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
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
import uz.classguard.identity.internal.reset.PasswordResets;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of the FR-IAM-009 routes (SRS §6.2) with the service replaced. */
class PasswordResetControllerTest {

    private final PasswordResets resets = mock(PasswordResets.class);
    private final uz.classguard.identity.internal.reset.PasswordChange change =
            mock(uz.classguard.identity.internal.reset.PasswordChange.class);
    private MockMvc mvc;
    private ConsolePrincipal owner;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new PasswordResetController(resets, change))
                .setControllerAdvice(new StorageExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        owner = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Owner",
                UUID.randomUUID(), Permissions.of("owner"), Instant.parse("2026-12-25T10:30:00Z"), null);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(owner, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void startShowsTheNewOneTimePasswordOnceAndIsNotStored() throws Exception {
        UUID user = UUID.randomUUID();
        when(resets.start(eq(owner), eq(user), eq("lost"), any(), any())).thenReturn(
                new PasswordResets.Start.Started(user, "k7Rm-xP3d-Ws9q-HtZ4"), new PasswordResets.Start.Busy());
        mvc.perform(post("/api/v1/users/" + user + "/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"lost\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.userId").value(user.toString()))
                .andExpect(jsonPath("$.temporaryPassword").value("k7Rm-xP3d-Ws9q-HtZ4"))
                .andExpect(jsonPath("$.link").doesNotExist());
        mvc.perform(post("/api/v1/users/" + user + "/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"lost\"}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void startAnswersForOwnUnknownAndMalformed() throws Exception {
        UUID user = UUID.randomUUID();
        when(resets.start(eq(owner), eq(user), any(), any(), any())).thenReturn(new PasswordResets.Start.OwnAccount());
        mvc.perform(post("/api/v1/users/" + user + "/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"x\"}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));
        mvc.perform(post("/api/v1/users/not-a-uuid/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"x\"}")).andExpect(status().isNotFound());
        UUID other = UUID.randomUUID();
        when(resets.start(eq(owner), eq(other), any(), any(), any())).thenReturn(new PasswordResets.Start.NotFound());
        mvc.perform(post("/api/v1/users/" + other + "/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"x\"}")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
        when(resets.start(eq(owner), eq(user), eq(""), any(), any())).thenThrow(new InvalidInput("reason"));
        mvc.perform(post("/api/v1/users/" + user + "/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"\"}")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("reason"));
    }

    @Test
    void theFirstOwnPasswordKeepsThisSessionAndNamesEveryRefusal() throws Exception {
        String body = "{\"currentPassword\":\"once\",\"newPassword\":\"new\"}";
        when(change.initial(eq(owner), eq("once"), eq("new"), any(), any())).thenReturn(
                new uz.classguard.identity.internal.reset.PasswordChange.Result.Changed(0),
                new uz.classguard.identity.internal.reset.PasswordChange.Result.WrongCurrentPassword(),
                new uz.classguard.identity.internal.reset.PasswordChange.Result.NotRequired(),
                new uz.classguard.identity.internal.reset.PasswordChange.Result.Busy());
        var put = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/me/initial-password")
                .contentType(MediaType.APPLICATION_JSON).content(body);
        mvc.perform(put).andExpect(status().isNoContent()).andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(put).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("currentPassword"));
        mvc.perform(put).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("state_conflict"));
        mvc.perform(put).andExpect(status().isServiceUnavailable());
    }

    @Test
    void ownPasswordChangeClearsTheCookieAndNamesTheWrongField() throws Exception {
        String body = "{\"currentPassword\":\"old\",\"newPassword\":\"new\"}";
        when(change.change(eq(owner), eq("old"), eq("new"), any(), any())).thenReturn(
                new uz.classguard.identity.internal.reset.PasswordChange.Result.Changed(3),
                new uz.classguard.identity.internal.reset.PasswordChange.Result.WrongCurrentPassword(),
                new uz.classguard.identity.internal.reset.PasswordChange.Result.Busy());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/me/password")
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("__Host-cg_user=;")));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/me/password")
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("currentPassword"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/me/password")
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable());
    }
}
