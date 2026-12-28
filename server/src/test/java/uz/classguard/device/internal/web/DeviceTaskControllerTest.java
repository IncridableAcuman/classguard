package uz.classguard.device.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import uz.classguard.device.internal.DeviceTasks;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of the device task routes (map section 11) with the service replaced; no database. */
class DeviceTaskControllerTest {

    private final DeviceTasks tasks = mock(DeviceTasks.class);
    private MockMvc mvc;
    private ConsolePrincipal admin;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new DeviceTaskController(tasks))
                .setControllerAdvice(new StorageExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        admin = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "IT", UUID.randomUUID(),
                Set.of("device.read", "device.manage"), Instant.parse("2026-12-26T10:30:00Z"), null);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static DeviceTasks.Task task(UUID id, UUID device, String kind, String state) {
        Instant now = Instant.parse("2026-12-26T10:00:00Z");
        return new DeviceTasks.Task(id, device, null, kind, null, state, now, "IT", now.plusSeconds(900), null, null,
                null, null);
    }

    @Test
    void createsForADeviceAndARoom() throws Exception {
        UUID device = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(tasks.forDevice(eq(admin), eq(device), eq("lock"), isNull(), any(), any(), any()))
                .thenReturn(new DeviceTasks.Creation.Created(List.of(task(id, device, "lock", "waiting")), 0));
        mvc.perform(post("/api/v1/devices/" + device + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"lock\"}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.state").value("waiting"))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-26T10:15:00Z"));
        when(tasks.forDevice(eq(admin), eq(device), eq("command"), eq("x"), any(), any(), any()))
                .thenReturn(new DeviceTasks.Creation.Invalid("command"));
        mvc.perform(post("/api/v1/devices/" + device + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"command\",\"command\":\"x\"}")).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.field").value("command"));
        when(tasks.forDevice(eq(admin), eq(device), eq("restart"), isNull(), any(), any(), any()))
                .thenReturn(new DeviceTasks.Creation.NoActiveDevice());
        mvc.perform(post("/api/v1/devices/" + device + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"restart\"}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("device_not_active"));

        UUID room = UUID.randomUUID();
        when(tasks.forRoom(eq(admin), eq(room), eq("shutdown"), any(), any(), any())).thenReturn(
                new DeviceTasks.Creation.Created(List.of(task(id, device, "shutdown", "waiting")), 3));
        mvc.perform(post("/api/v1/rooms/" + room + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"shutdown\"}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.skipped").value(3)).andExpect(jsonPath("$.items[0].kind").value("shutdown"));
        mvc.perform(post("/api/v1/rooms/x/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"lock\"}")).andExpect(status().isNotFound());
    }

    // D-280: the lock options reach the service; a wake that cannot be sent is 409 with its code.
    @Test
    void screenLockOptionsAndWakeAnswers() throws Exception {
        UUID device = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(tasks.forDevice(eq(admin), eq(device), eq("screen_lock"), isNull(),
                eq(new DeviceTasks.LockOptions(30, "Diqqat")), any(), any()))
                .thenReturn(new DeviceTasks.Creation.Created(List.of(task(id, device, "screen_lock", "waiting")), 0));
        mvc.perform(post("/api/v1/devices/" + device + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"screen_lock\",\"minutes\":30,\"message\":\"Diqqat\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("screen_lock"));
        when(tasks.forDevice(eq(admin), eq(device), eq("wake"), isNull(), any(), any(), any()))
                .thenReturn(new DeviceTasks.Creation.Unavailable("no_relay"));
        mvc.perform(post("/api/v1/devices/" + device + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"wake\"}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("no_relay"));
    }

    @Test
    void aRoomTakesNoCommandAndMalformedBodiesAre400() throws Exception {
        mvc.perform(post("/api/v1/rooms/" + UUID.randomUUID() + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"command\",\"command\":\"disk_space\"}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("command"));
        mvc.perform(post("/api/v1/devices/" + UUID.randomUUID() + "/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("[")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("malformed"));
        verifyNoInteractions(tasks);
    }

    @Test
    void listsAndCancels() throws Exception {
        UUID device = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(tasks.list(admin, device)).thenReturn(Optional.of(List.of(task(id, device, "diagnose", "expired"))));
        mvc.perform(get("/api/v1/devices/" + device + "/tasks")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].state").value("expired"))
                .andExpect(jsonPath("$.catalog[0]").value("network_config"))
                .andExpect(jsonPath("$.signingKeyId").doesNotExist());
        when(tasks.signingKeyId()).thenReturn("0123456789abcdef");
        mvc.perform(get("/api/v1/devices/" + device + "/tasks")).andExpect(status().isOk())
                .andExpect(jsonPath("$.signingKeyId").value("0123456789abcdef"));
        when(tasks.list(admin, device)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/devices/" + device + "/tasks")).andExpect(status().isNotFound());
        when(tasks.cancel(eq(admin), eq(id), any(), any())).thenReturn(new DeviceTasks.Cancellation.NotWaiting());
        mvc.perform(post("/api/v1/device-tasks/" + id + "/cancel")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));
        when(tasks.cancel(eq(admin), eq(id), any(), any()))
                .thenReturn(new DeviceTasks.Cancellation.Cancelled(task(id, device, "lock", "cancelled")));
        mvc.perform(post("/api/v1/device-tasks/" + id + "/cancel")).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("cancelled"));
    }

    @Test
    void agentRoutesAnswer() throws Exception {
        UUID id = UUID.randomUUID();
        when(tasks.fetch(any())).thenReturn(new DeviceTasks.AgentAnswer.Tasks(List.of(
                new DeviceTasks.Delivery(id, "command", "flush_dns", 840, new byte[] {'{', '}'}, new byte[] {1, 2},
                        "0123456789abcdef"),
                new DeviceTasks.Delivery(id, "lock", null, 840, null, null, null))));
        mvc.perform(get("/agent/v1/tasks")).andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[0].id").value(id.toString()))
                .andExpect(jsonPath("$.tasks[0].command").value("flush_dns"))
                .andExpect(jsonPath("$.tasks[0].expiresInSeconds").value(840))
                .andExpect(jsonPath("$.tasks[0].signed.document").value("e30="))
                .andExpect(jsonPath("$.tasks[0].signed.signature").value("AQI="))
                .andExpect(jsonPath("$.tasks[0].signed.keyId").value("0123456789abcdef"))
                .andExpect(jsonPath("$.tasks[1].signed").doesNotExist());
        when(tasks.fetch(any())).thenReturn(new DeviceTasks.AgentAnswer.Refused());
        mvc.perform(get("/agent/v1/tasks")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("credential_refused"));
        when(tasks.report(any(), eq(id), eq("succeeded"), eq("ok"), eq("out")))
                .thenReturn(new DeviceTasks.AgentAnswer.Stored());
        mvc.perform(post("/agent/v1/tasks/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                .content("{\"result\":\"succeeded\",\"message\":\"ok\",\"output\":\"out\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("stored"));
        when(tasks.report(any(), eq(id), eq("failed"), isNull(), isNull()))
                .thenReturn(new DeviceTasks.AgentAnswer.NotActive());
        mvc.perform(post("/agent/v1/tasks/" + id + "/result").contentType(MediaType.APPLICATION_JSON)
                .content("{\"result\":\"failed\"}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("device_not_active"));
    }
}
