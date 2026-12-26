package uz.classguard.identity.internal.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.identity.internal.password.PasswordGate;
import uz.classguard.identity.internal.password.PasswordHashing;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Password step of a Platform Operator (SRS §6 {@code POST /api/v1/operator-session}, FR-IAM-001, FR-IAM-003): same
 * order, limits and neutral answers as for users; records in the platform log; operator accounts are created directly
 * in the test data (M1 part 8).
 */
class OperatorSignInTest {

    private static final String PASSWORD = "operator password long";
    private static final FailureKey KEY = new FailureKey(new byte[32]);
    private static final PasswordHashing HASHING = new PasswordHashing();

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static String passwordHash;
    private static int counter;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        passwordHash = HASHING.hash(PASSWORD);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    @BeforeEach
    void empty() {
        sql("TRUNCATE app.sign_in_failure, app.platform_audit_window;");
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private record Operator(UUID id, String email) {
    }

    /** As the operator command will create it; here directly in the test data. */
    private static Operator operator(String state) {
        UUID id = UUID.randomUUID();
        String email = "operator" + (++counter) + "@example.org";
        boolean completed = !"not_completed".equals(state);
        sql("INSERT INTO app.operator_account (id, email, name, state, password_hash, created_at, completed_at,"
                + " revision) VALUES ('" + id + "', '" + email + "', 'Operator', '" + state + "', "
                + (completed ? "'" + passwordHash + "'" : "NULL") + ", now(), " + (completed ? "now()" : "NULL")
                + ", 1);");
        return new Operator(id, email);
    }

    private static SignInService service(SignInCompletion completion) {
        AuditLog audit = TestAuditLogs.real();
        return new SignInService(storage, audit, HASHING, new PasswordGate(4, Duration.ofSeconds(2), 16),
                new StorageState(storage, audit, Clock.systemUTC()), KEY, SignInSettings.defaults(),
                Clock.systemUTC(), completion);
    }

    private static SignInService testBuild() {
        return service(new PasswordOnlyCompletion(TestAuditLogs.real(), Clock.systemUTC()));
    }

    private static SignInService.OperatorAttempt attempt(String email, String password, String address) {
        return new SignInService.OperatorAttempt(email, password, address, "req-" + UUID.randomUUID());
    }

    @Test
    void theCorrectPasswordOpensAnOperatorSessionWithAPlatformRecord() {
        Operator operator = operator("active");
        SignInService.OperatorAttempt attempt = attempt(operator.email().toUpperCase(), PASSWORD, "192.0.2.30");
        SignInResult.SignedIn signedIn = (SignInResult.SignedIn) testBuild().signInOperator(attempt);

        assertThat(signedIn.organization()).isNull();
        assertThat(signedIn.user()).isEqualTo(operator.id());
        assertThat(sql("SELECT operator_id, token_hash FROM app.operator_session WHERE id = '" + signedIn.session()
                + "';")).isEqualTo(operator.id() + "|" + signedIn.token().hash());
        assertThat(sql("SELECT actor_kind, action, result, target_kind, target_id FROM audit.platform_record"
                + " WHERE request_id = '" + attempt.requestId() + "';"))
                .isEqualTo("operator|signin.succeeded|success|operator|" + operator.id());
        assertThat(sql("SELECT state FROM app.sign_in_failure WHERE request_id = '" + attempt.requestId() + "';"))
                .isEqualTo("success");
    }

    /** SECURITY_ARCHITECTURE §2.2: also an operator gets no session without the second factor. */
    @Test
    void theNormalProgramOpensNoOperatorSession() {
        Operator operator = operator("active");
        SignInService.OperatorAttempt attempt = attempt(operator.email(), PASSWORD, "192.0.2.31");
        SignInResult result = service(new SignInCompletion.SecondFactorRequired(new SecondFactors(
                FactorCipher.derivedFrom(new byte[32]), new uz.classguard.identity.internal.password.PasswordHashing())))
                .signInOperator(attempt);
        assertThat(result).isInstanceOf(SignInResult.FactorNeeded.class);
        assertThat(((SignInResult.FactorNeeded) result).step()).isEqualTo(SignInResult.FactorNeeded.REGISTER);
        assertThat(sql("SELECT count(*) FROM app.operator_session WHERE operator_id = '" + operator.id() + "';"))
                .isEqualTo("0");
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE request_id = '" + attempt.requestId()
                + "';")).isEqualTo("0");
    }

    @Test
    void everyRefusalIsTheSameAndRecordsOnlyTheReasonInThePlatformLog() {
        Operator active = operator("active");
        Operator disabled = operator("disabled");
        Operator incomplete = operator("not_completed");
        record Case(SignInService.OperatorAttempt attempt, String reason, UUID target) {
        }
        List<Case> cases = List.of(
                new Case(attempt(active.email(), "wrong password", "192.0.2.40"), "wrong_password", active.id()),
                new Case(attempt("nobody@example.org", PASSWORD, "192.0.2.41"), "unknown_account", null),
                new Case(attempt(disabled.email(), PASSWORD, "192.0.2.42"), "disabled_account", disabled.id()),
                new Case(attempt(incomplete.email(), PASSWORD, "192.0.2.43"), "incomplete_account", incomplete.id()),
                new Case(attempt("Typed Secret!", PASSWORD, "192.0.2.44"), "wrong_form", null));
        SignInService service = testBuild();
        for (Case c : cases) {
            assertThat(service.signInOperator(c.attempt())).as(c.reason()).isEqualTo(new SignInResult.Refused());
            assertThat(sql("SELECT actor_kind, action, details, network_address, coalesce(target_id::text, '-')"
                    + " FROM audit.platform_record WHERE request_id = '" + c.attempt().requestId() + "';"))
                    .as(c.reason()).isEqualTo("operator|signin.failed|{\"reason\": \"" + c.reason() + "\"}|"
                            + c.attempt().networkAddress() + "|" + (c.target() == null ? "-" : c.target()));
        }
        assertThat(sql("SELECT string_agg(r::text, ' ') FROM audit.platform_record r;"))
                .doesNotContain("Typed Secret").doesNotContain("nobody@example.org");
        assertThat(sql("SELECT count(*) FROM app.operator_session WHERE operator_id IN ('" + active.id() + "', '"
                + disabled.id() + "', '" + incomplete.id() + "');")).isEqualTo("0");
    }

    /** FR-IAM-003/1 (a): five failures start a waiting time; then also the correct password is refused. */
    @Test
    void fiveFailuresStartAWaitingTime() {
        Operator operator = operator("active");
        SignInService service = testBuild();
        for (int i = 0; i < 5; i++) {
            assertThat(service.signInOperator(attempt(operator.email(), "wrong " + i, "198.51.100.30")))
                    .isEqualTo(new SignInResult.Refused());
        }
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE action = 'signin.wait_started'"
                + " AND target_id = '" + operator.id() + "';")).isEqualTo("1");
        assertThat(service.signInOperator(attempt(operator.email(), PASSWORD, "198.51.100.30")))
                .isEqualTo(new SignInResult.Refused());
    }

    /** The counting key of an operator never equals that of a user, also for the sign-in name "operator". */
    @Test
    void theOperatorKeyIsOfItsOwnKind() {
        assertThat(KEY.operatorHash("a@example.org")).isNotEqualTo(KEY.accountHash("operator", "a@example.org"))
                .isNotEqualTo(KEY.accountHash("", "a@example.org")).isNotEqualTo(KEY.accountHash(null, "a@example.org"))
                .isEqualTo(KEY.operatorHash("A@Example.org")).matches("[0-9a-f]{64}");
    }
}
