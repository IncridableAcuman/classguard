package uz.classguard.organization.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.Licensing;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ActiveDevices;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Map section 17, subscription and licensing (D-218 to D-221).
 * <ul>
 * <li>Plans (17.1): kept by the Platform Operator in the platform context; an archived plan is no longer offered.</li>
 * <li>Subscription (17.2 to 17.5): at most one per organization, with the plan's name and device limit copied, so the
 * organization context never reads a platform row. A new organization starts with a trial of {@value #TRIAL_DAYS} days
 * and {@value #TRIAL_DEVICES} computers; one created before D-218 has none and no limit. State by time: {@code active},
 * {@code expiring} from {@value #WARNING_DAYS} days before the end, {@code grace} for {@value #GRACE_DAYS} days after
 * it, then {@code blocked}: no new computer and the console closed except the subscription page (D-285, which
 * replaced the read-only console and the 7 days of D-220); enrolled computers keep their last rules.</li>
 * <li>Per-computer price (D-285): the owner orders N computers (at least those enrolled) for 1 to {@value #MAX_MONTHS}
 * months of {@value #MONTH_DAYS} days at {@value #PRICE_PER_COMPUTER_MONTH_UZS} UZS per computer and month, and pays
 * the invoice online. Paid, it extends from the current end when that is still ahead (also a trial's end); more
 * computers in a running paid period also pay the rest of that period for the added ones.</li>
 * <li>Applying a plan (activation, code, payment): the same plan before its end extends from the end, otherwise the
 * new period starts now (D-219).</li>
 * <li>Activation codes (17.4): issued by the operator for one organization and plan, shown once, stored as a SHA-256
 * hash, valid {@value #CODE_VALID_DAYS} days, entered by the organization's owner.</li>
 * <li>Invoices and payments (17.6, 17.7): recorded by the operator; a payment applies the plan (D-221).</li>
 * <li>History (17.8) and usage (17.9): every step is a subscription event and an audit record; usage is the number of
 * computers waiting or active against the limit.</li>
 * </ul>
 * The operator works on the customer tables in the organization's context (as organization creation does); each of
 * its changes is recorded in the organization's audit log and then in the platform log, in the same transaction.
 */
@Service
public class SubscriptionService implements Licensing {

    public static final int TRIAL_DAYS = 30;
    public static final int TRIAL_DEVICES = 10;
    public static final int WARNING_DAYS = 14;
    public static final int GRACE_DAYS = 3;
    /** D-285: the price of one computer for one month (30 days), in UZS. */
    public static final long PRICE_PER_COMPUTER_MONTH_UZS = 5_000;
    public static final int MONTH_DAYS = 30;
    public static final int MAX_MONTHS = 12;
    public static final int MAX_COMPUTERS = 100_000;
    /** Open per-computer invoices an organization may have at a time. */
    public static final int MAX_OPEN_ORDERS = 5;
    /** The name of a per-computer subscription and invoice (no plan). */
    public static final String PER_COMPUTER_NAME = "Per computer";
    public static final int CODE_VALID_DAYS = 30;
    public static final int MAX_PERIODS = 5;
    public static final String TRIAL_NAME = "Trial";

    /** States of a subscription; {@code none} for an organization without one (no limit). */
    public static final List<String> STATES = List.of("none", "active", "expiring", "grace", "blocked");
    public static final Set<String> PAYMENT_METHODS = Set.of("bank_transfer", "cash", "card", "other");

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String NUMBER_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_ORGANIZATIONS = 5000;

    // ------------------------------------------------------------------------------------------------- results

    /** A plan of the operator. */
    public record Plan(UUID id, String name, int deviceLimit, int periodDays, long priceUzs, boolean archived,
            Instant changedAt, String changedByName, long revision) {
    }

    /** What the operator types for a plan. */
    public record PlanInput(String name, Integer deviceLimit, Integer periodDays, Long priceUzs, Boolean archived) {
    }

    /**
     * The subscription of one organization now.
     *
     * @param state one of {@link #STATES}
     * @param blockedFrom the moment the console closes (end plus grace, D-285), or null without one
     * @param daysLeft whole days until the end (negative after it), or null without one
     */
    public record Status(String state, String planName, boolean trial, Integer deviceLimit, long devicesUsed,
            Instant startsAt, Instant endsAt, Instant blockedFrom, Long daysLeft) {

        public boolean blocked() {
            return "blocked".equals(state);
        }
    }

    public record Event(UUID id, Instant occurredAt, String kind, String actorName, String planName,
            Integer deviceLimit, Instant endsAt, Long amountUzs, String note) {
    }

    /** @param state {@code open}, {@code redeemed}, {@code cancelled} or {@code expired} (open past its time) */
    public record Code(UUID id, String planName, int deviceLimit, int periodDays, String state, Instant createdAt,
            String createdByName, Instant expiresAt, Instant finishedAt, String finishedByName) {
    }

    public record Invoice(UUID id, String number, Instant issuedAt, String planName, int deviceLimit, int periodDays,
            int periods, long amountUzs, String state, String issuedByName, Instant paidAt, String paymentMethod,
            String paymentReference, Instant finishedAt, String finishedByName, long revision, boolean perComputer) {
    }

    /**
     * D-285: what an order of {@code computers} for {@code months} costs now. {@code addedUzs} pays the computers added
     * to a running paid period for the rest of it ({@code addedDays}); the new months start at {@code startsAt}.
     */
    public record Quote(int computers, int months, long pricePerComputerMonthUzs, long monthsUzs, long addedUzs,
            int addedDays, long amountUzs, long minimumComputers, Instant startsAt, Instant endsAt) {
    }

    /** The answer to an owner's order. */
    public sealed interface Order {
        record Done(Invoice invoice) implements Order {
        }

        /** Fewer computers than are enrolled. */
        record BelowUsed(long used) implements Order {
        }

        /** Already {@value #MAX_OPEN_ORDERS} open per-computer invoices. */
        record TooManyOpen() implements Order {
        }
    }

    public record Detail(UUID organizationId, String organizationName, String signInName, String organizationState,
            Status status, List<Event> events, List<Code> codes, List<Invoice> invoices) {
    }

    /** One organization of the operator's overview (17.9). */
    public record OverviewItem(UUID organizationId, String name, String signInName, String organizationState,
            Status status, long openInvoices, long paidLast365Days) {
    }

    public record Overview(List<OverviewItem> items, Map<String, Long> byState, long devicesUsed, long paidLast30Days,
            long paidLast365Days, long openInvoices, long openInvoicesAmount, boolean truncated) {
    }

    /** History seen by the organization itself (17.8): its events and invoices. */
    public record OwnHistory(List<Event> events, List<Invoice> invoices) {
    }

    /** Result of a plan change. */
    public sealed interface PlanChange {
        record Done(Plan plan) implements PlanChange {
        }

        record NotFound() implements PlanChange {
        }

        record Stale(long revision) implements PlanChange {
        }

        record NameUsed() implements PlanChange {
        }
    }

    /** Result of an operator action on an organization's subscription. */
    public sealed interface Change {
        record Done(Detail detail) implements Change {
        }

        /** An activation code was issued: {@code code} is shown once. */
        record CodeIssued(String code, Code issued, Detail detail) implements Change {
        }

        /** No such organization, plan, code or invoice; {@code what} names which. */
        record NotFound(String what) implements Change {
        }

        /** The plan is archived; {@code planId}. */
        record PlanArchived() implements Change {
        }

        /** The code or invoice is not open, or the invoice was changed since it was read. */
        record Conflict(String reason) implements Change {
        }
    }

    /** Result of entering an activation code. */
    public sealed interface Redemption {
        record Done(Status status, String planName) implements Redemption {
        }

        /** Unknown, used, cancelled or expired: one answer for all (no hint to a guesser). */
        record Refused() implements Redemption {
        }
    }

    // ------------------------------------------------------------------------------------------------- state

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final ActiveDevices activeDevices;
    private final Clock clock;

    @Autowired
    SubscriptionService(Storage storage, AuditLog audit, AuditStorageState storageState, ActiveDevices activeDevices) {
        this(storage, audit, storageState, activeDevices, Clock.systemUTC());
    }

    public SubscriptionService(Storage storage, AuditLog audit, AuditStorageState storageState,
            ActiveDevices activeDevices, Clock clock) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.storageState = Objects.requireNonNull(storageState, "storageState");
        this.activeDevices = Objects.requireNonNull(activeDevices, "activeDevices");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** State of a subscription that ends at {@code ends}, at {@code now} (D-220). */
    static String state(Instant ends, Instant now) {
        if (now.isBefore(ends.minus(Duration.ofDays(WARNING_DAYS)))) {
            return "active";
        }
        if (now.isBefore(ends)) {
            return "expiring";
        }
        if (now.isBefore(ends.plus(Duration.ofDays(GRACE_DAYS)))) {
            return "grace";
        }
        return "blocked";
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    // ------------------------------------------------------------------------------------------------- licensing

    @Override
    public Optional<String> refuseEnrollment(StorageSession s, Instant now) {
        organizationOf(s);
        // The lock on the subscription row serializes the enrollments of this organization until the end of the
        // transaction (the last free place); without a subscription there is no limit and nothing to serialize.
        Optional<Row> row = s.queryOne("SELECT device_limit, ends_at FROM app.subscription FOR UPDATE");
        if (row.isEmpty()) {
            return Optional.empty();
        }
        if ("blocked".equals(state(row.get().getInstant("ends_at"), now))) {
            return Optional.of(SUBSCRIPTION_EXPIRED);
        }
        if (activeDevices.count(s) >= row.get().getInteger("device_limit")) {
            return Optional.of(DEVICE_LIMIT_REACHED);
        }
        return Optional.empty();
    }

    /** The subscription of an organization now, in its own context. */
    public Status status(OrganizationId organization) {
        return storage.inOrganization(organization, Access.READ_ONLY, s -> status(s, now()));
    }

    /** Whether the organization's console is closed now (D-285); false without a subscription. */
    public boolean blocked(OrganizationId organization) {
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> s.queryOne(
                "SELECT ends_at FROM app.subscription").map(r -> "blocked".equals(state(r.getInstant("ends_at"),
                now))).orElse(false));
    }

    private Status status(StorageSession s, Instant now) {
        long used = activeDevices.count(s);
        Optional<Row> row = s.queryOne("SELECT * FROM app.subscription");
        if (row.isEmpty()) {
            return new Status("none", null, false, null, used, null, null, null, null);
        }
        Row r = row.get();
        Instant ends = r.getInstant("ends_at");
        long secondsLeft = Duration.between(now, ends).getSeconds();
        long daysLeft = Math.floorDiv(secondsLeft, 86_400L);
        return new Status(state(ends, now), r.getString("plan_name"), r.getBoolean("trial"),
                r.getInteger("device_limit"), used, r.getInstant("starts_at"), ends,
                ends.plus(Duration.ofDays(GRACE_DAYS)), daysLeft);
    }

    /**
     * D-218: the trial of a new organization, written by organization creation in the organization's context and
     * transaction.
     */
    public static void startTrial(StorageSession s, Instant now, String actorName) {
        Instant ends = now.plus(Duration.ofDays(TRIAL_DAYS));
        s.update("""
                INSERT INTO app.subscription (organization_id, plan_id, plan_name, trial, device_limit, starts_at,
                                              ends_at, changed_at, revision)
                VALUES (?, NULL, ?, true, ?, ?, ?, ?, 1)""", organizationOf(s), TRIAL_NAME, TRIAL_DEVICES, now, ends,
                now);
        event(s, now, "trial_started", actorName, TRIAL_NAME, TRIAL_DEVICES, ends, null, null);
    }

    // ------------------------------------------------------------------------------------------------- plans

    public List<Plan> plans() {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query(
                "SELECT * FROM app.subscription_plan ORDER BY archived, price_uzs, name").stream()
                .map(SubscriptionService::plan).toList());
    }

    public PlanChange createPlan(PlanInput input, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        PlanInput p = checkPlan(input);
        UUID id = UUID.randomUUID();
        Instant now = now();
        try {
            return storage.inPlatform(Access.READ_WRITE, s -> {
                s.update("""
                        INSERT INTO app.subscription_plan (id, name, device_limit, period_days, price_uzs, archived,
                                                           created_at, changed_at, changed_by_name, revision)
                        VALUES (?, ?, ?, ?, ?, false, ?, ?, ?, 1)""", id, p.name(), p.deviceLimit(), p.periodDays(),
                        p.priceUzs(), now, now, actor.operatorName());
                audit.recordInPlatform(s, operatorRecord(actor, "subscription.plan_created", "subscription_plan", id,
                        p.name(), planDetails(p)));
                return (PlanChange) new PlanChange.Done(new Plan(id, p.name(), p.deviceLimit(), p.periodDays(),
                        p.priceUzs(), false, now, actor.operatorName(), 1));
            });
        } catch (StorageException.Conflict e) {
            if ("23505".equals(e.sqlState())) {
                return new PlanChange.NameUsed();
            }
            throw e;
        }
    }

    public PlanChange changePlan(UUID id, PlanInput input, long revision, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        PlanInput p = checkPlan(input);
        boolean archived = Boolean.TRUE.equals(input.archived());
        Instant now = now();
        try {
            return storage.inPlatform(Access.READ_WRITE, s -> {
                Optional<Row> row = s.queryOne("SELECT * FROM app.subscription_plan WHERE id = ? FOR UPDATE", id);
                if (row.isEmpty()) {
                    return new PlanChange.NotFound();
                }
                Plan before = plan(row.get());
                if (before.revision() != revision) {
                    return new PlanChange.Stale(before.revision());
                }
                s.update("""
                        UPDATE app.subscription_plan SET name = ?, device_limit = ?, period_days = ?, price_uzs = ?,
                               archived = ?, changed_at = ?, changed_by_name = ?, revision = revision + 1
                         WHERE id = ?""", p.name(), p.deviceLimit(), p.periodDays(), p.priceUzs(), archived, now,
                        actor.operatorName(), id);
                TreeMap<String, String> details = planDetails(p);
                details.put("archived", Boolean.toString(archived));
                audit.recordInPlatform(s, operatorRecord(actor, "subscription.plan_changed", "subscription_plan", id,
                        p.name(), details));
                return new PlanChange.Done(new Plan(id, p.name(), p.deviceLimit(), p.periodDays(), p.priceUzs(),
                        archived, now, actor.operatorName(), before.revision() + 1));
            });
        } catch (StorageException.Conflict e) {
            if ("23505".equals(e.sqlState())) {
                return new PlanChange.NameUsed();
            }
            throw e;
        }
    }

    private static PlanInput checkPlan(PlanInput input) {
        String name = input.name() == null ? null : input.name().strip();
        if (name == null || name.isEmpty() || name.length() > 60 || name.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidInput("name");
        }
        if (input.deviceLimit() == null || input.deviceLimit() < 1 || input.deviceLimit() > 100_000) {
            throw new InvalidInput("deviceLimit");
        }
        if (input.periodDays() == null || input.periodDays() < 1 || input.periodDays() > 1100) {
            throw new InvalidInput("periodDays");
        }
        if (input.priceUzs() == null || input.priceUzs() < 0 || input.priceUzs() > 100_000_000_000L) {
            throw new InvalidInput("priceUzs");
        }
        return new PlanInput(name, input.deviceLimit(), input.periodDays(), input.priceUzs(), input.archived());
    }

    private static TreeMap<String, String> planDetails(PlanInput p) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("device_limit", Integer.toString(p.deviceLimit()));
        details.put("period_days", Integer.toString(p.periodDays()));
        details.put("price_uzs", Long.toString(p.priceUzs()));
        return details;
    }

    private Optional<Plan> findPlan(UUID id) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT * FROM app.subscription_plan WHERE id = ?",
                id).map(SubscriptionService::plan));
    }

    // ------------------------------------------------------------------------------------------------- overview

    /** Every organization with its subscription and usage (17.2, 17.9), and totals. */
    public Overview overview() {
        Instant now = now();
        List<Row> organizations = new ArrayList<>();
        UUID after = null;
        boolean truncated = false;
        while (true) {
            UUID cursor = after;
            List<Row> page = storage.inPlatform(Access.READ_ONLY,
                    s -> s.query("SELECT * FROM lookup.organization_list(?, ?)", cursor, 200));
            organizations.addAll(page);
            if (page.size() < 200) {
                break;
            }
            if (organizations.size() >= MAX_ORGANIZATIONS) {
                truncated = true;
                break;
            }
            after = page.get(page.size() - 1).getUuid("organization_id");
        }
        List<OverviewItem> items = new ArrayList<>();
        Map<String, Long> byState = new LinkedHashMap<>();
        STATES.forEach(state -> byState.put(state, 0L));
        long used = 0;
        long paid30 = 0;
        long paid365 = 0;
        long openCount = 0;
        long openAmount = 0;
        for (Row o : organizations) {
            OrganizationId organization = new OrganizationId(o.getUuid("organization_id"));
            long[] money = new long[4];
            Status status = storage.inOrganization(organization, Access.READ_ONLY, s -> {
                Row m = s.queryOne("""
                        SELECT coalesce(sum(amount_uzs) FILTER (WHERE state = 'paid' AND paid_at > ?), 0) AS paid30,
                               coalesce(sum(amount_uzs) FILTER (WHERE state = 'paid' AND paid_at > ?), 0) AS paid365,
                               count(*) FILTER (WHERE state = 'issued') AS open_count,
                               coalesce(sum(amount_uzs) FILTER (WHERE state = 'issued'), 0) AS open_amount
                          FROM app.invoice""", now.minus(Duration.ofDays(30)), now.minus(Duration.ofDays(365)))
                        .orElseThrow();
                money[0] = m.getLong("paid30");
                money[1] = m.getLong("paid365");
                money[2] = m.getLong("open_count");
                money[3] = m.getLong("open_amount");
                return status(s, now);
            });
            items.add(new OverviewItem(organization.value(), o.getString("display_name"), o.getString("sign_in_name"),
                    o.getString("state"), status, money[2], money[1]));
            byState.merge(status.state(), 1L, Long::sum);
            used += status.devicesUsed();
            paid30 += money[0];
            paid365 += money[1];
            openCount += money[2];
            openAmount += money[3];
        }
        return new Overview(items, byState, used, paid30, paid365, openCount, openAmount, truncated);
    }

    /** One organization's subscription, history, codes and invoices for the operator; empty for an unknown one. */
    public Optional<Detail> detail(UUID organizationId) {
        OrganizationId organization = new OrganizationId(organizationId);
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> detail(s, now));
    }

    private Optional<Detail> detail(StorageSession s, Instant now) {
        Optional<Row> o = s.queryOne("SELECT id, display_name, sign_in_name, state FROM app.organization");
        if (o.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Detail(o.get().getUuid("id"), o.get().getString("display_name"),
                o.get().getString("sign_in_name"), o.get().getString("state"), status(s, now), events(s), codes(s, now),
                invoices(s)));
    }

    /** The organization's own history (17.8). */
    public OwnHistory ownHistory(OrganizationId organization) {
        return storage.inOrganization(organization, Access.READ_ONLY, s -> new OwnHistory(events(s), invoices(s)));
    }

    private static List<Event> events(StorageSession s) {
        return s.query("SELECT * FROM app.subscription_event ORDER BY occurred_at DESC, id LIMIT 200").stream()
                .map(r -> new Event(r.getUuid("id"), r.getInstant("occurred_at"), r.getString("kind"),
                        r.getString("actor_name"), r.getString("plan_name"), r.getInteger("device_limit"),
                        r.getInstant("ends_at"), r.getLong("amount_uzs"), r.getString("note")))
                .toList();
    }

    private static List<Code> codes(StorageSession s, Instant now) {
        return s.query("SELECT * FROM app.activation_code ORDER BY created_at DESC, id LIMIT 100").stream()
                .map(r -> code(r, now)).toList();
    }

    private static Code code(Row r, Instant now) {
        String state = r.getString("state");
        if ("open".equals(state) && !r.getInstant("expires_at").isAfter(now)) {
            state = "expired";
        }
        return new Code(r.getUuid("id"), r.getString("plan_name"), r.getInteger("device_limit"),
                r.getInteger("period_days"), state, r.getInstant("created_at"), r.getString("created_by_name"),
                r.getInstant("expires_at"), r.getInstant("finished_at"), r.getString("finished_by_name"));
    }

    private static List<Invoice> invoices(StorageSession s) {
        return s.query("SELECT * FROM app.invoice ORDER BY issued_at DESC, id LIMIT 200").stream()
                .map(SubscriptionService::invoice).toList();
    }

    private static Invoice invoice(Row r) {
        return new Invoice(r.getUuid("id"), r.getString("number"), r.getInstant("issued_at"), r.getString("plan_name"),
                r.getInteger("device_limit"), r.getInteger("period_days"), r.getInteger("periods"),
                r.getLong("amount_uzs"), r.getString("state"), r.getString("issued_by_name"),
                r.getInstant("paid_at"), r.getString("payment_method"), r.getString("payment_reference"),
                r.getInstant("finished_at"), r.getString("finished_by_name"), r.getLong("revision"),
                r.getUuid("plan_id") == null);
    }

    // ------------------------------------------------------------------------------------------------- operator

    /** 17.2, 17.4: the operator applies a plan directly, for 1 to 5 periods. */
    public Change activate(UUID organizationId, UUID planId, Integer periods, String note, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        int count = periods(periods);
        String text = note(note);
        Optional<Plan> plan = findPlan(planId);
        if (plan.isEmpty()) {
            return new Change.NotFound("plan");
        }
        if (plan.get().archived()) {
            return new Change.PlanArchived();
        }
        Plan p = plan.get();
        return inOrganizationAsOperator(organizationId, actor, (s, now) -> {
            Instant ends = apply(s, p.id(), p.name(), p.deviceLimit(), p.periodDays() * count, now, "activated",
                    actor.operatorName(), null, text);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("plan", p.name());
            details.put("device_limit", Integer.toString(p.deviceLimit()));
            details.put("periods", Integer.toString(count));
            details.put("ends_at", ends.toString());
            return new Recorded("subscription.activated", "subscription", organizationId, p.name(), details, null);
        });
    }

    /** 17.4: a one-time activation code for this organization and plan. */
    public Change issueCode(UUID organizationId, UUID planId, Integer periods, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        int count = periods(periods);
        Optional<Plan> plan = findPlan(planId);
        if (plan.isEmpty()) {
            return new Change.NotFound("plan");
        }
        if (plan.get().archived()) {
            return new Change.PlanArchived();
        }
        Plan p = plan.get();
        String code = newCode();
        UUID id = UUID.randomUUID();
        return inOrganizationAsOperator(organizationId, actor, (s, now) -> {
            Instant expires = now.plus(Duration.ofDays(CODE_VALID_DAYS));
            s.update("""
                    INSERT INTO app.activation_code (organization_id, id, code_hash, plan_id, plan_name, device_limit,
                                                     period_days, state, created_at, created_by_name, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'open', ?, ?, ?)""", organizationOf(s), id, hash(code), p.id(),
                    p.name(), p.deviceLimit(), p.periodDays() * count, now, actor.operatorName(), expires);
            event(s, now, "code_issued", actor.operatorName(), p.name(), p.deviceLimit(), null, null, null);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("plan", p.name());
            details.put("period_days", Integer.toString(p.periodDays() * count));
            details.put("expires_at", expires.toString());
            return new Recorded("subscription.code_issued", "activation_code", id, p.name(), details, code);
        });
    }

    public Change cancelCode(UUID organizationId, UUID codeId, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        return inOrganizationAsOperator(organizationId, actor, (s, now) -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.activation_code WHERE id = ? FOR UPDATE", codeId);
            if (row.isEmpty()) {
                return new Refusal(new Change.NotFound("code"));
            }
            if (!"open".equals(row.get().getString("state"))) {
                return new Refusal(new Change.Conflict("code_not_open"));
            }
            s.update("UPDATE app.activation_code SET state = 'cancelled', finished_at = ?, finished_by_name = ?"
                    + " WHERE id = ?", now, actor.operatorName(), codeId);
            event(s, now, "code_cancelled", actor.operatorName(), row.get().getString("plan_name"), null, null, null,
                    null);
            return new Recorded("subscription.code_cancelled", "activation_code", codeId,
                    row.get().getString("plan_name"), new TreeMap<>(), null);
        });
    }

    /** 17.6: an invoice for a plan and 1 to 5 periods; the amount defaults to the plan's price times the periods. */
    public Change issueInvoice(UUID organizationId, UUID planId, Integer periods, Long amountUzs, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        int count = periods(periods);
        Optional<Plan> plan = findPlan(planId);
        if (plan.isEmpty()) {
            return new Change.NotFound("plan");
        }
        if (plan.get().archived()) {
            return new Change.PlanArchived();
        }
        Plan p = plan.get();
        long amount = amountUzs == null ? p.priceUzs() * count : amountUzs;
        if (amount < 0 || amount > 500_000_000_000L) {
            throw new InvalidInput("amountUzs");
        }
        UUID id = UUID.randomUUID();
        return inOrganizationAsOperator(organizationId, actor, (s, now) -> {
            String number = "CG-" + DAY.format(now) + "-" + random(NUMBER_ALPHABET, 6);
            s.update("""
                    INSERT INTO app.invoice (organization_id, id, number, issued_at, plan_id, plan_name, device_limit,
                                             period_days, periods, amount_uzs, state, issued_by_name, revision)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'issued', ?, 1)""", organizationOf(s), id, number, now,
                    p.id(), p.name(), p.deviceLimit(), p.periodDays(), count, amount, actor.operatorName());
            event(s, now, "invoice_issued", actor.operatorName(), p.name(), p.deviceLimit(), null, amount, number);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("number", number);
            details.put("plan", p.name());
            details.put("periods", Integer.toString(count));
            details.put("amount_uzs", Long.toString(amount));
            return new Recorded("subscription.invoice_issued", "invoice", id, number, details, null);
        });
    }

    /** 17.7 (manual, D-221): the invoice is paid; its plan is applied for its periods. */
    public Change recordPayment(UUID organizationId, UUID invoiceId, String method, String reference, long revision,
            OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        if (method == null || !PAYMENT_METHODS.contains(method)) {
            throw new InvalidInput("method");
        }
        String ref = reference == null || reference.isBlank() ? null : reference.strip();
        if (ref != null && (ref.length() > 100 || ref.chars().anyMatch(Character::isISOControl))) {
            throw new InvalidInput("reference");
        }
        return inOrganizationAsOperator(organizationId, actor, (s, now) -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.invoice WHERE id = ? FOR UPDATE", invoiceId);
            if (row.isEmpty()) {
                return new Refusal(new Change.NotFound("invoice"));
            }
            Invoice i = invoice(row.get());
            if (i.revision() != revision) {
                return new Refusal(new Change.Conflict("revision_conflict"));
            }
            if (!"issued".equals(i.state())) {
                return new Refusal(new Change.Conflict("invoice_not_open"));
            }
            s.update("""
                    UPDATE app.invoice SET state = 'paid', paid_at = ?, payment_method = ?, payment_reference = ?,
                           finished_at = ?, finished_by_name = ?, revision = revision + 1
                     WHERE id = ?""", now, method, ref, now, actor.operatorName(), invoiceId);
            UUID planId = row.get().getUuid("plan_id");
            Instant ends = apply(s, planId, i.planName(), i.deviceLimit(), i.periodDays() * i.periods(), now,
                    "invoice_paid", actor.operatorName(), i.amountUzs(), i.number());
            TreeMap<String, String> details = new TreeMap<>();
            details.put("number", i.number());
            details.put("amount_uzs", Long.toString(i.amountUzs()));
            details.put("method", method);
            details.put("ends_at", ends.toString());
            return new Recorded("subscription.invoice_paid", "invoice", invoiceId, i.number(), details, null);
        });
    }

    /** Online payment methods (map 17.7, D-245): set only by a provider's confirmed transaction. */
    public static final Set<String> ONLINE_METHODS = Set.of("payme", "click");

    /** Why an online payment cannot be applied to an invoice. */
    public enum OnlineRefusal {
        NOT_FOUND, NOT_OPEN, WRONG_AMOUNT
    }

    /**
     * 17.7 online (D-245): a provider confirmed the payment of an invoice. Runs in the caller's transaction, in the
     * invoice's organization context: locks the invoice, marks it paid with the provider as method and its
     * transaction as reference, applies the plan like a recorded payment (D-221) and records it as done by the
     * system. Empty when applied.
     */
    public Optional<OnlineRefusal> payOnline(StorageSession s, UUID invoiceId, String provider, String transaction,
            long amountUzs, Instant now) {
        if (!ONLINE_METHODS.contains(provider)) {
            throw new IllegalArgumentException("online payment: provider");
        }
        Optional<Row> row = s.queryOne("SELECT * FROM app.invoice WHERE id = ? FOR UPDATE", invoiceId);
        if (row.isEmpty()) {
            return Optional.of(OnlineRefusal.NOT_FOUND);
        }
        Invoice i = invoice(row.get());
        if (!"issued".equals(i.state())) {
            return Optional.of(OnlineRefusal.NOT_OPEN);
        }
        if (i.amountUzs() != amountUzs) {
            return Optional.of(OnlineRefusal.WRONG_AMOUNT);
        }
        String by = "payme".equals(provider) ? "Payme" : "Click";
        String reference = transaction.length() > 100 ? transaction.substring(0, 100) : transaction;
        s.update("""
                UPDATE app.invoice SET state = 'paid', paid_at = ?, payment_method = ?, payment_reference = ?,
                       finished_at = ?, finished_by_name = ?, revision = revision + 1
                 WHERE id = ?""", now, provider, reference, now, by, invoiceId);
        Instant ends = apply(s, row.get().getUuid("plan_id"), i.planName(), i.deviceLimit(),
                i.periodDays() * i.periods(), now, "invoice_paid", by, i.amountUzs(), i.number());
        TreeMap<String, String> details = new TreeMap<>();
        details.put("number", i.number());
        details.put("amount_uzs", Long.toString(i.amountUzs()));
        details.put("method", provider);
        details.put("transaction", reference);
        details.put("ends_at", ends.toString());
        audit.recordInOrganization(s, new AuditRecord(null, ActorKind.SYSTEM, null, by, null,
                "subscription.invoice_paid", AuditResult.SUCCESS, "invoice", invoiceId, i.number(), details));
        return Optional.empty();
    }

    public Change cancelInvoice(UUID organizationId, UUID invoiceId, long revision, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        return inOrganizationAsOperator(organizationId, actor, (s, now) -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.invoice WHERE id = ? FOR UPDATE", invoiceId);
            if (row.isEmpty()) {
                return new Refusal(new Change.NotFound("invoice"));
            }
            Invoice i = invoice(row.get());
            if (i.revision() != revision) {
                return new Refusal(new Change.Conflict("revision_conflict"));
            }
            if (!"issued".equals(i.state())) {
                return new Refusal(new Change.Conflict("invoice_not_open"));
            }
            s.update("UPDATE app.invoice SET state = 'cancelled', finished_at = ?, finished_by_name = ?,"
                    + " revision = revision + 1 WHERE id = ?", now, actor.operatorName(), invoiceId);
            event(s, now, "invoice_cancelled", actor.operatorName(), i.planName(), null, null, i.amountUzs(),
                    i.number());
            TreeMap<String, String> details = new TreeMap<>();
            details.put("number", i.number());
            return new Recorded("subscription.invoice_cancelled", "invoice", invoiceId, i.number(), details, null);
        });
    }

    // ------------------------------------------------------------------------------------------------- owner

    /**
     * 17.4: the organization's owner enters an activation code. One neutral refusal for an unknown, used, cancelled or
     * expired code.
     */
    public Redemption redeem(OrganizationId organization, String typed, UUID userId, String userName, String address,
            String requestId) {
        storageState.refuseOrdinaryChange();
        String normal = normalizeCode(typed);
        if (normal == null) {
            return new Redemption.Refused();
        }
        String hash = hash(normal);
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.activation_code WHERE code_hash = ? FOR UPDATE", hash);
            if (row.isEmpty() || !"open".equals(row.get().getString("state"))
                    || !row.get().getInstant("expires_at").isAfter(now)) {
                TreeMap<String, String> details = new TreeMap<>();
                details.put("reason", row.isEmpty() ? "unknown" : "not_open");
                audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, userId, userName, address,
                        "subscription.code_refused", AuditResult.REFUSED, "activation_code",
                        row.map(r -> r.getUuid("id")).orElse(null), null, details));
                return new Redemption.Refused();
            }
            Row c = row.get();
            UUID codeId = c.getUuid("id");
            s.update("UPDATE app.activation_code SET state = 'redeemed', finished_at = ?, finished_by_name = ?"
                    + " WHERE id = ?", now, userName, codeId);
            Instant ends = apply(s, c.getUuid("plan_id"), c.getString("plan_name"), c.getInteger("device_limit"),
                    c.getInteger("period_days"), now, "code_redeemed", userName, null, null);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("plan", c.getString("plan_name"));
            details.put("ends_at", ends.toString());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, userId, userName, address,
                    "subscription.code_redeemed", AuditResult.SUCCESS, "activation_code", codeId,
                    c.getString("plan_name"), details));
            return new Redemption.Done(status(s, now), c.getString("plan_name"));
        });
    }

    /** D-285: the price of an order now; computers and months are checked like an order. */
    public Quote quote(OrganizationId organization, Integer computers, Integer months) {
        int count = computers(computers);
        int length = months(months);
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> quote(s, count, length, now));
    }

    private Quote quote(StorageSession s, int computers, int months, Instant now) {
        long used = activeDevices.count(s);
        Optional<Row> row = s.queryOne("SELECT * FROM app.subscription");
        Instant ends = row.map(r -> r.getInstant("ends_at")).orElse(null);
        boolean ahead = ends != null && ends.isAfter(now);
        long added = 0;
        int addedDays = 0;
        if (ahead && !row.get().getBoolean("trial") && computers > row.get().getInteger("device_limit")) {
            addedDays = (int) Math.ceilDiv(Duration.between(now, ends).getSeconds(), 86_400L);
            long extra = computers - row.get().getInteger("device_limit");
            // The rest of the running period for the added computers, rounded up to whole 100 UZS.
            added = Math.ceilDiv(extra * addedDays * PRICE_PER_COMPUTER_MONTH_UZS, MONTH_DAYS * 100L) * 100L;
        }
        long monthsPart = (long) computers * months * PRICE_PER_COMPUTER_MONTH_UZS;
        Instant starts = ahead ? ends : now;
        return new Quote(computers, months, PRICE_PER_COMPUTER_MONTH_UZS, monthsPart, added, addedDays,
                monthsPart + added, Math.max(1, used), starts, starts.plus(Duration.ofDays((long) months * MONTH_DAYS)));
    }

    /**
     * D-285: the owner orders computers for months; the invoice (no plan, the quoted amount) is paid online and then
     * applies like any paid invoice. Allowed while the console is closed.
     */
    public Order order(OrganizationId organization, Integer computers, Integer months, UUID userId, String userName,
            String address, String requestId) {
        storageState.refuseOrdinaryChange();
        int count = computers(computers);
        int length = months(months);
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            // Serializes the orders of this organization (the open-invoice count).
            s.queryOne("SELECT 1 FROM app.subscription FOR UPDATE");
            Quote q = quote(s, count, length, now);
            if (count < q.minimumComputers()) {
                return new Order.BelowUsed(q.minimumComputers());
            }
            long open = s.queryOne("SELECT count(*) AS n FROM app.invoice WHERE plan_id IS NULL AND state = 'issued'")
                    .orElseThrow().getLong("n");
            if (open >= MAX_OPEN_ORDERS) {
                return new Order.TooManyOpen();
            }
            UUID id = UUID.randomUUID();
            String number = "CG-" + DAY.format(now) + "-" + random(NUMBER_ALPHABET, 6);
            s.update("""
                    INSERT INTO app.invoice (organization_id, id, number, issued_at, plan_id, plan_name, device_limit,
                                             period_days, periods, amount_uzs, state, issued_by_name, revision)
                    VALUES (?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, 'issued', ?, 1)""", organizationOf(s), id, number, now,
                    PER_COMPUTER_NAME, count, MONTH_DAYS, length, q.amountUzs(), shortName(userName));
            event(s, now, "invoice_issued", userName, PER_COMPUTER_NAME, count, null, q.amountUzs(), number);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("number", number);
            details.put("computers", Integer.toString(count));
            details.put("months", Integer.toString(length));
            details.put("amount_uzs", Long.toString(q.amountUzs()));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, userId, userName, address,
                    "subscription.invoice_issued", AuditResult.SUCCESS, "invoice", id, number, details));
            return new Order.Done(invoice(s.queryOne("SELECT * FROM app.invoice WHERE id = ?", id).orElseThrow()));
        });
    }

    /** D-285: the owner cancels an open per-computer invoice of the organization (an operator's invoice stays). */
    public Change cancelOrder(OrganizationId organization, UUID invoiceId, UUID userId, String userName, String address,
            String requestId) {
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.invoice WHERE id = ? AND plan_id IS NULL FOR UPDATE",
                    invoiceId);
            if (row.isEmpty()) {
                return new Change.NotFound("invoice");
            }
            Invoice i = invoice(row.get());
            if (!"issued".equals(i.state())) {
                return new Change.Conflict("invoice_not_open");
            }
            s.update("""
                    UPDATE app.invoice SET state = 'cancelled', finished_at = ?, finished_by_name = ?,
                           revision = revision + 1 WHERE id = ?""", now, shortName(userName), invoiceId);
            event(s, now, "invoice_cancelled", userName, i.planName(), i.deviceLimit(), null, i.amountUzs(),
                    i.number());
            TreeMap<String, String> details = new TreeMap<>();
            details.put("number", i.number());
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, userId, userName, address,
                    "subscription.invoice_cancelled", AuditResult.SUCCESS, "invoice", invoiceId, i.number(), details));
            return new Change.Done(null);
        });
    }

    private static int computers(Integer computers) {
        if (computers == null || computers < 1 || computers > MAX_COMPUTERS) {
            throw new InvalidInput("computers");
        }
        return computers;
    }

    private static int months(Integer months) {
        if (months == null || months < 1 || months > MAX_MONTHS) {
            throw new InvalidInput("months");
        }
        return months;
    }

    // ------------------------------------------------------------------------------------------------- helpers

    /** What an operator step recorded; {@code code} is the new activation code, if one was issued. */
    private record Recorded(String action, String targetKind, UUID targetId, String targetName,
            TreeMap<String, String> details, String code) implements Step {
    }

    private record Refusal(Change change) implements Step {
    }

    private sealed interface Step permits Recorded, Refusal {
    }

    @FunctionalInterface
    private interface OperatorWork {
        Step run(StorageSession s, Instant now);
    }

    /**
     * Runs an operator step in the organization's context; a recorded step goes into the organization's audit log
     * and the platform log, and the answer is the organization's detail after it.
     */
    private Change inOrganizationAsOperator(UUID organizationId, OperatorActor actor, OperatorWork work) {
        OrganizationId organization = new OrganizationId(organizationId);
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (s.queryOne("SELECT id FROM app.organization FOR UPDATE").isEmpty()) {
                return new Change.NotFound("organization");
            }
            Step step = work.run(s, now);
            if (step instanceof Refusal refusal) {
                return refusal.change();
            }
            Recorded r = (Recorded) step;
            Detail detail = detail(s, now).orElseThrow();
            audit.recordInOrganization(s, operatorRecord(actor, r.action(), r.targetKind(), r.targetId(),
                    r.targetName(), r.details()));
            s.changeToPlatform();
            TreeMap<String, String> platform = new TreeMap<>(r.details());
            platform.put("organization_id", organizationId.toString());
            audit.recordInPlatform(s, operatorRecord(actor, r.action(), r.targetKind(), r.targetId(), r.targetName(),
                    platform));
            if (r.code() != null) {
                Code issued = detail.codes().stream().filter(c -> c.id().equals(r.targetId())).findFirst()
                        .orElseThrow();
                return new Change.CodeIssued(r.code(), issued, detail);
            }
            return new Change.Done(detail);
        });
    }

    /**
     * Applies a plan for {@code days} (D-219): the same plan before its end extends from the end, otherwise the new
     * period starts now. Writes the subscription and one event; answers the new end.
     */
    private static Instant apply(StorageSession s, UUID planId, String planName, int deviceLimit, int days,
            Instant now, String kind, String actorName, Long amount, String note) {
        Optional<Row> row = s.queryOne("SELECT * FROM app.subscription FOR UPDATE");
        boolean ahead = row.isPresent() && row.get().getInstant("ends_at").isAfter(now);
        // D-219: the same plan extends from the end. D-285: a per-computer period extends from any end still ahead,
        // a trial's included, so a payment before the end loses no day.
        boolean extend = ahead && (planId == null || !row.get().getBoolean("trial")
                && planId.equals(row.get().getUuid("plan_id")));
        Instant starts = extend ? row.get().getInstant("starts_at") : now;
        Instant ends = (extend ? row.get().getInstant("ends_at") : now).plus(Duration.ofDays(days));
        if (row.isPresent()) {
            s.update("""
                    UPDATE app.subscription SET plan_id = ?, plan_name = ?, trial = false, device_limit = ?,
                           starts_at = ?, ends_at = ?, changed_at = ?, revision = revision + 1""",
                    planId, planName, deviceLimit, starts, ends, now);
        } else {
            s.update("""
                    INSERT INTO app.subscription (organization_id, plan_id, plan_name, trial, device_limit, starts_at,
                                                  ends_at, changed_at, revision)
                    VALUES (?, ?, ?, false, ?, ?, ?, ?, 1)""", organizationOf(s), planId, planName, deviceLimit, starts,
                    ends, now);
        }
        event(s, now, kind, actorName, planName, deviceLimit, ends, amount, note);
        return ends;
    }

    private static void event(StorageSession s, Instant now, String kind, String actorName, String planName,
            Integer deviceLimit, Instant endsAt, Long amount, String note) {
        s.update("""
                INSERT INTO app.subscription_event (organization_id, id, occurred_at, kind, actor_name, plan_name,
                                                    device_limit, ends_at, amount_uzs, note)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", organizationOf(s), UUID.randomUUID(), now, kind,
                shortName(actorName), planName, deviceLimit, endsAt, amount, note);
    }

    private static OrganizationId organizationOf(StorageSession s) {
        return s.organization().orElseThrow(() -> new IllegalStateException("subscription: no organization context"));
    }

    private static AuditRecord operatorRecord(OperatorActor actor, String action, String targetKind, UUID targetId,
            String targetName, TreeMap<String, String> details) {
        return new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(), actor.operatorName(),
                actor.networkAddress(), action, AuditResult.SUCCESS, targetKind, targetId, targetName, details);
    }

    private static int periods(Integer periods) {
        int count = periods == null ? 1 : periods;
        if (count < 1 || count > MAX_PERIODS) {
            throw new InvalidInput("periods");
        }
        return count;
    }

    private static String note(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String t = note.strip();
        if (t.length() > 500 || t.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n')) {
            throw new InvalidInput("note");
        }
        return t;
    }

    private static String shortName(String name) {
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static Plan plan(Row r) {
        return new Plan(r.getUuid("id"), r.getString("name"), r.getInteger("device_limit"),
                r.getInteger("period_days"), r.getLong("price_uzs"), r.getBoolean("archived"),
                r.getInstant("changed_at"), r.getString("changed_by_name"), r.getLong("revision"));
    }

    /** A new code: 16 characters of a 32-letter alphabet without look-alikes (80 bits), in groups of four. */
    static String newCode() {
        String raw = random(CODE_ALPHABET, 16);
        return raw.substring(0, 4) + "-" + raw.substring(4, 8) + "-" + raw.substring(8, 12) + "-" + raw.substring(12);
    }

    /** The 16 characters of a typed code (case, spaces and dashes ignored), or null if it cannot be a code. */
    static String normalizeCode(String typed) {
        if (typed == null || typed.length() > 64) {
            return null;
        }
        String t = typed.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "");
        if (t.length() != 16 || t.chars().anyMatch(c -> CODE_ALPHABET.indexOf(c) < 0)) {
            return null;
        }
        return t.substring(0, 4) + "-" + t.substring(4, 8) + "-" + t.substring(8, 12) + "-" + t.substring(12);
    }

    static String hash(String code) {
        String normal = normalizeCode(code);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(Objects.requireNonNull(normal, "code").getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String random(String alphabet, int length) {
        StringBuilder b = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            b.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        }
        return b.toString();
    }
}
