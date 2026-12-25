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
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Known browsers in the password step (FR-IAM-003/3 to /6, SECURITY_ARCHITECTURE §2.1, D-50, D-51; AT-113 without the
 * second factor), with the completion of the insecure-test build and the real database.
 */
class KnownBrowserTest {

    private static final String PASSWORD = "known browser password";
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

    private record Org(OrganizationId id, String name) {
    }

    private static Org organization() {
        String name = "known-" + (++counter);
        OrganizationId id = ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real())
                .create(new NewOrganization("K", name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        for (String email : List.of("user@example.org", "other@example.org")) {
            storage.inOrganization(id, Access.READ_WRITE, s -> s.update("INSERT INTO app.user_account"
                    + " (organization_id, id, email, name, role, state, password_hash, created_at, revision)"
                    + " VALUES (?, ?, ?, 'User', 'owner', 'active', ?, now(), 1)", id, UUID.randomUUID(), email,
                    passwordHash));
        }
        return new Org(id, name);
    }

    private static SignInService service() {
        AuditLog audit = TestAuditLogs.real();
        return new SignInService(storage, audit, HASHING, new PasswordGate(4, Duration.ofSeconds(2), 16),
                new StorageState(storage, audit, Clock.systemUTC()), KEY, SignInSettings.defaults(),
                Clock.systemUTC(), new PasswordOnlyCompletion(audit, Clock.systemUTC()));
    }

    private static SignInResult signIn(SignInService service, Org org, String email, String password,
            String address, List<String> browsers) {
        return service.signIn(new SignInService.Attempt(org.name(), email, password, address,
                "req-" + UUID.randomUUID(), browsers));
    }

    /** A complete sign-in from a new browser: the value it gets. */
    private static String knownBrowser(SignInService service, Org org, String address) {
        SignInResult.SignedIn signedIn = (SignInResult.SignedIn) signIn(service, org, "user@example.org", PASSWORD,
                address, List.of());
        assertThat(signedIn.browser().replaced()).isNull();
        return signedIn.browser().value();
    }

    private static void startWaitingTime(SignInService service, Org org, String address) {
        for (int i = 0; i < 5; i++) {
            assertThat(signIn(service, org, "user@example.org", "wrong " + i, address, List.of()))
                    .isEqualTo(new SignInResult.Refused());
        }
    }

    @Test
    void aCompleteSignInMakesTheBrowserKnownForNinetyDaysAndALaterOneKeepsTheEnd() {
        Org org = organization();
        SignInService service = service();
        String first = knownBrowser(service, org, "192.0.2.50");
        assertThat(sql("SELECT count(*), bool_and(expires_at = started_at + interval '90 days')"
                + " FROM app.user_known_browser WHERE organization_id = '" + org.id().value() + "';"))
                .isEqualTo("1|t");
        String expires = sql("SELECT expires_at FROM app.user_known_browser WHERE organization_id = '"
                + org.id().value() + "';");

        SignInResult.SignedIn again = (SignInResult.SignedIn) signIn(service, org, "USER@example.org", PASSWORD,
                "192.0.2.50", List.of(first));
        assertThat(again.browser().replaced()).isEqualTo(first);
        assertThat(again.browser().value()).isNotEqualTo(first).matches("[A-Za-z0-9_-]{43}");
        assertThat(sql("SELECT count(*), max(expires_at)::text = '" + expires + "' FROM app.user_known_browser"
                + " WHERE organization_id = '" + org.id().value() + "';")).as("D-51: the end does not change")
                .isEqualTo("1|t");
    }

    /** FR-IAM-003/4: during a waiting time, the known browser of the account can still sign in. */
    @Test
    void theKnownBrowserSignsInDuringAWaitingTime() {
        Org org = organization();
        SignInService service = service();
        String browser = knownBrowser(service, org, "198.51.100.50");
        startWaitingTime(service, org, "198.51.100.50");

        assertThat(signIn(service, org, "user@example.org", PASSWORD, "198.51.100.50", List.of()))
                .as("unknown browser").isEqualTo(new SignInResult.Refused());
        assertThat(signIn(service, org, "user@example.org", PASSWORD, "198.51.100.50",
                List.of("A".repeat(43), browser))).isInstanceOf(SignInResult.SignedIn.class);
    }

    /** FR-IAM-003/3, /4: failures of a known browser count only for its own limit, never for (a) to (c). */
    @Test
    void failuresOfTheKnownBrowserDoNotCountForTheOtherLimits() {
        Org org = organization();
        SignInService service = service();
        String browser = knownBrowser(service, org, "198.51.100.51");
        for (int i = 0; i < 4; i++) {
            assertThat(signIn(service, org, "user@example.org", "wrong", "198.51.100.51", List.of(browser)))
                    .isEqualTo(new SignInResult.Refused());
        }
        for (int i = 0; i < 4; i++) {
            signIn(service, org, "user@example.org", "wrong", "198.51.100.51", List.of());
        }
        assertThat(sql("SELECT count(*) FROM app.sign_in_failure WHERE kind = 'wait_start';")).isEqualTo("0");
        assertThat(signIn(service, org, "user@example.org", PASSWORD, "198.51.100.51", List.of()))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    /**
     * D-50, FR-IAM-003/4, /6: at its own limit the known browser ends with a record and its reason, and the correct
     * password is then refused from this address; an ended value never works again.
     */
    @Test
    void theOwnLimitEndsTheKnownBrowserAndStartsAWaitingTime() {
        Org org = organization();
        SignInService service = service();
        String browser = knownBrowser(service, org, "203.0.113.50");
        for (int i = 0; i < 5; i++) {
            assertThat(signIn(service, org, "user@example.org", "wrong", "203.0.113.50", List.of(browser)))
                    .isEqualTo(new SignInResult.Refused());
        }
        assertThat(sql("SELECT count(*) FROM app.user_known_browser WHERE organization_id = '" + org.id().value()
                + "';")).isEqualTo("0");
        assertThat(sql("SELECT actor_kind, details->>'reason', target_kind FROM audit.organization_record"
                + " WHERE organization_id = '" + org.id().value() + "' AND action = 'access.known_browser_ended';"))
                .isEqualTo("system|own_limit|user");
        assertThat(sql("SELECT wait_limit FROM app.sign_in_failure WHERE kind = 'wait_start';"))
                .isEqualTo("account_address");

        assertThat(signIn(service, org, "user@example.org", PASSWORD, "203.0.113.50", List.of(browser)))
                .isEqualTo(new SignInResult.Refused());
        assertThat(signIn(service, org, "user@example.org", PASSWORD, "203.0.113.51", List.of()))
                .as("only this address waits").isInstanceOf(SignInResult.SignedIn.class);
    }

    /** FR-IAM-003/6: after 90 days the value has no effect. */
    @Test
    void afterNinetyDaysTheValueHasNoEffect() {
        Org org = organization();
        SignInService service = service();
        String browser = knownBrowser(service, org, "192.0.2.60");
        sql("UPDATE app.user_known_browser SET started_at = now() - interval '90 days 1 minute',"
                + " expires_at = now() - interval '1 minute'"
                + " WHERE organization_id = '" + org.id().value() + "';");
        startWaitingTime(service, org, "192.0.2.60");
        assertThat(signIn(service, org, "user@example.org", PASSWORD, "192.0.2.60", List.of(browser)))
                .isEqualTo(new SignInResult.Refused());
    }

    /** DATABASE_ARCHITECTURE §4: a value has no effect for another account, also of the same organization. */
    @Test
    void aValueHasNoEffectForAnotherAccount() {
        Org org = organization();
        SignInService service = service();
        String browser = knownBrowser(service, org, "192.0.2.70");
        for (int i = 0; i < 5; i++) {
            signIn(service, org, "other@example.org", "wrong", "192.0.2.70", List.of());
        }
        assertThat(signIn(service, org, "other@example.org", PASSWORD, "192.0.2.70", List.of(browser)))
                .isEqualTo(new SignInResult.Refused());
        assertThat(sql("SELECT count(*) FROM app.sign_in_failure WHERE known_browser_hash IS NOT NULL;"))
                .isEqualTo("0");
    }

    /** SECURITY_ARCHITECTURE §2.1: only the hash is stored; the value is in no record. */
    @Test
    void theValueIsStoredOnlyAsAHash() {
        Org org = organization();
        String browser = knownBrowser(service(), org, "192.0.2.80");
        assertThat(sql("SELECT value_hash FROM app.user_known_browser WHERE organization_id = '" + org.id().value()
                + "';")).isEqualTo(KnownBrowsers.hash(browser, org.name(), "user@example.org"));
        assertThat(sql("SELECT count(*) FROM audit.organization_record r WHERE r::text LIKE '%" + browser + "%';"))
                .isEqualTo("0");
        assertThat(sql("SELECT count(*) FROM app.user_known_browser b WHERE b::text LIKE '%" + browser + "%';"))
                .isEqualTo("0");
    }

    @Test
    void operatorsHaveKnownBrowsersOfTheirOwn() {
        String email = "kb-operator" + (++counter) + "@example.org";
        UUID operator = UUID.randomUUID();
        sql("INSERT INTO app.operator_account (id, email, name, state, password_hash, created_at, completed_at,"
                + " revision) VALUES ('" + operator + "', '" + email + "', 'Operator', 'active', '" + passwordHash
                + "', now(), now(), 1);");
        SignInService service = service();
        SignInResult.SignedIn signedIn = (SignInResult.SignedIn) service.signInOperator(
                new SignInService.OperatorAttempt(email, PASSWORD, "192.0.2.90", "req-op"));
        String browser = signedIn.browser().value();
        assertThat(sql("SELECT value_hash FROM app.operator_known_browser WHERE operator_id = '" + operator + "';"))
                .isEqualTo(KnownBrowsers.hash(browser, null, email));
        for (int i = 0; i < 5; i++) {
            service.signInOperator(new SignInService.OperatorAttempt(email, "wrong", "192.0.2.90", "req-w" + i));
        }
        assertThat(service.signInOperator(new SignInService.OperatorAttempt(email, PASSWORD, "192.0.2.90",
                "req-x"))).isEqualTo(new SignInResult.Refused());
        assertThat(service.signInOperator(new SignInService.OperatorAttempt(email, PASSWORD, "192.0.2.90",
                "req-y", List.of(browser)))).isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void theCookieKeepsOneValuePerAccountAndAtMostEight() {
        List<String> values = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            values.add(String.valueOf((char) ('a' + i)).repeat(43));
        }
        String cookie = KnownBrowsers.cookieAfter(values, new KnownBrowsers.Registered("z".repeat(43), null));
        assertThat(KnownBrowsers.parse(cookie)).hasSize(8).doesNotContain("a".repeat(43)).endsWith("z".repeat(43));
        assertThat(KnownBrowsers.parse(KnownBrowsers.cookieAfter(values,
                new KnownBrowsers.Registered("y".repeat(43), "c".repeat(43))))).hasSize(8)
                .doesNotContain("c".repeat(43)).contains("a".repeat(43));
        assertThat(KnownBrowsers.parse("bad.value." + "q".repeat(43))).containsExactly("q".repeat(43));
        assertThat(KnownBrowsers.parse(null)).isEmpty();
    }
}
