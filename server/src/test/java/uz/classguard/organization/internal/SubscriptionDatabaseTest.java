package uz.classguard.organization.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.device.internal.TestDeviceRegistrations;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.Licensing;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.SubscriptionService.Change;
import uz.classguard.organization.internal.SubscriptionService.Plan;
import uz.classguard.organization.internal.SubscriptionService.PlanChange;
import uz.classguard.organization.internal.SubscriptionService.PlanInput;
import uz.classguard.organization.internal.SubscriptionService.Redemption;
import uz.classguard.organization.internal.SubscriptionService.Status;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ActiveDevices;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Map section 17 against PostgreSQL (D-218 to D-221): the trial of a new organization, plans, applying a plan,
 * activation codes, invoices and payments, the device limit and the read-only state at enrollment, and the overview.
 */
class SubscriptionDatabaseTest {

    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "First Operator", "127.0.0.1",
            "req-subscription");
    private static final ActiveDevices ACTIVE = s -> s.queryOne(
            "SELECT count(*) AS n FROM app.device WHERE state IN ('pending', 'active')").orElseThrow().getLong("n");

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static SubscriptionService subscriptions;
    private static DeviceRegistration devices;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        subscriptions = new SubscriptionService(storage, TestAuditLogs.real(), () -> false, ACTIVE,
                java.time.Clock.systemUTC());
        devices = TestDeviceRegistrations.licensed(TestAuditLogs.real(), subscriptions);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real())
                .create(new NewOrganization("School " + name, name, "owner@example.org", null), OPERATOR))
                .organization();
    }

    private static Plan plan(String name, int limit, int days, long price) {
        return ((PlanChange.Done) subscriptions.createPlan(new PlanInput(name, limit, days, price, false), OPERATOR))
                .plan();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    /** One more computer enrolled in the organization, or the refusal of the subscription. */
    private static String enroll(OrganizationId organization, String name) {
        try {
            storage.inOrganization(organization, Access.READ_WRITE, s -> devices.registerPending(s,
                    new DeviceRegistration.NewDevice(name, "windows", "11", "1.0.0",
                            (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", ""), null),
                    Instant.now(), DeviceRegistration.Enrollment.token(UUID.randomUUID()), "req-enroll",
                    "127.0.0.1"));
            return "enrolled";
        } catch (DeviceRegistration.NotLicensed e) {
            return e.reason();
        }
    }

    @Test
    void aNewOrganizationStartsWithATrialOfThirtyDaysAndTenComputers() {
        OrganizationId org = organization("trial-school");
        Status status = subscriptions.status(org);
        assertThat(status.state()).isEqualTo("active");
        assertThat(status.trial()).isTrue();
        assertThat(status.planName()).isEqualTo("Trial");
        assertThat(status.deviceLimit()).isEqualTo(10);
        assertThat(status.devicesUsed()).isZero();
        assertThat(Duration.between(status.startsAt(), status.endsAt())).isEqualTo(Duration.ofDays(30));
        assertThat(status.blockedFrom()).isEqualTo(status.endsAt().plus(Duration.ofDays(3)));
        assertThat(subscriptions.ownHistory(org).events()).extracting(SubscriptionService.Event::kind)
                .containsExactly("trial_started");
    }

    @Test
    void plansAreCreatedChangedAndKeptUniqueByName() {
        Plan standard = plan("Standard " + UUID.randomUUID().toString().substring(0, 8), 100, 365, 12_000_000);
        assertThat(standard.revision()).isEqualTo(1);
        assertThat(subscriptions.createPlan(new PlanInput(standard.name(), 5, 30, 0L, false), OPERATOR))
                .isInstanceOf(PlanChange.NameUsed.class);
        assertThatThrownBy(() -> subscriptions.createPlan(new PlanInput("Bad", 0, 30, 0L, false), OPERATOR))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("deviceLimit");
        assertThat(subscriptions.changePlan(standard.id(), new PlanInput(standard.name(), 120, 365, 13_000_000L, false),
                9, OPERATOR)).isEqualTo(new PlanChange.Stale(1));
        PlanChange changed = subscriptions.changePlan(standard.id(),
                new PlanInput(standard.name(), 120, 365, 13_000_000L, true), 1, OPERATOR);
        assertThat(((PlanChange.Done) changed).plan().archived()).isTrue();
        assertThat(subscriptions.plans()).filteredOn(p -> p.id().equals(standard.id())).singleElement()
                .satisfies(p -> {
                    assertThat(p.deviceLimit()).isEqualTo(120);
                    assertThat(p.revision()).isEqualTo(2);
                });
        OrganizationId org = organization("archived-plan");
        assertThat(subscriptions.activate(org.value(), standard.id(), 1, null, OPERATOR))
                .isInstanceOf(Change.PlanArchived.class);
        assertThat(subscriptions.activate(org.value(), UUID.randomUUID(), 1, null, OPERATOR))
                .isEqualTo(new Change.NotFound("plan"));
    }

    @Test
    void theOperatorAppliesAPlanFromNowAndTheSamePlanAgainExtendsFromItsEnd() {
        OrganizationId org = organization("activate");
        Plan pro = plan("Pro " + UUID.randomUUID().toString().substring(0, 8), 500, 365, 30_000_000);
        Change first = subscriptions.activate(org.value(), pro.id(), 1, "Contract 12/2026", OPERATOR);
        Status after = ((Change.Done) first).detail().status();
        assertThat(after.trial()).isFalse();
        assertThat(after.planName()).isEqualTo(pro.name());
        assertThat(after.deviceLimit()).isEqualTo(500);
        assertThat(Duration.between(after.startsAt(), after.endsAt())).isEqualTo(Duration.ofDays(365));

        Status extended = ((Change.Done) subscriptions.activate(org.value(), pro.id(), 2, null, OPERATOR)).detail()
                .status();
        assertThat(extended.startsAt()).isEqualTo(after.startsAt());
        assertThat(extended.endsAt()).isEqualTo(after.endsAt().plus(Duration.ofDays(730)));
        assertThatThrownBy(() -> subscriptions.activate(org.value(), pro.id(), 6, null, OPERATOR))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("periods");

        assertThat(subscriptions.detail(org.value()).orElseThrow().events())
                .extracting(SubscriptionService.Event::kind).containsExactly("activated", "activated", "trial_started");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'subscription.activated';")).isEqualTo("2");
        assertThat(sql("SELECT count(*) FROM audit.platform_record WHERE action = 'subscription.activated'"
                + " AND details->>'organization_id' = '" + org.value() + "';")).isEqualTo("2");
        assertThat(subscriptions.detail(UUID.randomUUID())).isEmpty();
        assertThat(subscriptions.activate(UUID.randomUUID(), pro.id(), 1, null, OPERATOR))
                .isEqualTo(new Change.NotFound("organization"));
    }

    @Test
    void anActivationCodeIsShownOnceStoredAsAHashAndRedeemedOnlyOnceByItsOrganization() {
        OrganizationId org = organization("code");
        OrganizationId other = organization("code-other");
        Plan standard = plan("Code plan " + UUID.randomUUID().toString().substring(0, 8), 50, 180, 6_000_000);
        Change.CodeIssued issued = (Change.CodeIssued) subscriptions.issueCode(org.value(), standard.id(), 2,
                OPERATOR);
        assertThat(issued.code()).matches("[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}");
        assertThat(issued.issued().state()).isEqualTo("open");
        assertThat(issued.issued().periodDays()).isEqualTo(360);
        assertThat(sql("SELECT count(*) FROM app.activation_code WHERE code_hash = '"
                + SubscriptionService.hash(issued.code()) + "';")).isEqualTo("1");
        assertThat(sql("SELECT count(*) FROM app.activation_code WHERE code_hash LIKE '%" + issued.code() + "%';"))
                .isEqualTo("0");

        UUID owner = UUID.randomUUID();
        assertThat(subscriptions.redeem(other, issued.code(), owner, "Other Owner", null, "req-1"))
                .isInstanceOf(Redemption.Refused.class);
        assertThat(subscriptions.redeem(org, "nonsense", owner, "Owner", null, "req-2"))
                .isInstanceOf(Redemption.Refused.class);
        Redemption done = subscriptions.redeem(org, " " + issued.code().toLowerCase().replace("-", " ") + " ", owner,
                "Owner", "10.0.0.5", "req-3");
        assertThat(done).isInstanceOf(Redemption.Done.class);
        Status status = ((Redemption.Done) done).status();
        assertThat(status.planName()).isEqualTo(standard.name());
        assertThat(status.deviceLimit()).isEqualTo(50);
        assertThat(Duration.between(status.startsAt(), status.endsAt())).isEqualTo(Duration.ofDays(360));
        assertThat(subscriptions.redeem(org, issued.code(), owner, "Owner", null, "req-4"))
                .isInstanceOf(Redemption.Refused.class);

        Change.CodeIssued second = (Change.CodeIssued) subscriptions.issueCode(org.value(), standard.id(), 1,
                OPERATOR);
        assertThat(subscriptions.cancelCode(org.value(), second.issued().id(), OPERATOR))
                .isInstanceOf(Change.Done.class);
        assertThat(subscriptions.cancelCode(org.value(), second.issued().id(), OPERATOR))
                .isEqualTo(new Change.Conflict("code_not_open"));
        assertThat(subscriptions.redeem(org, second.code(), owner, "Owner", null, "req-5"))
                .isInstanceOf(Redemption.Refused.class);
        assertThat(subscriptions.detail(org.value()).orElseThrow().codes()).extracting(SubscriptionService.Code::state)
                .containsExactlyInAnyOrder("redeemed", "cancelled");
        assertThat(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '" + org.value()
                + "' AND action = 'subscription.code_refused';")).isEqualTo("2");
    }

    @Test
    void anInvoiceIsPaidOnceWhichAppliesItsPlanOrIsCancelled() {
        OrganizationId org = organization("invoice");
        Plan standard = plan("Invoice plan " + UUID.randomUUID().toString().substring(0, 8), 80, 365, 10_000_000);
        Change.Done issued = (Change.Done) subscriptions.issueInvoice(org.value(), standard.id(), 2, null, OPERATOR);
        SubscriptionService.Invoice invoice = issued.detail().invoices().get(0);
        assertThat(invoice.number()).matches("CG-[0-9]{8}-[0-9A-Z]{6}");
        assertThat(invoice.amountUzs()).isEqualTo(20_000_000);
        assertThat(invoice.state()).isEqualTo("issued");
        assertThat(issued.detail().status().trial()).isTrue();

        assertThatThrownBy(() -> subscriptions.recordPayment(org.value(), invoice.id(), "crypto", null, 1, OPERATOR))
                .isInstanceOf(InvalidInput.class).extracting("field").isEqualTo("method");
        assertThat(subscriptions.recordPayment(org.value(), invoice.id(), "bank_transfer", "PP-77", 5, OPERATOR))
                .isEqualTo(new Change.Conflict("revision_conflict"));
        Change.Done paid = (Change.Done) subscriptions.recordPayment(org.value(), invoice.id(), "bank_transfer",
                " PP-77 ", 1, OPERATOR);
        SubscriptionService.Invoice after = paid.detail().invoices().get(0);
        assertThat(after.state()).isEqualTo("paid");
        assertThat(after.paymentMethod()).isEqualTo("bank_transfer");
        assertThat(after.paymentReference()).isEqualTo("PP-77");
        Status status = paid.detail().status();
        assertThat(status.planName()).isEqualTo(standard.name());
        assertThat(Duration.between(status.startsAt(), status.endsAt())).isEqualTo(Duration.ofDays(730));
        assertThat(subscriptions.recordPayment(org.value(), invoice.id(), "cash", null, 2, OPERATOR))
                .isEqualTo(new Change.Conflict("invoice_not_open"));
        assertThat(subscriptions.cancelInvoice(org.value(), invoice.id(), 2, OPERATOR))
                .isEqualTo(new Change.Conflict("invoice_not_open"));

        Change.Done other = (Change.Done) subscriptions.issueInvoice(org.value(), standard.id(), 1, 5_000_000L,
                OPERATOR);
        SubscriptionService.Invoice open = other.detail().invoices().stream().filter(i -> i.state().equals("issued"))
                .findFirst().orElseThrow();
        assertThat(open.amountUzs()).isEqualTo(5_000_000);
        assertThat(((Change.Done) subscriptions.cancelInvoice(org.value(), open.id(), 1, OPERATOR)).detail()
                .invoices()).extracting(SubscriptionService.Invoice::state)
                .containsExactlyInAnyOrder("paid", "cancelled");
        assertThat(subscriptions.ownHistory(org).events()).extracting(SubscriptionService.Event::kind)
                .containsExactly("invoice_cancelled", "invoice_issued", "invoice_paid", "invoice_issued",
                        "trial_started");
    }

    @Test
    void enrollmentStopsAtTheDeviceLimitAndAfterTheGracePeriodButNotDuringIt() {
        OrganizationId org = organization("limit");
        Plan tiny = plan("Tiny " + UUID.randomUUID().toString().substring(0, 8), 2, 30, 0);
        subscriptions.activate(org.value(), tiny.id(), 1, null, OPERATOR);
        assertThat(enroll(org, "PC-1")).isEqualTo("enrolled");
        assertThat(enroll(org, "PC-2")).isEqualTo("enrolled");
        assertThat(enroll(org, "PC-3")).isEqualTo(Licensing.DEVICE_LIMIT_REACHED);
        assertThat(subscriptions.status(org).devicesUsed()).isEqualTo(2);
        sql("UPDATE app.device SET state = 'retired', retired_at = now(), removal_confirmed = true WHERE organization_id = '" + org.value()
                + "' AND name = 'PC-1';");
        assertThat(enroll(org, "PC-3")).isEqualTo("enrolled");

        // Ended two days ago: grace (3 days, D-285), everything still works.
        sql("UPDATE app.subscription SET starts_at = now() - interval '40 days', ends_at = now() - interval '2 days'"
                + " WHERE organization_id = '" + org.value() + "';");
        assertThat(subscriptions.status(org).state()).isEqualTo("grace");
        assertThat(subscriptions.blocked(org)).isFalse();
        // Ended four days ago: blocked, no new computer.
        sql("UPDATE app.subscription SET ends_at = now() - interval '4 days' WHERE organization_id = '" + org.value()
                + "';");
        assertThat(subscriptions.status(org).state()).isEqualTo("blocked");
        assertThat(subscriptions.blocked(org)).isTrue();
        sql("UPDATE app.device SET state = 'retired', retired_at = now(), removal_confirmed = true WHERE organization_id = '" + org.value()
                + "';");
        assertThat(enroll(org, "PC-4")).isEqualTo(Licensing.SUBSCRIPTION_EXPIRED);
        // Renewed: the same plan after its end starts again from now.
        Status renewed = ((Change.Done) subscriptions.activate(org.value(), tiny.id(), 1, null, OPERATOR)).detail()
                .status();
        assertThat(renewed.state()).isEqualTo("active");
        assertThat(renewed.endsAt()).isAfter(Instant.now().plus(Duration.ofDays(29)));
        assertThat(enroll(org, "PC-4")).isEqualTo("enrolled");

        // An organization without a subscription (created before D-218) has no limit.
        OrganizationId old = organization("no-subscription");
        sql("DELETE FROM app.subscription WHERE organization_id = '" + old.value() + "';");
        assertThat(subscriptions.status(old).state()).isEqualTo("none");
        assertThat(subscriptions.blocked(old)).isFalse();
        for (int i = 0; i < 12; i++) {
            assertThat(enroll(old, "Old-PC-" + i)).isEqualTo("enrolled");
        }
    }

    @Test
    void theOwnerOrdersComputersForMonthsAtFiveThousandSumAndThePaymentExtendsFromTheEnd() {
        OrganizationId org = organization("per-computer");
        assertThat(enroll(org, "PC-1")).isEqualTo("enrolled");
        assertThat(enroll(org, "PC-2")).isEqualTo("enrolled");
        Instant trialEnds = subscriptions.status(org).endsAt();

        // 5 computers × 3 months × 5,000 = 75,000; the trial's rest is not charged, the months follow the trial.
        SubscriptionService.Quote q = subscriptions.quote(org, 5, 3);
        assertThat(q.amountUzs()).isEqualTo(75_000);
        assertThat(q.addedUzs()).isZero();
        assertThat(q.minimumComputers()).isEqualTo(2);
        assertThat(q.startsAt()).isEqualTo(trialEnds);
        assertThat(q.endsAt()).isEqualTo(trialEnds.plus(Duration.ofDays(90)));
        assertThatThrownBy(() -> subscriptions.quote(org, 5, 13)).isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> subscriptions.quote(org, 0, 1)).isInstanceOf(InvalidInput.class);

        // Fewer computers than enrolled are refused.
        assertThat(subscriptions.order(org, 1, 1, UUID.randomUUID(), "Owner", "127.0.0.1", null))
                .isEqualTo(new SubscriptionService.Order.BelowUsed(2));
        SubscriptionService.Invoice invoice = ((SubscriptionService.Order.Done) subscriptions.order(org, 5, 3,
                UUID.randomUUID(), "Owner", "127.0.0.1", null)).invoice();
        assertThat(invoice.perComputer()).isTrue();
        assertThat(invoice.amountUzs()).isEqualTo(75_000);
        assertThat(invoice.deviceLimit()).isEqualTo(5);
        assertThat(invoice.periods()).isEqualTo(3);

        // Paid online: 5 computers until the trial's end plus 90 days, no plan, no trial.
        Optional<SubscriptionService.OnlineRefusal> refusal = storage.inOrganization(org, Access.READ_WRITE,
                s -> subscriptions.payOnline(s, invoice.id(), "payme", "tx-1", 75_000, Instant.now()));
        assertThat(refusal).isEmpty();
        Status paid = subscriptions.status(org);
        assertThat(paid.trial()).isFalse();
        assertThat(paid.planName()).isEqualTo(SubscriptionService.PER_COMPUTER_NAME);
        assertThat(paid.deviceLimit()).isEqualTo(5);
        assertThat(paid.endsAt()).isEqualTo(trialEnds.plus(Duration.ofDays(90)));

        // 2 more computers in the running paid period pay its rest for the added ones, rounded up to 100 UZS.
        SubscriptionService.Quote more = subscriptions.quote(org, 7, 1);
        long days = more.addedDays();
        assertThat(days).isBetween(119L, 121L);
        assertThat(more.addedUzs()).isEqualTo((2 * days * 5_000 + 2_999) / 3_000 * 100);
        assertThat(more.amountUzs()).isEqualTo(35_000 + more.addedUzs());
        assertThat(more.startsAt()).isEqualTo(paid.endsAt());

        // An open order is cancelled by the owner; a paid one is not; at most five are open.
        SubscriptionService.Invoice open = ((SubscriptionService.Order.Done) subscriptions.order(org, 7, 1,
                UUID.randomUUID(), "Owner", "127.0.0.1", null)).invoice();
        assertThat(subscriptions.cancelOrder(org, open.id(), UUID.randomUUID(), "Owner", "127.0.0.1", null))
                .isInstanceOf(Change.Done.class);
        assertThat(subscriptions.cancelOrder(org, invoice.id(), UUID.randomUUID(), "Owner", "127.0.0.1", null))
                .isEqualTo(new Change.Conflict("invoice_not_open"));
        for (int i = 0; i < SubscriptionService.MAX_OPEN_ORDERS; i++) {
            assertThat(subscriptions.order(org, 5, 1, UUID.randomUUID(), "Owner", "127.0.0.1", null))
                    .isInstanceOf(SubscriptionService.Order.Done.class);
        }
        assertThat(subscriptions.order(org, 5, 1, UUID.randomUUID(), "Owner", "127.0.0.1", null))
                .isEqualTo(new SubscriptionService.Order.TooManyOpen());

        // After the end and the grace a per-computer payment starts from now.
        sql("UPDATE app.subscription SET starts_at = now() - interval '60 days', ends_at = now() - interval '5 days'"
                + " WHERE organization_id = '" + org.value() + "';");
        assertThat(subscriptions.blocked(org)).isTrue();
        assertThat(subscriptions.quote(org, 5, 1).startsAt()).isBefore(Instant.now().plusSeconds(5));
    }

    @Test
    void theOverviewShowsEveryOrganizationWithItsUsageAndMoney() {
        OrganizationId org = organization("overview");
        Plan plan = plan("Overview " + UUID.randomUUID().toString().substring(0, 8), 30, 365, 1_000_000);
        Change.Done issued = (Change.Done) subscriptions.issueInvoice(org.value(), plan.id(), 1, null, OPERATOR);
        UUID invoice = issued.detail().invoices().get(0).id();
        enroll(org, "Overview-PC");
        SubscriptionService.Overview before = subscriptions.overview();
        SubscriptionService.OverviewItem item = before.items().stream()
                .filter(i -> i.organizationId().equals(org.value())).findFirst().orElseThrow();
        assertThat(item.status().devicesUsed()).isEqualTo(1);
        assertThat(item.openInvoices()).isEqualTo(1);
        assertThat(before.openInvoicesAmount()).isGreaterThanOrEqualTo(1_000_000);
        subscriptions.recordPayment(org.value(), invoice, "card", null, 1, OPERATOR);
        SubscriptionService.Overview after = subscriptions.overview();
        assertThat(after.paidLast30Days() - before.paidLast30Days()).isEqualTo(1_000_000);
        assertThat(after.byState().values().stream().mapToLong(Long::longValue).sum())
                .isEqualTo(after.items().size());
    }
}
