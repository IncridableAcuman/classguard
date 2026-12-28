package uz.classguard.policy.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.policy.internal.Policies;
import uz.classguard.policy.internal.PolicyInvalid;
import uz.classguard.policy.internal.Settings;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of the policy routes (SRS §6.3) with the service replaced. */
class PolicyControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private final Policies policies = mock(Policies.class);
    private final AtomicBoolean verified = new AtomicBoolean(false);
    private MockMvc mvc;
    private ConsolePrincipal admin;
    private final UUID id = UUID.randomUUID();
    private final UUID group = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new PolicyController(policies, p -> verified.get()))
                .setControllerAdvice(new StorageExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        admin = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Admin",
                UUID.randomUUID(), Set.of("policy.read", "policy.manage"), NOW.plusSeconds(600), NOW);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Policies.Details details() {
        return new Policies.Details(id, "Lab", "active", new Settings(true, 5), NOW, "Admin", 1, false,
                List.of(new Policies.Version(1, new Settings(true, 10), NOW, UUID.randomUUID(), "Owner", null,
                        List.of(new Settings.Change("firewall", null, true)))),
                List.of(new Policies.GroupRef(group, "Room A")), NOW, null, 3);
    }

    @Test
    void listAndDetailsShowTheSrsFields() throws Exception {
        when(policies.list(admin, null, null)).thenReturn(new Policies.Page<>(List.of(new Policies.Listed(id, "Lab", 1,
                List.of(new Policies.GroupRef(group, "Room A")))), null));
        mvc.perform(get("/api/v1/policies")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].currentVersion").value(1))
                .andExpect(jsonPath("$.items[0].groups[0].name").value("Room A"));
        when(policies.details(admin, id)).thenReturn(Optional.of(details()));
        mvc.perform(get("/api/v1/policies/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.draft.settings.screenLockMinutes").value(5))
                .andExpect(jsonPath("$.draft.published").value(false))
                .andExpect(jsonPath("$.versions[0].publishedBy.name").value("Owner"))
                .andExpect(jsonPath("$.versions[0].changes[0].setting").value("firewall"))
                .andExpect(jsonPath("$.revision").value(3));
        mvc.perform(get("/api/v1/policies/not-an-id")).andExpect(status().isNotFound());
        when(policies.details(eq(admin), any())).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/policies/" + UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void createAnswers201409And422() throws Exception {
        when(policies.create(eq(admin), eq("Lab"), eq(Map.of("screenLockMinutes", 5)), any(), any())).thenReturn(
                new Policies.Result.Done(details()), new Policies.Result.NameUsed());
        String body = "{\"name\":\"Lab\",\"settings\":{\"screenLockMinutes\":5}}";
        mvc.perform(post("/api/v1/policies").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id.toString()));
        mvc.perform(post("/api/v1/policies").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("already_exists"));
        when(policies.create(eq(admin), eq("Bad"), any(), any(), any()))
                .thenThrow(new PolicyInvalid("settings.usbStorage"));
        mvc.perform(post("/api/v1/policies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Bad\",\"settings\":{\"usbStorage\":false}}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("settings.usbStorage"));
    }

    @Test
    void changeArchiveAndConflicts() throws Exception {
        when(policies.change(eq(admin), eq(id), eq(null), eq(Map.of("firewall", true)), eq(2L), any(), any()))
                .thenReturn(new Policies.Result.OldRevision());
        mvc.perform(patch("/api/v1/policies/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"settings\":{\"firewall\":true},\"revision\":2}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("old_revision"));
        when(policies.archive(eq(admin), eq(id), any(), any())).thenReturn(
                new Policies.Result.StateConflict("still_assigned"), new Policies.Result.Archived());
        mvc.perform(delete("/api/v1/policies/" + id)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"))
                .andExpect(jsonPath("$.field").value("still_assigned"));
        mvc.perform(delete("/api/v1/policies/" + id)).andExpect(status().isNoContent());
    }

    @Test
    void publishAndRestore() throws Exception {
        when(policies.publish(eq(admin), eq(id), eq(3L), eq(null), any(), any()))
                .thenReturn(new Policies.Result.Published(2, 4));
        mvc.perform(post("/api/v1/policies/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"revision\":3}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(2));
        when(policies.publish(eq(admin), eq(id), eq(null), eq(1), any(), any()))
                .thenReturn(new Policies.Result.StateConflict("unchanged"));
        mvc.perform(post("/api/v1/policies/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"restoreVersion\":1}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.field").value("unchanged"));
        mvc.perform(post("/api/v1/policies/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"revision\":3,\"restoreVersion\":1}")).andExpect(status().isUnprocessableContent());
    }

    /** SRS §6.3: "Session, V (not for preview)". */
    @Test
    void assignmentNeedsVerificationExceptForThePreview() throws Exception {
        when(policies.assign(eq(admin), eq(id), eq(List.of(group)), eq(true), any(), any())).thenReturn(
                new Policies.Result.Assignment(Map.of("linux", 2L), 2, List.of(new Policies.GroupRef(group, "A")),
                        false));
        mvc.perform(put("/api/v1/policies/" + id + "/assignments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"groupIds\":[\"" + group + "\"],\"previewOnly\":true}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.affectedDevices.linux").value(2))
                .andExpect(jsonPath("$.totalDevices").value(2))
                .andExpect(jsonPath("$.changed").value(false));
        mvc.perform(put("/api/v1/policies/" + id + "/assignments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"groupIds\":[\"" + group + "\"]}")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("verification_required"));
        verified.set(true);
        when(policies.assign(eq(admin), eq(id), eq(List.of(group)), eq(false), any(), any()))
                .thenReturn(new Policies.Result.StateConflict("no_published_version"));
        mvc.perform(put("/api/v1/policies/" + id + "/assignments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"groupIds\":[\"" + group + "\"]}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.field").value("no_published_version"));
    }

    @Test
    void malformedGroupIdentitiesAre422BeforeTheService() throws Exception {
        verified.set(true);
        mvc.perform(put("/api/v1/policies/" + id + "/assignments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"groupIds\":[\"nope\"]}")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("groupIds"));
        mvc.perform(put("/api/v1/policies/" + id + "/assignments").contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isUnprocessableContent());
        verifyNoInteractions(policies);
        org.mockito.Mockito.verify(policies, org.mockito.Mockito.never()).assign(any(), any(), any(), anyBoolean(),
                any(), any());
    }
}
