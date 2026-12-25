package uz.classguard.identity.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Constructor;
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
import uz.classguard.identity.internal.reset.ResetToken;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;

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

    private static ResetToken token(String value) throws Exception {
        Constructor<ResetToken> c = ResetToken.class.getDeclaredConstructor(String.class);
        c.setAccessible(true);
        return c.newInstance(value);
    }

    @Test
    void startShowsTheLinkOnceAfterTheHash() throws Exception {
        UUID user = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        String value = "A".repeat(43);
        when(resets.start(eq(owner), eq(user), eq("lost"), any(), any())).thenReturn(
                new PasswordResets.Start.Started(id, token(value), Instant.parse("2026-12-25T11:00:00Z")));
        mvc.perform(post("/api/v1/users/" + user + "/password-reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"lost\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.link").value("https://localhost:80/password-reset#" + value))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-25T11:00:00Z"));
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
    void completionAnswers() throws Exception {
        String body = "{\"token\":\"t\",\"newPassword\":\"p\",\"factorCode\":\"1\"}";
        when(resets.complete(eq("t"), eq("p"), eq("1"), any(), any()))
                .thenReturn(new PasswordResets.Completion.Completed(), new PasswordResets.Completion.LinkRefused(),
                        new PasswordResets.Completion.FactorRefused(),
                        new PasswordResets.Completion.FactorNotAvailable(), new PasswordResets.Completion.Busy());
        mvc.perform(post("/api/v1/password-resets/complete").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/password-resets/complete").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("link_refused"));
        mvc.perform(post("/api/v1/password-resets/complete").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("code_refused"));
        mvc.perform(post("/api/v1/password-resets/complete").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("verification_required"));
        mvc.perform(post("/api/v1/password-resets/complete").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "5"));
        mvc.perform(post("/api/v1/password-resets/complete").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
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
