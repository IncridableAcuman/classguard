package uz.classguard.organization.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * Inquiries from the public landing page (contact form). A visitor without an account leaves a name, a phone number
 * and optionally an organization, a number of computers and a message; only the Platform Operator reads them and moves
 * them through {@code new}, {@code contacted} and {@code closed}. All work is in the platform context: an inquiry
 * belongs to no organization. The visitor's network address is not stored; the request limit in memory uses it only.
 */
@Service
public class InquiryService {

    /** States in their order. */
    public static final List<String> STATES = List.of("new", "contacted", "closed");

    private static final Set<String> LANGUAGES = Set.of("uz", "ru", "en");
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9 ()-]{5,32}");
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;

    /** What a visitor sent. Text fields may be null; they are trimmed and checked here. */
    public record NewInquiry(String name, String organization, String phone, Integer computers, String message,
            String language) {
    }

    /** One inquiry as the operator sees it. */
    public record Inquiry(UUID id, Instant createdAt, String name, String organization, String phone,
            Integer computers, String message, String language, String state, Instant changedAt,
            String changedByName, long revision) {
    }

    /** One page, newest first; {@code next} is the cursor of the following page or null. */
    public record Page(List<Inquiry> items, String next, long open) {
    }

    /** Result of a state change. */
    public sealed interface StateChange {
        record Changed(Inquiry inquiry) implements StateChange {
        }

        record NotFound() implements StateChange {
        }

        /** The inquiry was changed by someone else since it was read. */
        record Stale(long revision) implements StateChange {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final Clock clock;

    @Autowired
    InquiryService(Storage storage, AuditLog audit) {
        this(storage, audit, Clock.systemUTC());
    }

    InquiryService(Storage storage, AuditLog audit, Clock clock) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Stores a new inquiry.
     *
     * @throws InvalidInput naming the first field that is missing or out of range
     */
    public UUID submit(NewInquiry inquiry) {
        String name = text(inquiry.name(), 100, "name");
        if (name == null) {
            throw new InvalidInput("name");
        }
        String organization = text(inquiry.organization(), 150, "organization");
        String phone = inquiry.phone() == null ? null : inquiry.phone().strip();
        if (phone == null || !PHONE.matcher(phone).matches() || phone.chars().filter(Character::isDigit).count() < 5) {
            throw new InvalidInput("phone");
        }
        Integer computers = inquiry.computers();
        if (computers != null && (computers < 1 || computers > 100_000)) {
            throw new InvalidInput("computers");
        }
        String message = text(inquiry.message(), 2000, "message");
        String language = inquiry.language() == null ? "uz" : inquiry.language();
        if (!LANGUAGES.contains(language)) {
            throw new InvalidInput("language");
        }
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        storage.inPlatform(Access.READ_WRITE, s -> s.update("""
                INSERT INTO app.inquiry (id, created_at, name, organization_name, phone, computers, message, language,
                                         state, revision)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'new', 1)""",
                id, now, name, organization, phone, computers, message, language));
        return id;
    }

    /**
     * A page of inquiries, newest first.
     *
     * @param state  one of {@link #STATES}, or null for all
     * @param cursor the {@code next} value of the page before, or null
     * @param limit  1 to 200, or null for 50
     * @throws InvalidInput for a bad state, cursor or limit
     */
    public Page list(String state, String cursor, Integer limit) {
        if (state != null && !STATES.contains(state)) {
            throw new InvalidInput("state");
        }
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new InvalidInput("limit");
        }
        Instant afterTime = null;
        UUID afterId = null;
        if (cursor != null) {
            int bar = cursor.indexOf('_');
            try {
                afterTime = Instant.parse(cursor.substring(0, Math.max(bar, 0)));
                afterId = UUID.fromString(cursor.substring(bar + 1));
            } catch (RuntimeException e) {
                throw new InvalidInput("cursor");
            }
        }
        Instant time = afterTime;
        UUID id = afterId;
        return storage.inPlatform(Access.READ_ONLY, s -> {
            List<Row> rows = s.query("""
                    SELECT * FROM app.inquiry
                     WHERE (?::text IS NULL OR state = ?::text)
                       AND (?::timestamptz IS NULL OR (created_at, id) < (?::timestamptz, ?::uuid))
                     ORDER BY created_at DESC, id DESC
                     LIMIT ?""", state, state, time, time, id, size + 1);
            long open = s.queryOne("SELECT count(*) AS open FROM app.inquiry WHERE state = 'new'")
                    .map(r -> r.getLong("open")).orElse(0L);
            List<Inquiry> items = rows.stream().limit(size).map(InquiryService::inquiry).toList();
            String next = null;
            if (rows.size() > size) {
                Inquiry last = items.get(items.size() - 1);
                next = last.createdAt() + "_" + last.id();
            }
            return new Page(items, next, open);
        });
    }

    /**
     * Moves an inquiry to another state and records it in the platform audit log.
     *
     * @param revision the revision the operator saw; a different one answers {@link StateChange.Stale}
     * @throws InvalidInput for an unknown state
     */
    public StateChange changeState(UUID id, String state, long revision, OperatorActor actor) {
        if (state == null || !STATES.contains(state)) {
            throw new InvalidInput("state");
        }
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.inquiry WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return new StateChange.NotFound();
            }
            Inquiry before = inquiry(row.get());
            if (before.revision() != revision) {
                return new StateChange.Stale(before.revision());
            }
            if (before.state().equals(state)) {
                return new StateChange.Changed(before);
            }
            Instant now = clock.instant();
            s.update("""
                    UPDATE app.inquiry SET state = ?, changed_at = ?, changed_by_name = ?, revision = revision + 1
                     WHERE id = ?""", state, now, actor.operatorName(), id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("from", before.state());
            details.put("to", state);
            audit.recordInPlatform(s, new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(),
                    actor.operatorName(), actor.networkAddress(), "inquiry.state_changed", AuditResult.SUCCESS,
                    "inquiry", id, before.name(), details));
            return new StateChange.Changed(new Inquiry(before.id(), before.createdAt(), before.name(),
                    before.organization(), before.phone(), before.computers(), before.message(), before.language(),
                    state, now, actor.operatorName(), before.revision() + 1));
        });
    }

    private static Inquiry inquiry(Row r) {
        return new Inquiry(r.getUuid("id"), r.getInstant("created_at"), r.getString("name"),
                r.getString("organization_name"), r.getString("phone"), r.getInteger("computers"),
                r.getString("message"), r.getString("language"), r.getString("state"), r.getInstant("changed_at"),
                r.getString("changed_by_name"), r.getLong("revision"));
    }

    /** Trimmed text, null when empty; refuses text that is too long or holds control characters (except line breaks). */
    private static String text(String value, int max, String field) {
        if (value == null) {
            return null;
        }
        String t = value.strip();
        if (t.isEmpty()) {
            return null;
        }
        if (t.length() > max || t.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r'
                && c != '\t')) {
            throw new InvalidInput(field);
        }
        return t;
    }
}
