package uz.classguard.identity.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.identity.internal.users.UserAdministration;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of the user and invitation routes (SRS §6.2) with the service replaced; no database. */
class UserControllerTest {

    private final UserAdministration users = mock(UserAdministration.class);
    private MockMvc mvc;
    private ConsolePrincipal owner;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new UserController(users))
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
    void listShowsUsersWithRevision() throws Exception {
        UUID id = UUID.randomUUID();
        when(users.list(owner, null, null)).thenReturn(new UserAdministration.Page(List.of(
                new UserAdministration.UserView(id, "A", "a@x.org", "read_only_operator", "active", 3)), null));
        mvc.perform(get("/api/v1/users")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].role").value("read_only_operator"))
                .andExpect(jsonPath("$.items[0].revision").value(3))
                .andExpect(jsonPath("$.items[0].emailVerified").value(false))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void changeAnswers() throws Exception {
        UUID id = UUID.randomUUID();
        when(users.change(eq(owner), eq(id), eq(new UserAdministration.ChangeRequest(null, "disabled", 2L)), any(),
                any()))
                .thenReturn(new UserAdministration.Change.LastOwner());
        mvc.perform(patch("/api/v1/users/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"disabled\",\"revision\":2}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("state_conflict"));
        when(users.change(eq(owner), eq(id), eq(new UserAdministration.ChangeRequest(null, "disabled", 1L)), any(),
                any()))
                .thenReturn(new UserAdministration.Change.OldRevision());
        mvc.perform(patch("/api/v1/users/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"disabled\",\"revision\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("old_revision"));
        mvc.perform(patch("/api/v1/users/xyz").contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"disabled\",\"revision\":1}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("not_found"));
        // D-187: a change beyond the actor's own permissions or scope.
        when(users.change(eq(owner), eq(id), eq(new UserAdministration.ChangeRequest("owner", null, 3L)), any(),
                any())).thenReturn(new UserAdministration.Change.NotPermitted());
        mvc.perform(patch("/api/v1/users/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"owner\",\"revision\":3}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("permission_missing"));
        // D-186: a scope with a malformed identity is a wrong value.
        mvc.perform(patch("/api/v1/users/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"organizationWide\":false,\"rooms\":[\"x\"]},\"revision\":3}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("scope"));
    }

    @Test
    void aLimitedScopeIsPassedOn() throws Exception {
        UUID id = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UserAdministration.ScopeRequest scope = new UserAdministration.ScopeRequest(false, java.util.Set.of(),
                java.util.Set.of(room));
        when(users.change(eq(owner), eq(id), eq(new UserAdministration.ChangeRequest(null, null, null, scope, 4L)),
                any(), any())).thenReturn(new UserAdministration.Change.Changed(new UserAdministration.UserView(id,
                        "N", "n@x.org", "read_only_operator", null, null, new UserAdministration.ScopeView(false,
                                List.of(), List.of(new UserAdministration.ScopeEntry(room, "Room 1", room))),
                        "active", 5, true, true)));
        mvc.perform(patch("/api/v1/users/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"scope\":{\"organizationWide\":false,\"rooms\":[\"" + room + "\"]},\"revision\":4}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.scope.organizationWide").value(false))
                .andExpect(jsonPath("$.scope.rooms[0].name").value("Room 1"))
                .andExpect(jsonPath("$.manageable").value(true))
                .andExpect(jsonPath("$.emailVerified").value(true));
    }

    @Test
    void aNewAccountShowsItsOneTimePasswordOnceAndNamesEveryRefusal() throws Exception {
        UUID id = UUID.randomUUID();
        when(users.create(eq(owner), eq("p@x.org"), eq("Pupil Teacher"), eq("owner"), eq(null), eq(null), any(),
                any())).thenReturn(new UserAdministration.Creation.Created(new UserAdministration.UserView(id,
                        "Pupil Teacher", "p@x.org", "owner", "active", 1), "k7Rm-xP3d-Ws9q-HtZ4"),
                new UserAdministration.Creation.AlreadyExists(), new UserAdministration.Creation.NotPermitted(),
                new UserAdministration.Creation.Busy());
        String request = "{\"email\":\"p@x.org\",\"name\":\"Pupil Teacher\",\"role\":\"owner\"}";
        mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.user.id").value(id.toString()))
                .andExpect(jsonPath("$.user.name").value("Pupil Teacher"))
                .andExpect(jsonPath("$.temporaryPassword").value("k7Rm-xP3d-Ws9q-HtZ4"));
        mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("already_exists"))
                .andExpect(jsonPath("$.field").value("email"));
        mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isServiceUnavailable());
        when(users.create(eq(owner), eq("bad"), any(), any(), any(), any(), any(), any()))
                .thenThrow(new InvalidInput("email"));
        mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"bad\",\"name\":\"N\",\"role\":\"owner\"}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("email"));
    }

    @Test
    void anUnreadableBodyIs400() throws Exception {
        mvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content("[1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(users);
    }
}
