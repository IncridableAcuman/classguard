package uz.classguard.enrollment.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.enrollment.internal.EnrollmentRedemption;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.internal.web.StorageExceptionHandler;

/** Answers of {@code POST /agent/v1/enroll} (SRS §6.3, FR-DEV-002) with the redemption replaced. */
class AgentEnrollmentControllerTest {

    private static final String TOKEN = "q2H1y9bW0cXnU4mJ7sPzA6kLrT3vE8dFgYhNiOoQwKs";
    private static final String KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEsecretlookingkeymaterial";
    private static final String BODY = "{\"token\":\"" + TOKEN + "\",\"publicKey\":\"" + KEY + "\",\"name\":\"PC-1\","
            + "\"os\":\"linux\",\"osVersion\":\"24.04\",\"agentVersion\":\"0.1.0\",\"keyProtection\":\"file\"}";
    private final EnrollmentRedemption redemption = mock(EnrollmentRedemption.class);
    private MockMvc mvc;
    private final UUID device = UUID.randomUUID();
    private final String fingerprint = "a".repeat(64);

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AgentEnrollmentController(redemption))
                .setControllerAdvice(new StorageExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JsonMapper.builder()
                        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build())).build();
    }

    private org.springframework.test.web.servlet.ResultActions enroll(String body) throws Exception {
        return mvc.perform(post("/agent/v1/enroll").contentType(MediaType.APPLICATION_JSON).content(body)
                .requestAttr(DeviceKeys.CERTIFICATE_ATTRIBUTE, "connection").with(r -> {
                    r.setRemoteAddr("192.0.2.10");
                    return r;
                }));
    }

    @Test
    void aNewDeviceIs201AndARepeat200WithTheSameFields() throws Exception {
        Instant expires = Instant.parse("2027-03-26T10:00:00Z");
        when(redemption.redeem(any(), any(), any(), any())).thenReturn(
                new EnrollmentRedemption.Outcome.Enrolled(device, fingerprint, expires, false),
                new EnrollmentRedemption.Outcome.Enrolled(device, fingerprint, expires, true));
        for (int expected : new int[] {201, 200}) {
            enroll(BODY).andExpect(status().is(expected))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.deviceId").value(device.toString()))
                    .andExpect(jsonPath("$.fingerprint").value(fingerprint))
                    .andExpect(jsonPath("$.expiresAt").value("2027-03-26T10:00:00Z"));
        }
        ArgumentCaptor<EnrollmentRedemption.Request> request = ArgumentCaptor.forClass(EnrollmentRedemption.Request.class);
        verify(redemption, org.mockito.Mockito.times(2)).redeem(request.capture(), eq("connection"), eq("192.0.2.10"),
                any());
        assertThat(request.getValue().token()).isEqualTo(TOKEN);
        assertThat(request.getValue().os()).isEqualTo("linux");
        assertThat(request.getValue().toString()).doesNotContain(TOKEN).doesNotContain(KEY);
    }

    @Test
    void everyRefusalHasTheSameBodyAndNeverEchoesTheRequest() throws Exception {
        when(redemption.redeem(any(), any(), any(), any())).thenReturn(new EnrollmentRedemption.Outcome.Refused());
        String first = enroll(BODY).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("credential_refused"))
                .andExpect(jsonPath("$.message").value("Enrollment refused."))
                .andExpect(header().doesNotExist("Retry-After"))
                .andReturn().getResponse().getContentAsString();
        String second = enroll(BODY.replace("PC-1", "PC-2")).andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        assertThat(first.replaceAll("\"requestId\":[^,}]*", "")).isEqualTo(second.replaceAll("\"requestId\":[^,}]*", ""));
        assertThat(first).doesNotContain(TOKEN).doesNotContain(KEY).doesNotContain("reason");
    }

    @Test
    void theLimitIs429WithTheWaitingTime() throws Exception {
        when(redemption.redeem(any(), any(), any(), any())).thenReturn(
                new EnrollmentRedemption.Outcome.Limited(Duration.ofSeconds(421)));
        enroll(BODY).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "421"))
                .andExpect(jsonPath("$.code").value("limit_reached"));
    }

    @Test
    void aFullLimitTableIs503WithTheWaitingTime() throws Exception {
        when(redemption.redeem(any(), any(), any(), any())).thenReturn(
                new EnrollmentRedemption.Outcome.Overloaded(Duration.ofMinutes(15)));
        enroll(BODY).andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "900"))
                .andExpect(jsonPath("$.code").value("overloaded"));
    }

    @Test
    void anInvalidFactNamesItsField() throws Exception {
        when(redemption.redeem(any(), any(), any(), any())).thenReturn(
                new EnrollmentRedemption.Outcome.Invalid("os"));
        enroll(BODY).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("invalid_value"))
                .andExpect(jsonPath("$.field").value("os"));
    }

    @Test
    void malformedBodiesAndUnknownFieldsAre400WithoutWork() throws Exception {
        enroll("{\"token\":").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("malformed"));
        // The organization comes only from the token (FR-AGENT-003 security): a sent organization is unknown.
        String body = enroll(BODY.replace("}", ",\"organizationId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(TOKEN);
        verifyNoInteractions(redemption);
    }
}
