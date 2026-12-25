package uz.classguard.organization.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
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
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.InvitationToken;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.api.OrganizationCreation;
import uz.classguard.organization.internal.OrganizationAdministration;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;

/**
 * The answers of the organization routes (SRS §6.2, FR-ORG-001) for the signed-in Platform Operator; the access rules
 * themselves are covered by {@code RouteRulesTest}. Without a database: the services are replaced.
 */
class OrganizationControllerTest {

    private final OrganizationCreation creation = mock(OrganizationCreation.class);
    private final OrganizationAdministration administration = mock(OrganizationAdministration.class);
    private final UUID operator = UUID.randomUUID();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new OrganizationController(creation, administration))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        ConsolePrincipal principal = new ConsolePrincipal(null, operator, "First Operator", UUID.randomUUID(),
                java.util.Set.of("org.manage", "service.view", "release.manage"),
                Instant.parse("2026-12-25T10:30:00Z"), Instant.parse("2026-12-25T10:00:00Z"));
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void creationAnswers201WithTheLinkShownOnce() throws Exception {
        UUID organization = UUID.randomUUID();
        when(creation.create(any(), any())).thenReturn(new CreationResult.Created(new OrganizationId(organization),
                UUID.randomUUID(), new InvitationToken("secret-token-value"), Instant.now()));

        String body = mvc.perform(post("/api/v1/organizations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Alpha School\",\"signInName\":\"Alpha\",\"ownerEmail\":\"o@example.org\","
                        + "\"recoveryContact\":\"+998 90 000 00 00\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(organization.toString()))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("/invitation#secret-token-value");

        ArgumentCaptor<NewOrganization> input = ArgumentCaptor.forClass(NewOrganization.class);
        ArgumentCaptor<OperatorActor> actor = ArgumentCaptor.forClass(OperatorActor.class);
        verify(creation).create(input.capture(), actor.capture());
        assertThat(input.getValue().signInName()).isEqualTo("Alpha");
        assertThat(input.getValue().displayName()).isEqualTo("Alpha School");
        assertThat(actor.getValue().operatorId()).isEqualTo(operator);
        assertThat(actor.getValue().operatorName()).isEqualTo("First Operator");
    }

    @Test
    void aUsedSignInNameIs409AndAWrongForm422() throws Exception {
        when(creation.create(any(), any())).thenReturn(
                new CreationResult.Refused(CreationResult.Reason.SIGN_IN_NAME_USED, "signInName"));
        mvc.perform(post("/api/v1/organizations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"A\",\"signInName\":\"alpha\",\"ownerEmail\":\"o@example.org\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("already_exists"))
                .andExpect(jsonPath("$.field").value("signInName"));

        when(creation.create(any(), any())).thenReturn(
                new CreationResult.Refused(CreationResult.Reason.INVALID_VALUE, "ownerEmail"));
        mvc.perform(post("/api/v1/organizations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"A\",\"signInName\":\"alpha\",\"ownerEmail\":\"nope\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("invalid_value"))
                .andExpect(jsonPath("$.field").value("ownerEmail"));
    }

    @Test
    void theListHasItemsCursorAndServerTime() throws Exception {
        UUID a = UUID.randomUUID();
        when(administration.list(null, null)).thenReturn(new OrganizationAdministration.Page(
                List.of(new OrganizationAdministration.Listed(a, "Alpha", "alpha", "active")), a));
        mvc.perform(get("/api/v1/organizations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(a.toString()))
                .andExpect(jsonPath("$.items[0].name").value("Alpha"))
                .andExpect(jsonPath("$.items[0].signInName").value("alpha"))
                .andExpect(jsonPath("$.items[0].state").value("active"))
                .andExpect(jsonPath("$.items[0].deviceCount").value(0))
                .andExpect(jsonPath("$.nextCursor").value(a.toString()))
                .andExpect(jsonPath("$.serverTime").exists());
    }

    @Test
    void aMalformedCursorOrLimitIs422() throws Exception {
        mvc.perform(get("/api/v1/organizations").param("cursor", "1 OR 1=1"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("cursor"));
        mvc.perform(get("/api/v1/organizations").param("limit", "many"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("limit"));
        when(administration.list(null, 500)).thenThrow(new InvalidInput("limit"));
        mvc.perform(get("/api/v1/organizations").param("limit", "500"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("limit"));
    }

    @Test
    void suspensionAnswersTheNewState() throws Exception {
        UUID organization = UUID.randomUUID();
        when(administration.changeState(eq(organization), eq("suspended"), eq("unpaid"), any()))
                .thenReturn(new OrganizationAdministration.StateChange.Changed(organization, "suspended"));
        mvc.perform(patch("/api/v1/organizations/" + organization).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"suspended\",\"reason\":\"unpaid\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(organization.toString()))
                .andExpect(jsonPath("$.state").value("suspended"));
    }

    @Test
    void unknownOrMalformedIdentifiersAre404AndTheSameStateIs409() throws Exception {
        UUID organization = UUID.randomUUID();
        when(administration.changeState(eq(organization), any(), any(), any()))
                .thenReturn(new OrganizationAdministration.StateChange.NotFound());
        String notFound = mvc.perform(patch("/api/v1/organizations/" + organization)
                .contentType(MediaType.APPLICATION_JSON).content("{\"state\":\"active\",\"reason\":\"x\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("not_found"))
                .andReturn().getResponse().getContentAsString();
        String malformed = mvc.perform(patch("/api/v1/organizations/not-a-uuid")
                .contentType(MediaType.APPLICATION_JSON).content("{\"state\":\"active\",\"reason\":\"x\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("not_found"))
                .andReturn().getResponse().getContentAsString();
        // FR-ORG-004/2: the same body for both (only the request number may differ).
        assertThat(notFound.replaceAll("\"requestId\":[^,}]*", ""))
                .isEqualTo(malformed.replaceAll("\"requestId\":[^,}]*", ""));

        UUID other = UUID.randomUUID();
        when(administration.changeState(eq(other), any(), any(), any()))
                .thenReturn(new OrganizationAdministration.StateChange.AlreadyInState());
        mvc.perform(patch("/api/v1/organizations/" + other).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"active\",\"reason\":\"x\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("state_conflict"));
    }

    @Test
    void aWrongStateValueIs422() throws Exception {
        UUID organization = UUID.randomUUID();
        when(administration.changeState(eq(organization), eq("gone"), any(), any()))
                .thenThrow(new InvalidInput("state"));
        mvc.perform(patch("/api/v1/organizations/" + organization).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"gone\",\"reason\":\"x\"}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("state"));
    }

    @Test
    void anUnreadableBodyIs400AndReachesNoService() throws Exception {
        mvc.perform(post("/api/v1/organizations").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("malformed"));
        verifyNoInteractions(creation);
    }
}
