package uz.classguard.device.internal.web;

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
import java.util.Optional;
import java.util.Set;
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
import uz.classguard.device.internal.DeviceDirectory;
import uz.classguard.device.internal.DeviceGroups;
import uz.classguard.device.internal.DeviceLifecycle;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;

/** Answers of the device and group routes (SRS §6.3) with the services replaced. */
class DeviceControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private final DeviceDirectory directory = mock(DeviceDirectory.class);
    private final DeviceLifecycle lifecycle = mock(DeviceLifecycle.class);
    private final DeviceGroups groups = mock(DeviceGroups.class);
    private MockMvc mvc;
    private ConsolePrincipal admin;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new DeviceController(directory, lifecycle), new GroupController(groups))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        admin = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Admin",
                UUID.randomUUID(), Set.of("device.read", "device.manage", "group.manage"), NOW.plusSeconds(600), NOW);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listPassesTheFiltersAndShowsOnlyTheSrsFields() throws Exception {
        UUID id = UUID.randomUUID();
        UUID group = UUID.randomUUID();
        when(directory.list(eq(admin), eq(new DeviceDirectory.Filter("lab", "active", "online", "linux", group,
                "lastSeen", null, 10)))).thenReturn(new DeviceDirectory.Page<>(List.of(new DeviceDirectory.Listed(id,
                        "PC", "linux", "online", false, NOW, "active", "1.0.0")), "abc"));
        mvc.perform(get("/api/v1/devices").param("search", "lab").param("state", "active").param("connection",
                "online").param("os", "linux").param("groupId", group.toString()).param("sort", "lastSeen")
                .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].connection").value("online"))
                .andExpect(jsonPath("$.items[0].stale").value(false))
                .andExpect(jsonPath("$.items[0].lastSeen").value(NOW.toString()))
                .andExpect(jsonPath("$.items[0].agentVersion").value("1.0.0"))
                .andExpect(jsonPath("$.nextCursor").value("abc"));
        mvc.perform(get("/api/v1/devices").param("groupId", "x")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("groupId"));
    }

    @Test
    void anEmptyListIsAnEmptyListAndBadFiltersAre422() throws Exception {
        when(directory.list(eq(admin), eq(new DeviceDirectory.Filter(null, null, null, null, null, null, null,
                null)))).thenReturn(new DeviceDirectory.Page<>(List.of(), null));
        mvc.perform(get("/api/v1/devices")).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        when(directory.list(eq(admin), eq(new DeviceDirectory.Filter(null, "lost", null, null, null, null, null,
                null)))).thenThrow(new InvalidInput("state"));
        mvc.perform(get("/api/v1/devices").param("state", "lost")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("state"));
    }

    @Test
    void detailsAndHistoryAre404ForUnknownOrMalformed() throws Exception {
        UUID id = UUID.randomUUID();
        when(directory.details(admin, id)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/devices/" + id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/devices/not-a-uuid")).andExpect(status().isNotFound());
        when(directory.events(eq(admin), eq(id), any())).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/devices/" + id + "/events")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/devices/" + id + "/events").param("from", "yesterday"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("from"));
    }

    @Test
    void detailsShowLifecycleOwnershipAndGroups() throws Exception {
        UUID id = UUID.randomUUID();
        UUID group = UUID.randomUUID();
        when(directory.details(admin, id)).thenReturn(Optional.of(new DeviceDirectory.Details(
                new DeviceDirectory.Listed(id, "PC", "linux", "never_connected", false, null, "revoked", null),
                "24.04", "corporate", List.of(new DeviceDirectory.GroupRef(group, "Lab")), "file", "ab".repeat(32),
                NOW.minusSeconds(60), NOW.plusSeconds(90L * 86_400), false, null,
                NOW.minusSeconds(60), null, NOW, null, null, null, 3)));
        mvc.perform(get("/api/v1/devices/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("revoked"))
                .andExpect(jsonPath("$.ownership").value("corporate"))
                .andExpect(jsonPath("$.groups[0].name").value("Lab"))
                .andExpect(jsonPath("$.keyProtection").value("file"))
                .andExpect(jsonPath("$.keyFingerprint").value("ab".repeat(32)))
                .andExpect(jsonPath("$.credentialExpiresAt").value(NOW.plusSeconds(90L * 86_400).toString()))
                .andExpect(jsonPath("$.revokedAt").value(NOW.toString()))
                .andExpect(jsonPath("$.revision").value(3));
    }

    @Test
    void revokeAndRetireAnswers() throws Exception {
        UUID id = UUID.randomUUID();
        String body = "{\"reason\":\"Lost\"}";
        when(lifecycle.revoke(eq(admin), eq(id), eq("Lost"), any(), any())).thenReturn(
                new DeviceLifecycle.Change.Done("revoked", null, 2), new DeviceLifecycle.Change.StateConflict("revoked"),
                new DeviceLifecycle.Change.NotFound());
        mvc.perform(post("/api/v1/devices/" + id + "/revoke").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("revoked"));
        mvc.perform(post("/api/v1/devices/" + id + "/revoke").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("state_conflict"));
        mvc.perform(post("/api/v1/devices/" + id + "/revoke").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        when(lifecycle.retire(eq(admin), eq(id), eq("Lost"), any(), any())).thenReturn(
                new DeviceLifecycle.Change.Done("active", NOW, 3));
        mvc.perform(post("/api/v1/devices/" + id + "/retire").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retirementRequestedAt").value(NOW.toString()));
        when(lifecycle.retire(eq(admin), eq(id), eq(""), any(), any())).thenThrow(new InvalidInput("reason"));
        mvc.perform(post("/api/v1/devices/" + id + "/retire").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"\"}")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("reason"));
    }

    @Test
    void ownershipChangeWithAnOldRevisionIs409() throws Exception {
        UUID id = UUID.randomUUID();
        when(lifecycle.changeOwnership(eq(admin), eq(id), eq("corporate"), eq(1L), any(), any()))
                .thenReturn(new DeviceLifecycle.Change.OldRevision());
        mvc.perform(patch("/api/v1/devices/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ownership\":\"corporate\",\"revision\":1}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("old_revision"));
    }

    @Test
    void groupAnswers() throws Exception {
        UUID id = UUID.randomUUID();
        when(groups.create(eq(admin), eq("Lab"), any(), any())).thenReturn(
                new DeviceGroups.Result.Done(new DeviceGroups.Group(id, "Lab", 0, List.of(), 1)),
                new DeviceGroups.Result.NameUsed());
        mvc.perform(post("/api/v1/groups").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Lab\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.deviceCount").value(0))
                .andExpect(jsonPath("$.policies").isEmpty());
        mvc.perform(post("/api/v1/groups").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Lab\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("already_exists"));
        when(groups.delete(eq(admin), eq(id), eq(false), any(), any())).thenReturn(
                new DeviceGroups.Result.ConfirmationMissing(List.of("Exam")));
        mvc.perform(delete("/api/v1/groups/" + id)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict")).andExpect(jsonPath("$.field").value("confirm"));
        when(groups.delete(eq(admin), eq(id), eq(true), any(), any())).thenReturn(new DeviceGroups.Result.Deleted());
        mvc.perform(delete("/api/v1/groups/" + id).param("confirm", "true")).andExpect(status().isNoContent());
        UUID device = UUID.randomUUID();
        when(groups.members(eq(admin), eq(id), eq(List.of(device)), eq(null), eq(true), any(), any()))
                .thenReturn(new DeviceGroups.Result.Members(List.of(), 1, false));
        mvc.perform(post("/api/v1/groups/" + id + "/members").contentType(MediaType.APPLICATION_JSON)
                .content("{\"add\":[\"" + device + "\"],\"previewOnly\":true}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.affectedDevices").value(1)).andExpect(jsonPath("$.changed").value(false));
        when(groups.members(eq(admin), eq(id), eq(List.of(device)), eq(null), eq(false), any(), any()))
                .thenReturn(new DeviceGroups.Result.DeviceEnded(device));
        mvc.perform(post("/api/v1/groups/" + id + "/members").contentType(MediaType.APPLICATION_JSON)
                .content("{\"add\":[\"" + device + "\"]}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));
    }

    @Test
    void malformedMemberIdentitiesAre422BeforeTheService() throws Exception {
        mvc.perform(post("/api/v1/groups/" + UUID.randomUUID() + "/members").contentType(MediaType.APPLICATION_JSON)
                .content("{\"add\":[\"nope\"]}")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("add"));
        verifyNoInteractions(groups);
    }
}
