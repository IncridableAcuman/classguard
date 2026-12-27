package uz.classguard.organization.internal;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.PaymentAccounts;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Online payment of issued invoices (map 17.7, D-245): Payme Business (Merchant API) and CLICK (SHOP-API). The
 * organization's owner gets a link to the provider's page; card data stays with the provider. The provider then
 * calls the server, which keeps each transaction in {@code app.payment_transaction} and, when the provider confirms,
 * marks the invoice paid and applies its plan with {@link SubscriptionService#payOnline} in one transaction.
 *
 * <ul>
 * <li>An invoice is found by its number: Payme's account field {@code invoice}, CLICK's {@code merchant_trans_id}.</li>
 * <li>The amount must be the invoice's exactly (Payme in tiyin, CLICK in sum).</li>
 * <li>At most one transaction of an invoice is waiting or done at a time.</li>
 * <li>A repeated call gets the first answer; a Payme transaction not performed within 12 hours is cancelled (reason
 * 4).</li>
 * <li>A performed transaction cannot be cancelled here (Payme -31007): the plan has been applied; a refund goes
 * through the operator.</li>
 * </ul>
 */
@Service
public class OnlinePayments {

    private static final Logger LOG = LoggerFactory.getLogger(OnlinePayments.class);

    /** Payme cancels a transaction that waits longer (Merchant API: 43 200 000 ms). */
    static final Duration PAYME_TIMEOUT = Duration.ofHours(12);
    private static final Pattern NUMBER = Pattern.compile("CG-[0-9]{8}-[0-9A-Z]{6}");
    private static final Pattern PAYME_ID = Pattern.compile("[0-9A-Za-z]{1,64}");
    private static final Pattern CLICK_ID = Pattern.compile("[0-9]{1,20}");

    private final Storage storage;
    private final SubscriptionService subscriptions;
    private final PaymentAccounts accounts;
    private final Clock clock;

    @Autowired
    OnlinePayments(Storage storage, SubscriptionService subscriptions, PaymentAccounts accounts) {
        this(storage, subscriptions, accounts, Clock.systemUTC());
    }

    public OnlinePayments(Storage storage, SubscriptionService subscriptions, PaymentAccounts accounts, Clock clock) {
        this.storage = storage;
        this.subscriptions = subscriptions;
        this.accounts = accounts;
        this.clock = clock;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    // ------------------------------------------------------------------------------------------------ owner

    /** The providers an owner may pay with: those configured. */
    public List<String> providers() {
        List<String> out = new ArrayList<>();
        accounts.payme().ifPresent(p -> out.add("payme"));
        accounts.click().ifPresent(c -> out.add("click"));
        return out;
    }

    public sealed interface Link {
        record Ready(String url) implements Link {
        }

        record NotFound() implements Link {
        }

        /** The invoice is not open, or its amount is zero. */
        record NotPayable() implements Link {
        }

        record ProviderOff() implements Link {
        }
    }

    /** The address of the provider's payment page for an issued invoice of the organization. */
    public Link link(OrganizationId organization, UUID invoiceId, String provider, String language) {
        if (!providers().contains(provider)) {
            return new Link.ProviderOff();
        }
        Optional<Row> row = storage.inOrganization(organization, Access.READ_ONLY,
                s -> s.queryOne("SELECT number, state, amount_uzs FROM app.invoice WHERE id = ?", invoiceId));
        if (row.isEmpty()) {
            return new Link.NotFound();
        }
        String number = row.get().getString("number");
        long amount = row.get().getLong("amount_uzs");
        if (!"issued".equals(row.get().getString("state")) || amount <= 0) {
            return new Link.NotPayable();
        }
        String lang = List.of("uz", "ru", "en").contains(language) ? language : "uz";
        Optional<String> back = accounts.returnUrl();
        if ("payme".equals(provider)) {
            PaymentAccounts.Payme p = accounts.payme().orElseThrow();
            StringBuilder params = new StringBuilder("m=").append(p.merchantId()).append(";ac.invoice=").append(number)
                    .append(";a=").append(amount * 100).append(";l=").append(lang);
            back.ifPresent(url -> params.append(";c=").append(url));
            return new Link.Ready(p.checkoutUrl() + "/" + Base64.getEncoder().encodeToString(
                    params.toString().getBytes(StandardCharsets.UTF_8)));
        }
        PaymentAccounts.Click c = accounts.click().orElseThrow();
        StringBuilder url = new StringBuilder("https://my.click.uz/services/pay?service_id=").append(c.serviceId())
                .append("&merchant_id=").append(c.merchantId()).append("&amount=").append(amount)
                .append("&transaction_param=").append(number);
        back.ifPresent(b -> url.append("&return_url=").append(URLEncoder.encode(b, StandardCharsets.UTF_8)));
        return new Link.Ready(url.toString());
    }

    // ------------------------------------------------------------------------------------------- Payme

    /** One Payme Merchant API error. */
    private record PaymeError(int code, String ru, String uz, String en, String data) {
    }

    private static final PaymeError NO_RIGHTS = new PaymeError(-32504, "Недостаточно привилегий для выполнения метода",
            "Usulni bajarish uchun huquq yetarli emas", "Insufficient privileges to perform the method", null);
    private static final PaymeError BAD_REQUEST = new PaymeError(-32600, "Неверный запрос", "Noto'g'ri so'rov",
            "Invalid request", null);
    private static final PaymeError SYSTEM = new PaymeError(-32400, "Системная ошибка", "Tizim xatosi",
            "System error", null);
    private static final PaymeError WRONG_AMOUNT = new PaymeError(-31001, "Неверная сумма", "Noto'g'ri summa",
            "Incorrect amount", null);
    private static final PaymeError NOT_FOUND = new PaymeError(-31003, "Транзакция не найдена",
            "Tranzaksiya topilmadi", "Transaction not found", null);
    private static final PaymeError CANNOT_CANCEL = new PaymeError(-31007,
            "Счёт уже оплачен, отмена невозможна", "Hisob to'langan, bekor qilib bo'lmaydi",
            "The invoice is paid; the transaction cannot be cancelled", null);
    private static final PaymeError CANNOT_PERFORM = new PaymeError(-31008, "Невозможно выполнить операцию",
            "Amalni bajarib bo'lmaydi", "The operation cannot be performed", null);
    private static final PaymeError NO_INVOICE = new PaymeError(-31050, "Счёт не найден", "Hisob topilmadi",
            "Invoice not found", "invoice");
    private static final PaymeError INVOICE_CLOSED = new PaymeError(-31051, "Счёт уже оплачен или отменён",
            "Hisob allaqachon to'langan yoki bekor qilingan", "The invoice is already paid or cancelled", "invoice");
    private static final PaymeError INVOICE_BUSY = new PaymeError(-31052, "Счёт ожидает оплаты в другой транзакции",
            "Hisob boshqa tranzaksiyada to'lovni kutmoqda", "The invoice is being paid in another transaction",
            "invoice");

    /** A JSON-RPC answer: the result or the error, and the request's id. */
    private static Map<String, Object> result(Object id, Map<String, Object> result) {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("result", result);
        answer.put("id", id);
        return answer;
    }

    private static Map<String, Object> error(Object id, PaymeError e) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("ru", e.ru());
        message.put("uz", e.uz());
        message.put("en", e.en());
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", e.code());
        error.put("message", message);
        if (e.data() != null) {
            error.put("data", e.data());
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("error", error);
        answer.put("id", id);
        return answer;
    }

    /** A JSON-RPC error about the request itself (parse error, wrong method). */
    public static Map<String, Object> paymeRequestError(int code, String data) {
        PaymeError e = code == -32700
                ? new PaymeError(-32700, "Ошибка разбора JSON", "JSON tahlil xatosi", "JSON parse error", null)
                : code == -32601
                        ? new PaymeError(-32601, "Метод не найден", "Usul topilmadi", "Method not found", data)
                        : code == -32300
                                ? new PaymeError(-32300, "Метод запроса не POST", "So'rov usuli POST emas",
                                        "The request method is not POST", null)
                                : BAD_REQUEST;
        return error(null, e);
    }

    /** Whether Payme is configured; the route answers 404 otherwise. */
    public boolean paymeOn() {
        return accounts.payme().isPresent();
    }

    /** Answers one Payme Merchant API call (always with HTTP 200). */
    public Map<String, Object> payme(String authorization, JsonNode request) {
        Object id = request.path("id").isNumber() ? request.path("id").longValue() : null;
        if (accounts.payme().isEmpty() || !accounts.payme().get().authorized(authorization)) {
            return error(id, NO_RIGHTS);
        }
        if (!request.path("method").isString() || !request.path("params").isObject()) {
            return error(id, BAD_REQUEST);
        }
        String method = request.path("method").asString();
        JsonNode params = request.path("params");
        try {
            return switch (method) {
                case "CheckPerformTransaction" -> checkPerform(id, params);
                case "CreateTransaction" -> create(id, params);
                case "PerformTransaction" -> perform(id, params);
                case "CancelTransaction" -> cancel(id, params);
                case "CheckTransaction" -> check(id, params);
                case "GetStatement" -> statement(id, params);
                default -> error(id, new PaymeError(-32601, "Метод не найден", "Usul topilmadi", "Method not found",
                        method));
            };
        } catch (BadParams e) {
            return error(id, BAD_REQUEST);
        } catch (RuntimeException e) {
            LOG.warn("payme: {} failed", method, e);
            return error(id, SYSTEM);
        }
    }

    private static final class BadParams extends RuntimeException {
        private static final long serialVersionUID = 1L;

        BadParams() {
            super(null, null, false, false);
        }
    }

    private static long amount(JsonNode params) {
        JsonNode a = params.path("amount");
        if (!a.isIntegralNumber() || a.longValue() <= 0) {
            throw new BadParams();
        }
        return a.longValue();
    }

    private static String paymeId(JsonNode params) {
        JsonNode i = params.path("id");
        if (!i.isString() || !PAYME_ID.matcher(i.asString()).matches()) {
            throw new BadParams();
        }
        return i.asString();
    }

    private static String invoiceNumber(JsonNode params) {
        JsonNode account = params.path("account");
        if (!account.isObject()) {
            throw new BadParams();
        }
        JsonNode n = account.path("invoice");
        return n.isString() ? n.asString().strip() : n.isNumber() ? n.asString() : "";
    }

    /** An issued invoice found by its number (lookup.invoice), with its open transaction if any. */
    private record Target(UUID organizationId, UUID invoiceId, String state, long amountUzs, Integer openState) {
    }

    private Optional<Target> target(StorageSession s, String number) {
        if (!NUMBER.matcher(number).matches()) {
            return Optional.empty();
        }
        return s.queryOne("SELECT * FROM lookup.invoice(?)", number).map(r -> {
            Optional<Row> open = s.queryOne("SELECT state FROM app.payment_transaction WHERE invoice_id = ?"
                    + " AND state IN (1, 2)", r.getUuid("invoice_id"));
            return new Target(r.getUuid("organization_id"), r.getUuid("invoice_id"), r.getString("state"),
                    r.getLong("amount_uzs"), open.map(o -> o.getInteger("state")).orElse(null));
        });
    }

    /** The checks of CheckPerformTransaction and a new CreateTransaction; empty when the payment may go on. */
    private static Optional<PaymeError> refusal(Optional<Target> t, long amount) {
        if (t.isEmpty()) {
            return Optional.of(NO_INVOICE);
        }
        if (!"issued".equals(t.get().state()) || Integer.valueOf(2).equals(t.get().openState())) {
            return Optional.of(INVOICE_CLOSED);
        }
        if (t.get().amountUzs() <= 0 || amount != t.get().amountUzs() * 100) {
            return Optional.of(WRONG_AMOUNT);
        }
        if (t.get().openState() != null) {
            return Optional.of(INVOICE_BUSY);
        }
        return Optional.empty();
    }

    private Map<String, Object> checkPerform(Object id, JsonNode params) {
        long amount = amount(params);
        String number = invoiceNumber(params);
        Optional<PaymeError> refused = storage.inPlatform(Access.READ_ONLY, s -> refusal(target(s, number), amount));
        if (refused.isPresent()) {
            return error(id, refused.get());
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("allow", true);
        return result(id, r);
    }

    private Map<String, Object> created(Object id, Row t) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("create_time", t.getInstant("created_at").toEpochMilli());
        r.put("transaction", Long.toString(t.getLong("prepare_id")));
        r.put("state", t.getInteger("state"));
        return result(id, r);
    }

    private Map<String, Object> create(Object id, JsonNode params) {
        String paymeId = paymeId(params);
        long amount = amount(params);
        String number = invoiceNumber(params);
        JsonNode time = params.path("time");
        if (!time.isIntegralNumber()) {
            throw new BadParams();
        }
        Instant now = now();
        Object answer = storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> existing = transaction(s, "payme", paymeId, true);
            if (existing.isPresent()) {
                Row t = existing.get();
                if (t.getInteger("state") != 1) {
                    return CANNOT_PERFORM;
                }
                if (expired(t, now)) {
                    cancelRow(s, "payme", paymeId, now, 4);
                    return CANNOT_PERFORM;
                }
                return t;
            }
            Optional<Target> target = target(s, number);
            Optional<PaymeError> refused = refusal(target, amount);
            if (refused.isPresent()) {
                return refused.get();
            }
            Target t = target.get();
            s.update("""
                    INSERT INTO app.payment_transaction (provider, provider_id, organization_id, invoice_id,
                                                         invoice_number, amount_tiyin, state, provider_time, created_at)
                    VALUES ('payme', ?, ?, ?, ?, ?, 1, ?, ?)""", paymeId, t.organizationId(), t.invoiceId(), number,
                    amount, Instant.ofEpochMilli(time.longValue()), now);
            return transaction(s, "payme", paymeId, false).orElseThrow();
        });
        return answer instanceof Row t ? created(id, t) : error(id, (PaymeError) answer);
    }

    private Map<String, Object> perform(Object id, JsonNode params) {
        String paymeId = paymeId(params);
        Instant now = now();
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY, s -> transaction(s, "payme", paymeId, false));
        if (found.isEmpty()) {
            return error(id, NOT_FOUND);
        }
        Row t = found.get();
        int state = t.getInteger("state");
        if (state == 1 && expired(t, now)) {
            storage.inPlatform(Access.READ_WRITE, s -> cancelRow(s, "payme", paymeId, now, 4));
            return error(id, CANNOT_PERFORM);
        }
        if (state == 1) {
            if (!pay(t, "payme", paymeId, now)) {
                return error(id, CANNOT_PERFORM);
            }
            t = storage.inPlatform(Access.READ_ONLY, s -> transaction(s, "payme", paymeId, false)).orElseThrow();
            state = t.getInteger("state");
        }
        if (state != 2) {
            return error(id, CANNOT_PERFORM);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("transaction", Long.toString(t.getLong("prepare_id")));
        r.put("perform_time", t.getInstant("performed_at").toEpochMilli());
        r.put("state", 2);
        return result(id, r);
    }

    private Map<String, Object> cancel(Object id, JsonNode params) {
        String paymeId = paymeId(params);
        JsonNode reasonNode = params.path("reason");
        if (!reasonNode.isIntegralNumber()) {
            throw new BadParams();
        }
        int reason = (int) Math.max(-99, Math.min(99, reasonNode.longValue()));
        Instant now = now();
        Object answer = storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> found = transaction(s, "payme", paymeId, true);
            if (found.isEmpty()) {
                return NOT_FOUND;
            }
            int state = found.get().getInteger("state");
            if (state == 2) {
                return CANNOT_CANCEL;
            }
            if (state == 1) {
                cancelRow(s, "payme", paymeId, now, reason);
            }
            return transaction(s, "payme", paymeId, false).orElseThrow();
        });
        if (answer instanceof PaymeError e) {
            return error(id, e);
        }
        Row t = (Row) answer;
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("transaction", Long.toString(t.getLong("prepare_id")));
        r.put("cancel_time", t.getInstant("cancelled_at").toEpochMilli());
        r.put("state", t.getInteger("state"));
        return result(id, r);
    }

    private Map<String, Object> check(Object id, JsonNode params) {
        String paymeId = paymeId(params);
        Optional<Row> found = storage.inPlatform(Access.READ_ONLY, s -> transaction(s, "payme", paymeId, false));
        if (found.isEmpty()) {
            return error(id, NOT_FOUND);
        }
        return result(id, paymeView(found.get(), false));
    }

    private Map<String, Object> statement(Object id, JsonNode params) {
        JsonNode from = params.path("from");
        JsonNode to = params.path("to");
        if (!from.isIntegralNumber() || !to.isIntegralNumber()) {
            throw new BadParams();
        }
        List<Row> rows = storage.inPlatform(Access.READ_ONLY, s -> s.query("""
                SELECT * FROM app.payment_transaction
                 WHERE provider = 'payme' AND provider_time >= ? AND provider_time <= ?
                 ORDER BY created_at, prepare_id""", Instant.ofEpochMilli(from.longValue()),
                Instant.ofEpochMilli(to.longValue())));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("transactions", rows.stream().map(t -> paymeView(t, true)).toList());
        return result(id, r);
    }

    /** CheckTransaction's fields; GetStatement adds the call's id, time, amount and account. */
    private static Map<String, Object> paymeView(Row t, boolean statement) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (statement) {
            r.put("id", t.getString("provider_id"));
            r.put("time", t.getInstant("provider_time").toEpochMilli());
            r.put("amount", t.getLong("amount_tiyin"));
            r.put("account", Map.of("invoice", t.getString("invoice_number")));
        }
        r.put("create_time", t.getInstant("created_at").toEpochMilli());
        r.put("perform_time", t.getInstant("performed_at") == null ? 0 : t.getInstant("performed_at").toEpochMilli());
        r.put("cancel_time", t.getInstant("cancelled_at") == null ? 0 : t.getInstant("cancelled_at").toEpochMilli());
        r.put("transaction", Long.toString(t.getLong("prepare_id")));
        r.put("state", t.getInteger("state"));
        r.put("reason", t.getInteger("reason"));
        return r;
    }

    private static boolean expired(Row t, Instant now) {
        return t.getInstant("created_at").plus(PAYME_TIMEOUT).isBefore(now);
    }

    // -------------------------------------------------------------------------------------------- CLICK

    private static final List<String> CLICK_FIELDS = List.of("click_trans_id", "service_id", "click_paydoc_id",
            "merchant_trans_id", "amount", "action", "error", "sign_time", "sign_string");

    /** Whether CLICK is configured; the routes answer 404 otherwise. */
    public boolean clickOn() {
        return accounts.click().isPresent();
    }

    private static Map<String, Object> click(Map<String, String> p, int error, String note, String idField,
            Long id) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("click_trans_id", p.get("click_trans_id") != null && CLICK_ID.matcher(p.get("click_trans_id")).matches()
                ? Long.parseLong(p.get("click_trans_id")) : null);
        r.put("merchant_trans_id", p.get("merchant_trans_id"));
        if (idField != null) {
            r.put(idField, id);
        }
        r.put("error", error);
        r.put("error_note", note);
        return r;
    }

    /** CLICK's checks common to Prepare and Complete; an error answer, or empty. */
    private Optional<Map<String, Object>> clickRefusal(Map<String, String> p, String action, boolean complete) {
        for (String field : CLICK_FIELDS) {
            if (p.get(field) == null) {
                return Optional.of(click(p, -8, "Error in request from click", null, null));
            }
        }
        if (complete && p.get("merchant_prepare_id") == null) {
            return Optional.of(click(p, -8, "Error in request from click", null, null));
        }
        PaymentAccounts.Click c = accounts.click().orElseThrow();
        if (!c.signed(p.get("click_trans_id"), p.get("service_id"), p.get("merchant_trans_id"),
                complete ? p.get("merchant_prepare_id") : "", p.get("amount"), p.get("action"), p.get("sign_time"),
                p.get("sign_string"))) {
            return Optional.of(click(p, -1, "SIGN CHECK FAILED!", null, null));
        }
        if (!c.serviceId().equals(p.get("service_id")) || !CLICK_ID.matcher(p.get("click_trans_id")).matches()) {
            return Optional.of(click(p, -8, "Error in request from click", null, null));
        }
        if (!action.equals(p.get("action"))) {
            return Optional.of(click(p, -3, "Action not found", null, null));
        }
        return Optional.empty();
    }

    private static Optional<Long> sum(String amount) {
        try {
            BigDecimal a = new BigDecimal(amount.strip());
            return a.signum() > 0 && a.stripTrailingZeros().scale() <= 0 ? Optional.of(a.longValueExact())
                    : Optional.empty();
        } catch (NumberFormatException | ArithmeticException e) {
            return Optional.empty();
        }
    }

    /** CLICK Prepare (action 0): the invoice is checked and a transaction is kept waiting. */
    public Map<String, Object> clickPrepare(Map<String, String> p) {
        try {
            Optional<Map<String, Object>> refused = clickRefusal(p, "0", false);
            if (refused.isPresent()) {
                return refused.get();
            }
            String transId = p.get("click_trans_id");
            String number = p.get("merchant_trans_id").strip();
            Instant now = now();
            return storage.inPlatform(Access.READ_WRITE, s -> {
                Optional<Row> existing = transaction(s, "click", transId, true);
                if (existing.isPresent()) {
                    int state = existing.get().getInteger("state");
                    return state == 1 ? click(p, 0, "Success", "merchant_prepare_id", existing.get().getLong("prepare_id"))
                            : state == 2 ? click(p, -4, "Already paid", null, null)
                            : click(p, -9, "Transaction cancelled", null, null);
                }
                Optional<Target> target = target(s, number);
                if (target.isEmpty()) {
                    return click(p, -5, "Invoice does not exist", null, null);
                }
                Target t = target.get();
                Optional<Long> amount = sum(p.get("amount"));
                if (amount.isEmpty() || t.amountUzs() <= 0 || amount.get() != t.amountUzs()) {
                    return click(p, -2, "Incorrect parameter amount", null, null);
                }
                if ("paid".equals(t.state()) || Integer.valueOf(2).equals(t.openState())) {
                    return click(p, -4, "Already paid", null, null);
                }
                if (!"issued".equals(t.state())) {
                    return click(p, -9, "Transaction cancelled", null, null);
                }
                if (t.openState() != null) {
                    return click(p, -8, "The invoice is being paid in another transaction", null, null);
                }
                s.update("""
                        INSERT INTO app.payment_transaction (provider, provider_id, organization_id, invoice_id,
                                                             invoice_number, amount_tiyin, state, provider_time,
                                                             created_at)
                        VALUES ('click', ?, ?, ?, ?, ?, 1, ?, ?)""", transId, t.organizationId(), t.invoiceId(), number,
                        amount.get() * 100, now, now);
                Row row = transaction(s, "click", transId, false).orElseThrow();
                return click(p, 0, "Success", "merchant_prepare_id", row.getLong("prepare_id"));
            });
        } catch (RuntimeException e) {
            LOG.warn("click: prepare failed", e);
            return click(p, -7, "Failed to update the invoice", null, null);
        }
    }

    /** CLICK Complete (action 1): a successful payment pays the invoice; a failed one cancels the transaction. */
    public Map<String, Object> clickComplete(Map<String, String> p) {
        try {
            Optional<Map<String, Object>> refused = clickRefusal(p, "1", true);
            if (refused.isPresent()) {
                return refused.get();
            }
            String transId = p.get("click_trans_id");
            Instant now = now();
            Optional<Row> found = storage.inPlatform(Access.READ_ONLY, s -> transaction(s, "click", transId, false));
            if (found.isEmpty() || !Long.toString(found.get().getLong("prepare_id")).equals(p.get("merchant_prepare_id"))
                    || !found.get().getString("invoice_number").equals(p.get("merchant_trans_id").strip())) {
                return click(p, -6, "Transaction does not exist", null, null);
            }
            Row t = found.get();
            long prepareId = t.getLong("prepare_id");
            int state = t.getInteger("state");
            int clickError;
            try {
                clickError = Integer.parseInt(p.get("error").strip());
            } catch (NumberFormatException e) {
                return click(p, -8, "Error in request from click", null, null);
            }
            if (state == 2) {
                return click(p, 0, "Success", "merchant_confirm_id", prepareId);
            }
            if (state < 0) {
                return click(p, -9, "Transaction cancelled", null, null);
            }
            if (clickError < 0) {
                int reason = Math.max(-99, clickError);
                storage.inPlatform(Access.READ_WRITE, s -> cancelRow(s, "click", transId, now, reason));
                return click(p, -9, "Transaction cancelled", null, null);
            }
            Optional<Long> amount = sum(p.get("amount"));
            if (amount.isEmpty() || amount.get() * 100 != t.getLong("amount_tiyin")) {
                return click(p, -2, "Incorrect parameter amount", null, null);
            }
            if (pay(t, "click", transId, now)) {
                return click(p, 0, "Success", "merchant_confirm_id", prepareId);
            }
            // The invoice was paid, cancelled or changed meanwhile: the payment is refused and the transaction ends.
            storage.inPlatform(Access.READ_WRITE, s -> cancelRow(s, "click", transId, now, -9));
            String invoiceState = storage.inOrganization(new OrganizationId(t.getUuid("organization_id")),
                    Access.READ_ONLY, s -> s.queryOne("SELECT state FROM app.invoice WHERE id = ?",
                            t.getUuid("invoice_id")).map(r -> r.getString("state")).orElse("missing"));
            return "paid".equals(invoiceState) ? click(p, -4, "Already paid", null, null)
                    : click(p, -9, "Transaction cancelled", null, null);
        } catch (RuntimeException e) {
            LOG.warn("click: complete failed", e);
            return click(p, -7, "Failed to update the invoice", null, null);
        }
    }

    // ------------------------------------------------------------------------------------------- common

    private static Optional<Row> transaction(StorageSession s, String provider, String id, boolean lock) {
        return s.queryOne("SELECT * FROM app.payment_transaction WHERE provider = ? AND provider_id = ?"
                + (lock ? " FOR UPDATE" : ""), provider, id);
    }

    private static Object cancelRow(StorageSession s, String provider, String id, Instant now, int reason) {
        s.update("UPDATE app.payment_transaction SET state = -1, cancelled_at = ?, reason = ?"
                + " WHERE provider = ? AND provider_id = ? AND state = 1", now, reason, provider, id);
        return null;
    }

    /** Raised to roll the payment back when the transaction left its waiting state meanwhile. */
    private static final class Raced extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Raced() {
            super(null, null, false, false);
        }
    }

    /**
     * Pays the transaction's invoice and marks the transaction performed, in one transaction: the invoice in its
     * organization's context first, then the transaction in the platform context. False when the invoice cannot
     * be paid or the transaction is no longer waiting; then nothing is changed.
     */
    private boolean pay(Row t, String provider, String id, Instant now) {
        OrganizationId organization = new OrganizationId(t.getUuid("organization_id"));
        long amountUzs = t.getLong("amount_tiyin") / 100;
        try {
            return storage.inOrganization(organization, Access.READ_WRITE, s -> {
                Optional<SubscriptionService.OnlineRefusal> refused = subscriptions.payOnline(s,
                        t.getUuid("invoice_id"), provider, id, amountUzs, now);
                if (refused.isPresent()) {
                    return false;
                }
                s.changeToPlatform();
                if (s.update("UPDATE app.payment_transaction SET state = 2, performed_at = ?"
                        + " WHERE provider = ? AND provider_id = ? AND state = 1", now, provider, id) != 1) {
                    throw new Raced();
                }
                return true;
            });
        } catch (Raced e) {
            return false;
        } catch (StorageException.Conflict e) {
            return false;
        }
    }
}
