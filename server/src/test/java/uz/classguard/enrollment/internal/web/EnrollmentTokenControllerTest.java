package uz.classguard.enrollment.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import uz.classguard.enrollment.internal.EnrollmentInvalid;
import uz.classguard.enrollment.internal.EnrollmentTokens;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;

/** Answers of the enrollment-token routes (SRS §6.3, FR-DEV-001) with the service replaced. */
class EnrollmentTokenControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final String VALUE = "q2H1y9bW0cXnU4mJ7sPzA6kLrT3vE8dFgYhNiOoQwKs";
    private final EnrollmentTokens tokens = mock(EnrollmentTokens.class);
    /** The general console limit (D-159), switchable per test. */
    private java.time.Duration waiting;
    private final uz.classguard.platform.api.ConsoleRequestLimit limit = user -> java.util.Optional.ofNullable(waiting);
    private MockMvc mvc;
    private ConsolePrincipal admin;
    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        // Same reading rule as the server (application.properties: fail-on-unknown-properties, AT-084).
        mvc = MockMvcBuilders.standaloneSetup(new EnrollmentTokenController(tokens, limit))
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JsonMapper.builder()
                        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        admin = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(), "Admin",
                UUID.randomUUID(), Set.of("device.read", "device.enroll"), NOW.plusSeconds(600), NOW);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(admin, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void creationReturnsEachValueOnceWithNoStoreAndNoAgentAddress() throws Exception {
        when(tokens.create(eq(admin), eq(1), eq("Room 101"), any(), any())).thenReturn(
                new EnrollmentTokens.Result.Made(List.of(new EnrollmentTokens.Created(id, VALUE, "Room 101",
                        NOW.plusSeconds(86_400)))));

        mvc.perform(post("/api/v1/enrollment-tokens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"count\":1,\"label\":\"Room 101\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.tokens[0].id").value(id.toString()))
                .andExpect(jsonPath("$.tokens[0].token").value(VALUE))
                .andExpect(jsonPath("$.tokens[0].expiresAt").value("2026-12-26T10:00:00Z"))
                .andExpect(jsonPath("$.agentAddress").doesNotExist());
    }

    @Test
    void theListNeverContainsAValueOrHash() throws Exception {
        when(tokens.list(admin, "expired", null, null)).thenReturn(new EnrollmentTokens.Page(List.of(
                new EnrollmentTokens.Listed(id, null, "expired", NOW, "Admin", NOW.plusSeconds(86_400), null, null,
                        null, null)), null));

        String body = mvc.perform(get("/api/v1/enrollment-tokens").param("state", "expired"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].state").value("expired"))
                .andExpect(jsonPath("$.items[0].createdByName").value("Admin"))
                .andExpect(jsonPath("$.items[0].token").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("hash");
    }

    @Test
    void cancelAnswers204ForANewAndARepeatedCancel() throws Exception {
        when(tokens.cancel(eq(admin), eq(id), any(), any())).thenReturn(new EnrollmentTokens.Result.Cancelled(true),
                new EnrollmentTokens.Result.Cancelled(false));
        mvc.perform(delete("/api/v1/enrollment-tokens/" + id)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/enrollment-tokens/" + id)).andExpect(status().isNoContent());
    }

    @Test
    void conflictsNameTheirField() throws Exception {
        when(tokens.cancel(eq(admin), eq(id), any(), any())).thenReturn(
                new EnrollmentTokens.Result.StateConflict("used"));
        mvc.perform(delete("/api/v1/enrollment-tokens/" + id)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict")).andExpect(jsonPath("$.field").value("used"));

        when(tokens.create(eq(admin), eq(20), eq(null), any(), any())).thenReturn(
                new EnrollmentTokens.Result.TooManyOpen(190));
        mvc.perform(post("/api/v1/enrollment-tokens").contentType(MediaType.APPLICATION_JSON).content("{\"count\":20}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("state_conflict"))
                .andExpect(jsonPath("$.field").value("count"));
    }

    @Test
    void unknownForeignAndMalformedIdentitiesAreNotFound() throws Exception {
        when(tokens.cancel(eq(admin), eq(id), any(), any())).thenReturn(new EnrollmentTokens.Result.NotFound());
        mvc.perform(delete("/api/v1/enrollment-tokens/" + id)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
        mvc.perform(delete("/api/v1/enrollment-tokens/not-a-uuid")).andExpect(status().isNotFound());
    }

    @Test
    void invalidAndMalformedRequests() throws Exception {
        when(tokens.create(eq(admin), eq(51), eq(null), any(), any())).thenThrow(new EnrollmentInvalid("count"));
        mvc.perform(post("/api/v1/enrollment-tokens").contentType(MediaType.APPLICATION_JSON).content("{\"count\":51}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("count"));
        mvc.perform(post("/api/v1/enrollment-tokens").contentType(MediaType.APPLICATION_JSON).content("{\"count\":"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("malformed"));
        // The organization comes only from the session (SRS §6.1): a client-sent organization is an unknown field.
        mvc.perform(post("/api/v1/enrollment-tokens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"count\":1,\"organizationId\":\"22222222-2222-2222-2222-222222222222\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("malformed"));
        mvc.perform(get("/api/v1/enrollment-tokens").param("limit", "many"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("limit"));
    }

    @Test
    void errorAnswersNeverEchoTheRequest() throws Exception {
        String body = mvc.perform(post("/api/v1/enrollment-tokens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"count\":\"" + VALUE + "\"}")).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(VALUE);
        verifyNoInteractions(tokens);
    }

    @Test
    void aUsedTokenNamesItsDevice() throws Exception {
        UUID device = UUID.randomUUID();
        when(tokens.list(admin, "used", null, null)).thenReturn(new EnrollmentTokens.Page(List.of(
                new EnrollmentTokens.Listed(id, "Lab", "used", NOW, "Admin", NOW.plusSeconds(86_400), null, null,
                        NOW.plusSeconds(60), device)), null));
        mvc.perform(get("/api/v1/enrollment-tokens").param("state", "used")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].state").value("used"))
                .andExpect(jsonPath("$.items[0].usedAt").value("2026-12-25T10:01:00Z"))
                .andExpect(jsonPath("$.items[0].deviceId").value(device.toString()));
    }

    /** D-159: above the general console limit every token route answers 429 with the waiting time, before any work. */
    @Test
    void aboveTheConsoleLimitEveryRouteAnswers429() throws Exception {
        waiting = java.time.Duration.ofSeconds(17);
        mvc.perform(get("/api/v1/enrollment-tokens")).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17")).andExpect(jsonPath("$.code").value("limit_reached"));
        mvc.perform(post("/api/v1/enrollment-tokens").contentType(MediaType.APPLICATION_JSON).content("{\"count\":1}"))
                .andExpect(status().isTooManyRequests());
        mvc.perform(delete("/api/v1/enrollment-tokens/" + id)).andExpect(status().isTooManyRequests());
        verifyNoInteractions(tokens);
    }
}
