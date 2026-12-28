package uz.classguard.organization.internal.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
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
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.internal.InquiryService;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of the inquiry routes without a database; the access rules are covered by {@code RouteRulesTest}. */
class InquiryControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");
    private static final String BODY = """
            {"name":"Aziza","organization":"School 12","phone":"+998 50 702 21 71","computers":30,
             "message":"Hello","language":"uz","website":""}""";
    private final InquiryService service = mock(InquiryService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new InquiryController(service, Clock.fixed(NOW, ZoneOffset.UTC)))
                .setControllerAdvice(new StorageExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void signInOperator() {
        ConsolePrincipal principal = new ConsolePrincipal(null, UUID.randomUUID(), "First Operator",
                UUID.randomUUID(), Set.of("org.manage"), NOW.plusSeconds(600), NOW);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    @Test
    void aVisitorSendsAnInquiry() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.submit(any())).thenReturn(id);
        mvc.perform(post("/api/v1/inquiries").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id.toString()));
        verify(service).submit(new InquiryService.NewInquiry("Aziza", "School 12", "+998 50 702 21 71", 30, "Hello",
                "uz"));
    }

    @Test
    void aBadFieldIsNamed() throws Exception {
        when(service.submit(any())).thenThrow(new InvalidInput("phone"));
        mvc.perform(post("/api/v1/inquiries").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.field").value("phone"));
        mvc.perform(post("/api/v1/inquiries").contentType(MediaType.APPLICATION_JSON).content("{\"computers\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theHiddenFieldOfRobotsIsAnsweredButNotStored() throws Exception {
        mvc.perform(post("/api/v1/inquiries").contentType(MediaType.APPLICATION_JSON)
                .content(BODY.replace("\"website\":\"\"", "\"website\":\"http://spam\"")))
                .andExpect(status().isCreated());
        verify(service, never()).submit(any());
    }

    @Test
    void oneNetworkSendsAtMostFiveAnHour() throws Exception {
        when(service.submit(any())).thenReturn(UUID.randomUUID());
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/inquiries").contentType(MediaType.APPLICATION_JSON).content(BODY)
                    .with(r -> { r.setRemoteAddr("192.0.2.7"); return r; })).andExpect(status().isCreated());
        }
        mvc.perform(post("/api/v1/inquiries").contentType(MediaType.APPLICATION_JSON).content(BODY)
                .with(r -> { r.setRemoteAddr("192.0.2.7"); return r; }))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("too_many_requests"));
        mvc.perform(post("/api/v1/inquiries").contentType(MediaType.APPLICATION_JSON).content(BODY)
                .with(r -> { r.setRemoteAddr("192.0.2.8"); return r; })).andExpect(status().isCreated());
    }

    @Test
    void theOperatorListsAndHandles() throws Exception {
        signInOperator();
        UUID id = UUID.randomUUID();
        InquiryService.Inquiry inquiry = new InquiryService.Inquiry(id, NOW, "Aziza", null, "+998507022171", null,
                null, "uz", "contacted", NOW, "First Operator", 2);
        when(service.list(eq("new"), eq(null), eq(20))).thenReturn(new InquiryService.Page(List.of(inquiry), null, 3));
        mvc.perform(get("/api/v1/inquiries").param("state", "new").param("limit", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.open").value(3));
        when(service.changeState(eq(id), eq("contacted"), eq(1L), any()))
                .thenReturn(new InquiryService.StateChange.Changed(inquiry));
        mvc.perform(patch("/api/v1/inquiries/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"contacted\",\"revision\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2));
        when(service.changeState(eq(id), eq("closed"), anyLong(), any()))
                .thenReturn(new InquiryService.StateChange.Stale(2));
        mvc.perform(patch("/api/v1/inquiries/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"closed\",\"revision\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("revision_conflict"));
        mvc.perform(patch("/api/v1/inquiries/nonsense").contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"closed\",\"revision\":1}")).andExpect(status().isNotFound());
    }
}
