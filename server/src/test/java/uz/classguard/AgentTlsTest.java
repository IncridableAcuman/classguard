package uz.classguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.SSLException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import uz.classguard.support.AgentClient;
import uz.classguard.support.DeviceKeys;
import uz.classguard.support.TestMaterial;

/**
 * The agent TLS name of D-158 A and the device-key model of D-156 against the real server and real TLS clients. The
 * routes answer before any storage access; the server only needs a database to start (shared test database, or a
 * native PostgreSQL given by system properties, see {@link TestMaterial#nativeOrSharedArguments}). Covers the nine conditions of D-156 as far as TLS
 * goes: agent name only (1, 8), only one self-signed P-256 certificate (2, 3, 7), expired keys pass TLS so that the
 * records decide (6), TLS 1.1 refused (9), and the route check of the kind of sign-in (ADR-009).
 */
class AgentTlsTest {

    /** Valid facts are irrelevant here; a missing name gives 422 before the token or storage is touched. */
    private static final String NO_NAME = "{\"token\":\"x\",\"publicKey\":\"x\",\"os\":\"linux\","
            + "\"agentVersion\":\"0.1.0\",\"keyProtection\":\"file\"}";

    private static TestMaterial material;
    private static ConfigurableApplicationContext server;
    private static AgentClient client;

    @BeforeAll
    static void start() throws IOException {
        material = TestMaterial.create().withTls();
        List<String> arguments = new ArrayList<>(material.nativeOrSharedArguments(0));
        arguments.addAll(material.agentArguments());
        server = new SpringApplicationBuilder(ClassGuardApplication.class).run(arguments.toArray(String[]::new));
        client = new AgentClient(material.caCertificate(),
                Integer.parseInt(server.getEnvironment().getProperty("local.server.port")));
    }

    @AfterAll
    static void stop() {
        if (server != null) {
            server.close();
        }
        material.close();
    }

    private static Path key(DeviceKeys.Kind kind) {
        return DeviceKeys.create(material.root(), kind);
    }

    @ParameterizedTest
    @EnumSource(value = DeviceKeys.Kind.class, names = {"P256", "P256_EXPIRED"})
    void aSelfSignedP256KeyReachesTheEnrollmentRouteAlsoWhenExpired(DeviceKeys.Kind kind) throws IOException {
        AgentClient.Answer answer = client.agent(key(kind), "POST", "/agent/v1/enroll", NO_NAME);
        assertThat(answer.status()).isEqualTo(422);
        assertThat(answer.body()).contains("\"invalid_value\"").contains("\"name\"");
        assertThat(answer.headers()).doesNotContainKey("set-cookie");
    }

    @ParameterizedTest
    @EnumSource(value = DeviceKeys.Kind.class, names = {"P384", "RSA", "P256_CHAIN"})
    void otherClientKeysAreRefusedInTheHandshake(DeviceKeys.Kind kind) {
        Path store = key(kind);
        assertThatThrownBy(() -> client.agent(store, "POST", "/agent/v1/enroll", NO_NAME))
                .isInstanceOf(IOException.class);
    }

    @Test
    void anAgentRequestWithoutAKeyIsRefused() throws IOException {
        AgentClient.Answer answer = client.agent(null, "POST", "/agent/v1/enroll", NO_NAME);
        assertThat(answer.status()).isEqualTo(401);
        assertThat(answer.body()).contains("\"credential_refused\"");
    }

    @Test
    void anAgentRouteThatDoesNotExistIsRefusedLikeACredential() throws IOException {
        AgentClient.Answer answer = client.agent(key(DeviceKeys.Kind.P256), "POST", "/agent/v1/heartbeat", "{}");
        assertThat(answer.status()).isEqualTo(401);
        assertThat(answer.body()).contains("\"credential_refused\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/me", "/health", "/", "/devices", "/assets/x.js"})
    void theAgentNameServesNothingButAgentRoutes(String path) throws IOException {
        AgentClient.Answer answer = client.agent(key(DeviceKeys.Kind.P256), "GET", path, null);
        assertThat(answer.status()).isEqualTo(404);
    }

    @Test
    void theConsoleNameHasNoAgentRoutes() throws IOException {
        AgentClient.Answer answer = client.request(null, "localhost", key(DeviceKeys.Kind.P256), null, "POST",
                "/agent/v1/enroll", "application/json", NO_NAME);
        assertThat(answer.status()).isEqualTo(404);
    }

    @Test
    void theConsoleNameNeverAsksForAClientKey() throws IOException {
        // A key is offered, but the console name requests none, so the server sees no certificate: the agent route
        // filter would answer 401 on the agent name; on the console name the route does not exist at all.
        AgentClient.Answer withKey = client.request(null, "localhost", key(DeviceKeys.Kind.P256), null, "GET",
                "/api/v1/me", null, null);
        AgentClient.Answer withoutKey = client.request(null, "localhost", null, null, "GET", "/api/v1/me", null, null);
        assertThat(withKey.status()).isEqualTo(withoutKey.status()).isEqualTo(401);
        assertThat(withKey.body()).contains("\"session_ended\"");
    }

    @Test
    void aHostThatSelectsAnotherTlsNameIsRefused() throws IOException {
        Path store = key(DeviceKeys.Kind.P256);
        assertThat(client.request(TestMaterial.AGENT_NAME, "localhost", store, null, "GET", "/api/v1/me", null, null)
                .status()).isEqualTo(400);
        assertThat(client.request(null, TestMaterial.AGENT_NAME, store, null, "POST", "/agent/v1/enroll",
                "application/json", NO_NAME).status()).isEqualTo(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TLSv1.2", "TLSv1.3"})
    void currentProtocolsWorkOnTheAgentName(String protocol) throws IOException {
        AgentClient.Answer answer = client.request(TestMaterial.AGENT_NAME, TestMaterial.AGENT_NAME,
                key(DeviceKeys.Kind.P256), List.of(protocol), "POST", "/agent/v1/enroll", "application/json",
                NO_NAME);
        assertThat(answer.status()).isEqualTo(422);
    }

    @Test
    void tls11IsRefusedOnTheAgentName() {
        Path store = key(DeviceKeys.Kind.P256);
        assertThatThrownBy(() -> client.request(TestMaterial.AGENT_NAME, TestMaterial.AGENT_NAME, store,
                List.of("TLSv1.1"), "POST", "/agent/v1/enroll", "application/json", NO_NAME))
                .isInstanceOf(SSLException.class);
    }

    @Test
    void agentRequestsAreJsonOnlyAndLimitedInSize() throws IOException {
        Path store = key(DeviceKeys.Kind.P256);
        AgentClient.Answer text = client.request(TestMaterial.AGENT_NAME, TestMaterial.AGENT_NAME, store, null,
                "POST", "/agent/v1/enroll", "text/plain", "token=x");
        assertThat(text.status()).isEqualTo(415);
        AgentClient.Answer large = client.request(TestMaterial.AGENT_NAME, TestMaterial.AGENT_NAME, store, null,
                "POST", "/agent/v1/enroll", "application/json", "{\"name\":\"" + "a".repeat(1024 * 1024) + "\"}");
        assertThat(large.status()).isEqualTo(413);
    }

    @Test
    void anUnknownFieldIsMalformed() throws IOException {
        AgentClient.Answer answer = client.agent(key(DeviceKeys.Kind.P256), "POST", "/agent/v1/enroll",
                "{\"organizationId\":\"00000000-0000-0000-0000-000000000000\"}");
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.body()).contains("\"malformed\"");
    }
}
