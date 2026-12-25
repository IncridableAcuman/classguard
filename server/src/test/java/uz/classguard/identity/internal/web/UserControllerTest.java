package uz.classguard.identity.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.identity.internal.users.UserAdministration;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.InvitationToken;
import uz.classguard.organization.api.Invitations;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;

/** Answers of the user and invitation routes (SRS §6.2) with the service replaced; no database. */
class UserControllerTest {

    private final UserAdministration users = mock(UserAdministration.class);
    private MockMvc mvc;
    private ConsolePrincipal owner;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new UserController(users))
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
    void listShowsUsersWithRevision() throws Exception {
        UUID id = UUID.randomUUID();
        when(users.list(owner, null, null)).thenReturn(new UserAdministration.Page(List.of(
                new UserAdministration.UserView(id, "A", "a@x.org", "read_only_operator", "active", 3)), null));
        mvc.perform(get("/api/v1/users")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].role").value("read_only_operator"))
                .andExpect(jsonPath("$.items[0].revision").value(3))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void changeAnswers() throws Exception {
        UUID id = UUID.randomUUID();
        when(users.change(eq(owner), eq(id), eq(null), eq("disabled"), eq(2L), any(), any()))
                .thenReturn(new UserAdministration.Change.LastOwner());
        mvc.perform(patch("/api/v1/users/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"disabled\",\"revision\":2}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("state_conflict"));
        when(users.change(eq(owner), eq(id), eq(null), eq("disabled"), eq(1L), any(), any()))
                .thenReturn(new UserAdministration.Change.OldRevision());
        mvc.perform(patch("/api/v1/users/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"disabled\",\"revision\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("old_revision"));
        mvc.perform(patch("/api/v1/users/xyz").contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"disabled\",\"revision\":1}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("not_found"));
    }

    @Test
    void invitationShowsTheLinkOnceAndRefusesAnActiveAddress() throws Exception {
        UUID id = UUID.randomUUID();
        when(users.invite(eq(owner), eq("p@x.org"), eq("owner"), any(), any())).thenReturn(
                new UserAdministration.Invitation.Invited(new Invitations.Issued(id, new InvitationToken("tok-1"),
                        Instant.parse("2026-12-28T10:00:00Z"))));
        String body = mvc.perform(post("/api/v1/invitations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"p@x.org\",\"role\":\"owner\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-28T10:00:00Z"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("/invitation#tok-1");
        when(users.invite(eq(owner), eq("q@x.org"), eq("owner"), any(), any()))
                .thenReturn(new UserAdministration.Invitation.AlreadyActive());
        mvc.perform(post("/api/v1/invitations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"q@x.org\",\"role\":\"owner\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("already_exists"));
    }

    @Test
    void cancellationAnswers() throws Exception {
        UUID id = UUID.randomUUID();
        when(users.cancelInvitation(eq(owner), eq(id), any(), any())).thenReturn(Invitations.Cancellation.CANCELLED);
        mvc.perform(delete("/api/v1/invitations/" + id)).andExpect(status().isNoContent());
        UUID used = UUID.randomUUID();
        when(users.cancelInvitation(eq(owner), eq(used), any(), any())).thenReturn(Invitations.Cancellation.NOT_OPEN);
        mvc.perform(delete("/api/v1/invitations/" + used)).andExpect(status().isConflict());
        UUID foreign = UUID.randomUUID();
        when(users.cancelInvitation(eq(owner), eq(foreign), any(), any()))
                .thenReturn(Invitations.Cancellation.NOT_FOUND);
        mvc.perform(delete("/api/v1/invitations/" + foreign)).andExpect(status().isNotFound());
    }

    @Test
    void acceptanceAnswers() throws Exception {
        when(users.accept(eq("good"), eq("N"), eq("Tashkent-river-42"), any(), any()))
                .thenReturn(new UserAdministration.Acceptance.Accepted(UUID.randomUUID()));
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"good\",\"name\":\"N\",\"password\":\"Tashkent-river-42\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nextStep").value("register_factor"));
        when(users.accept(eq("used"), any(), any(), any(), any()))
                .thenReturn(new UserAdministration.Acceptance.LinkRefused());
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"used\",\"name\":\"N\",\"password\":\"Tashkent-river-42\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("link_refused"));
        when(users.accept(eq("weak"), any(), eq("password1234"), any(), any())).thenThrow(new InvalidInput("password"));
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"weak\",\"name\":\"N\",\"password\":\"password1234\"}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("password"));
    }

    @Test
    void anUnreadableBodyIs400() throws Exception {
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON).content("[1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(users);
    }
}
