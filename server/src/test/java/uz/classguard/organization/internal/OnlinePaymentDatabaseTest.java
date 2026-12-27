package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.SubscriptionService.Change;
import uz.classguard.organization.internal.SubscriptionService.Plan;
import uz.classguard.organization.internal.SubscriptionService.PlanChange;
import uz.classguard.organization.internal.SubscriptionService.PlanInput;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.PaymentAccounts;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Map 17.7 online payment (D-245, change file 0059) against PostgreSQL: the Payme Merchant API and CLICK's Prepare and
 * Complete pay an issued invoice once, apply its plan, answer repeated calls with the first answer, and refuse wrong
 * amounts, foreign signatures, closed invoices and late payments.
 */
class OnlinePaymentDatabaseTest {

    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "First Operator", "127.0.0.1",
            "req-payment");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PAYME_AUTH = "Basic " + Base64.getEncoder().encodeToString(
            "Paycom:test-key-0123456789".getBytes(StandardCharsets.UTF_8));
    private static final String CLICK_KEY = "click-secret";

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static SubscriptionService subscriptions;
    private static final MovableClock CLOCK = new MovableClock();
    private static OnlinePayments payments;

    /** A clock the test moves forward. */
    private static final class MovableClock extends Clock {
        private Duration offset = Duration.ZERO;

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.now().plus(offset);
        }
    }

    private static final PaymentAccounts ACCOUNTS = new PaymentAccounts() {
        @Override
        public Optional<Payme> payme() {
            return Optional.of(new Payme() {
                @Override
                public String merchantId() {
                    return "64f0c0ffee";
                }

                @Override
                public String checkoutUrl() {
                    return "https://test.paycom.uz";
                }

                @Override
                public boolean authorized(String header) {
                    return PAYME_AUTH.equals(header);
                }
            });
        }

        @Override
        public Optional<Click> click() {
            return Optional.of(new Click() {
                @Override
                public String serviceId() {
                    return "101";
                }

                @Override
                public String merchantId() {
                    return "202";
                }

                @Override
                public boolean signed(String clickTransId, String serviceId, String merchantTransId,
                        String merchantPrepareId, String amount, String action, String signTime, String sign) {
                    return sign(clickTransId, serviceId, merchantTransId, merchantPrepareId, amount, action, signTime)
                            .equals(sign);
                }
            });
        }

        @Override
        public Optional<String> returnUrl() {
            return Optional.of("https://school.example/subscription");
        }
    };

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        subscriptions = new SubscriptionService(storage, TestAuditLogs.real(), () -> false, s -> 0L, CLOCK);
        payments = new OnlinePayments(storage, subscriptions, ACCOUNTS, CLOCK);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static String sign(String... parts) {
        String[] p = parts;
        String text = p[0] + p[1] + CLICK_KEY + p[2] + p[3] + p[4] + p[5] + p[6];
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(
                    text.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real())
                .create(new NewOrganization("School " + name, name, "owner@example.org", null), OPERATOR))
                .organization();
    }

    private static SubscriptionService.Invoice invoice(OrganizationId org, long amount) {
        Plan plan = ((PlanChange.Done) subscriptions.createPlan(new PlanInput("Pay plan " + UUID.randomUUID()
                .toString().substring(0, 8), 50, 365, amount, false), OPERATOR)).plan();
        Change.Done issued = (Change.Done) subscriptions.issueInvoice(org.value(), plan.id(), 1, null, OPERATOR);
        return issued.detail().invoices().get(0);
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static Map<String, Object> payme(String method, String params) {
        return payme(PAYME_AUTH, method, params);
    }

    private static Map<String, Object> payme(String auth, String method, String params) {
        return payments.payme(auth, JSON.readTree("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"" + method
                + "\",\"params\":" + params + "}"));
    }

    @SuppressWarnings("unchecked")
    private static Object errorCode(Map<String, Object> answer) {
        return answer.get("error") == null ? null : ((Map<String, Object>) answer.get("error")).get("code");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> result(Map<String, Object> answer) {
        assertThat(answer.get("error")).as("error %s", answer.get("error")).isNull();
        return (Map<String, Object>) answer.get("result");
    }

    private static String invoiceState(SubscriptionService.Invoice i) {
        return sql("SELECT state || '|' || coalesce(payment_method, '-') || '|' || coalesce(payment_reference, '-')"
                + " FROM app.invoice WHERE id = '" + i.id() + "';");
    }

    @Test
    void paymePaysAnIssuedInvoiceOnceAndAppliesItsPlan() {
        OrganizationId org = organization("payme-school");
        SubscriptionService.Invoice inv = invoice(org, 1_500_000);
        String account = "{\"invoice\":\"" + inv.number() + "\"}";
        long tiyin = 150_000_000L;

        // The owner's link: the checkout host with the merchant, the invoice number and the amount in tiyin.
        OnlinePayments.Link.Ready link = (OnlinePayments.Link.Ready) payments.link(org, inv.id(), "payme", "ru");
        assertThat(link.url()).startsWith("https://test.paycom.uz/");
        assertThat(new String(Base64.getDecoder().decode(link.url().substring("https://test.paycom.uz/".length())),
                StandardCharsets.UTF_8)).isEqualTo("m=64f0c0ffee;ac.invoice=" + inv.number() + ";a=" + tiyin
                        + ";l=ru;c=https://school.example/subscription");
        assertThat(payments.link(organization("payme-other"), inv.id(), "payme", "uz"))
                .isInstanceOf(OnlinePayments.Link.NotFound.class);
        assertThat(payments.link(org, inv.id(), "stripe", "uz")).isInstanceOf(OnlinePayments.Link.ProviderOff.class);

        // Refusals before a transaction.
        assertThat(errorCode(payme("Basic bm9wZTpub3Bl", "CheckPerformTransaction",
                "{\"amount\":" + tiyin + ",\"account\":" + account + "}"))).isEqualTo(-32504);
        assertThat(errorCode(payme("CheckPerformTransaction", "{\"amount\":" + (tiyin - 100) + ",\"account\":"
                + account + "}"))).isEqualTo(-31001);
        assertThat(errorCode(payme("CheckPerformTransaction", "{\"amount\":" + tiyin
                + ",\"account\":{\"invoice\":\"CG-20000101-ZZZZZZ\"}}"))).isEqualTo(-31050);
        assertThat(errorCode(payme("Refund", "{}"))).isEqualTo(-32601);
        assertThat(result(payme("CheckPerformTransaction", "{\"amount\":" + tiyin + ",\"account\":" + account + "}")))
                .containsEntry("allow", true);

        // Create, repeated with the same answer; a second transaction for the same invoice waits its turn.
        long time = Instant.now().toEpochMilli();
        String create = "{\"id\":\"pm0001\",\"time\":" + time + ",\"amount\":" + tiyin + ",\"account\":" + account + "}";
        Map<String, Object> created = result(payme("CreateTransaction", create));
        assertThat(created).containsEntry("state", 1);
        assertThat(result(payme("CreateTransaction", create))).isEqualTo(created);
        assertThat(errorCode(payme("CreateTransaction", "{\"id\":\"pm0002\",\"time\":" + time + ",\"amount\":" + tiyin
                + ",\"account\":" + account + "}"))).isEqualTo(-31052);
        assertThat(invoiceState(inv)).isEqualTo("issued|-|-");

        // Perform: the invoice is paid by Payme, its plan applies; repeated with the same answer.
        Map<String, Object> performed = result(payme("PerformTransaction", "{\"id\":\"pm0001\"}"));
        assertThat(performed).containsEntry("state", 2).containsEntry("transaction", created.get("transaction"));
        assertThat(result(payme("PerformTransaction", "{\"id\":\"pm0001\"}"))).isEqualTo(performed);
        assertThat(invoiceState(inv)).isEqualTo("paid|payme|pm0001");
        assertThat(subscriptions.status(org).planName()).isEqualTo(inv.planName());
        assertThat(subscriptions.status(org).trial()).isFalse();
        assertThat(sql("SELECT actor_name FROM app.subscription_event WHERE organization_id = '" + org.value()
                + "' AND kind = 'invoice_paid';")).isEqualTo("Payme");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'subscription.invoice_paid' AND actor_kind = 'system';")).isEqualTo("1");

        // A paid invoice: no cancel of the performed transaction, no new transaction, no link.
        assertThat(errorCode(payme("CancelTransaction", "{\"id\":\"pm0001\",\"reason\":5}"))).isEqualTo(-31007);
        assertThat(errorCode(payme("CheckPerformTransaction", "{\"amount\":" + tiyin + ",\"account\":" + account
                + "}"))).isEqualTo(-31051);
        assertThat(payments.link(org, inv.id(), "payme", "uz")).isInstanceOf(OnlinePayments.Link.NotPayable.class);

        // CheckTransaction and the statement.
        Map<String, Object> checked = result(payme("CheckTransaction", "{\"id\":\"pm0001\"}"));
        assertThat(checked).containsEntry("state", 2).containsEntry("cancel_time", 0L)
                .containsEntry("perform_time", performed.get("perform_time")).containsEntry("reason", null);
        assertThat(errorCode(payme("CheckTransaction", "{\"id\":\"nothere\"}"))).isEqualTo(-31003);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> statement = (List<Map<String, Object>>) result(payme("GetStatement",
                "{\"from\":" + (time - 1000) + ",\"to\":" + (time + 1000) + "}")).get("transactions");
        assertThat(statement).anySatisfy(t -> assertThat(t).containsEntry("id", "pm0001")
                .containsEntry("amount", tiyin).containsEntry("state", 2)
                .containsEntry("account", Map.of("invoice", inv.number())));
    }

    @Test
    void aPaymeTransactionIsCancelledByThePayerOrAfterTwelveHours() {
        OrganizationId org = organization("payme-late");
        SubscriptionService.Invoice inv = invoice(org, 200_000);
        String account = "{\"invoice\":\"" + inv.number() + "\"}";
        long tiyin = 20_000_000L;
        long time = Instant.now().toEpochMilli();

        // Cancelled while waiting; repeated with the same answer; the invoice stays open.
        result(payme("CreateTransaction", "{\"id\":\"pmc001\",\"time\":" + time + ",\"amount\":" + tiyin
                + ",\"account\":" + account + "}"));
        Map<String, Object> cancelled = result(payme("CancelTransaction", "{\"id\":\"pmc001\",\"reason\":3}"));
        assertThat(cancelled).containsEntry("state", -1);
        assertThat(result(payme("CancelTransaction", "{\"id\":\"pmc001\",\"reason\":3}"))).isEqualTo(cancelled);
        assertThat(result(payme("CheckTransaction", "{\"id\":\"pmc001\"}"))).containsEntry("reason", 3);
        assertThat(errorCode(payme("PerformTransaction", "{\"id\":\"pmc001\"}"))).isEqualTo(-31008);
        assertThat(invoiceState(inv)).isEqualTo("issued|-|-");

        // A new transaction may start; past twelve hours it cannot be performed and ends with reason 4.
        result(payme("CreateTransaction", "{\"id\":\"pmc002\",\"time\":" + time + ",\"amount\":" + tiyin
                + ",\"account\":" + account + "}"));
        CLOCK.offset = Duration.ofHours(13);
        try {
            assertThat(errorCode(payme("PerformTransaction", "{\"id\":\"pmc002\"}"))).isEqualTo(-31008);
        } finally {
            CLOCK.offset = Duration.ZERO;
        }
        assertThat(result(payme("CheckTransaction", "{\"id\":\"pmc002\"}"))).containsEntry("state", -1)
                .containsEntry("reason", 4);
        assertThat(invoiceState(inv)).isEqualTo("issued|-|-");
    }

    private static Map<String, String> click(String transId, String number, String amount, String action,
            String prepareId, String error) {
        Map<String, String> p = new HashMap<>();
        String time = "2026-12-27 10:00:00";
        p.put("click_trans_id", transId);
        p.put("service_id", "101");
        p.put("click_paydoc_id", "9" + transId);
        p.put("merchant_trans_id", number);
        p.put("amount", amount);
        p.put("action", action);
        p.put("error", error);
        p.put("error_note", "Success");
        p.put("sign_time", time);
        if (prepareId != null) {
            p.put("merchant_prepare_id", prepareId);
        }
        p.put("sign_string", sign(transId, "101", number, prepareId == null ? "" : prepareId, amount, action, time));
        return p;
    }

    @Test
    void clickPreparesAndCompletesThePaymentOfAnInvoice() {
        OrganizationId org = organization("click-school");
        SubscriptionService.Invoice inv = invoice(org, 750_000);
        String n = inv.number();

        // The owner's link.
        assertThat(((OnlinePayments.Link.Ready) payments.link(org, inv.id(), "click", "uz")).url()).isEqualTo(
                "https://my.click.uz/services/pay?service_id=101&merchant_id=202&amount=750000&transaction_param=" + n
                        + "&return_url=https%3A%2F%2Fschool.example%2Fsubscription");

        // Refusals: a foreign signature, a wrong amount, an unknown invoice, a wrong action.
        Map<String, String> forged = click("5001", n, "750000", "0", null, "0");
        forged.put("sign_string", "0".repeat(32));
        assertThat(payments.clickPrepare(forged)).containsEntry("error", -1);
        assertThat(payments.clickPrepare(click("5001", n, "749999", "0", null, "0"))).containsEntry("error", -2);
        assertThat(payments.clickPrepare(click("5001", "CG-20000101-ZZZZZZ", "750000", "0", null, "0")))
                .containsEntry("error", -5);
        assertThat(payments.clickPrepare(click("5001", n, "750000", "1", null, "0"))).containsEntry("error", -3);
        Map<String, String> missing = click("5001", n, "750000", "0", null, "0");
        missing.remove("sign_time");
        assertThat(payments.clickPrepare(missing)).containsEntry("error", -8);

        // A failed payment: Complete with CLICK's error cancels the transaction; the invoice stays open.
        Map<String, Object> first = payments.clickPrepare(click("5001", n, "750000.00", "0", null, "0"));
        assertThat(first).containsEntry("error", 0).containsEntry("click_trans_id", 5001L);
        String prepared = first.get("merchant_prepare_id").toString();
        assertThat(payments.clickComplete(click("5001", n, "750000.00", "1", prepared, "-5017")))
                .containsEntry("error", -9);
        assertThat(invoiceState(inv)).isEqualTo("issued|-|-");

        // A second try is paid; Complete repeated gets the same answer; the invoice is closed for more payments.
        Map<String, Object> second = payments.clickPrepare(click("5002", n, "750000", "0", null, "0"));
        String prepared2 = second.get("merchant_prepare_id").toString();
        assertThat(payments.clickComplete(click("5002", n, "750000", "1", "999999", "0"))).containsEntry("error", -6);
        Map<String, Object> done = payments.clickComplete(click("5002", n, "750000", "1", prepared2, "0"));
        assertThat(done).containsEntry("error", 0).containsEntry("merchant_confirm_id", Long.parseLong(prepared2));
        assertThat(payments.clickComplete(click("5002", n, "750000", "1", prepared2, "0"))).isEqualTo(done);
        assertThat(invoiceState(inv)).isEqualTo("paid|click|5002");
        assertThat(subscriptions.status(org).planName()).isEqualTo(inv.planName());
        assertThat(payments.clickPrepare(click("5003", n, "750000", "0", null, "0"))).containsEntry("error", -4);
    }
}
