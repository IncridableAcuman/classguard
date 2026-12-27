package uz.classguard.device.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Screen viewing only with consent (map 11.7 and 11.8, D-270).
 * <ul>
 * <li>A user with {@code device.manage} and a fresh verification asks for a session on one active computer; a signed
 * device task of kind {@code screen} names the session and the viewer. One open session per computer.</li>
 * <li>The agent asks the server whether the session is still open ({@link #agentStart}), then the person at the
 * computer accepts or refuses it ({@link #agentAnswer}). Unanswered after {@link #ANSWER_WAIT}: expired.</li>
 * <li>While active the agent sends a picture about every second ({@link #agentFrame}). The server keeps only the latest
 * picture in memory and never stores or logs it; only the viewer who asked may see it.</li>
 * <li>The session ends when the viewer ends it, the person at the computer stops it, the viewer stops looking for
 * {@link #VIEWER_IDLE}, no picture comes for {@link #AGENT_IDLE}, or after {@link #TIME_LIMIT}.</li>
 * </ul>
 * <li>D-272: a session may also ask for control. Then the viewer's clicks, scrolls, typed text and a fixed list of
 * keys ({@link #KEYS}) wait in memory until the agent fetches them ({@link #agentInput}); the helper at the computer
 * plays them. Nothing typed is stored or logged: the session keeps only how many inputs were sent.</li>
 * Every request, answer and end writes an audit record. The pictures live in this server's memory, so one server
 * process serves a session.
 */
public class ScreenSessions {

    public static final Duration ANSWER_WAIT = Duration.ofMinutes(3);
    public static final Duration VIEWER_IDLE = Duration.ofSeconds(60);
    public static final Duration AGENT_IDLE = Duration.ofSeconds(45);
    public static final Duration TIME_LIMIT = Duration.ofMinutes(60);
    public static final int MAX_FRAME = 2 << 20;
    static final Duration TASK_LIFETIME = Duration.ofMinutes(15);
    /** Keys and key combinations the viewer may press (D-272); nothing else, so no Windows key or system keys. */
    public static final java.util.Set<String> KEYS = java.util.Set.of("enter", "tab", "backspace", "escape", "delete",
            "space", "up", "down", "left", "right", "home", "end", "pageup", "pagedown", "f5", "ctrl+a", "ctrl+c",
            "ctrl+v", "ctrl+x", "ctrl+z", "ctrl+y", "ctrl+s", "ctrl+f", "alt+tab", "alt+f4", "shift+tab");
    public static final int MAX_EVENTS = 50;
    public static final int MAX_TEXT = 200;
    static final int QUEUE = 200;
    static final List<String> REFUSALS = List.of("refused", "no_answer", "not_supported", "failed");

    public record Session(UUID id, UUID device, String deviceName, UUID requestedBy, String requestedByName,
            String state, Instant createdAt, Instant answeredAt, Instant endedAt, String endReason, boolean control,
            int inputs) {
    }

    public record Picture(byte[] jpeg, Instant at) {
    }

    public sealed interface Request {
        record Created(Session session) implements Request {
        }

        record NotFound() implements Request {
        }

        record NotActive() implements Request {
        }

        record Open() implements Request {
        }
    }

    public sealed interface Look {
        record Frame(Picture picture) implements Look {
        }

        record Waiting(Session session) implements Look {
        }

        record Ended(Session session) implements Look {
        }

        record NotFound() implements Look {
        }
    }

    /** The answer to the viewer's inputs (D-272). */
    public sealed interface Input {
        record Sent(int count) implements Input {
        }

        record NotFound() implements Input {
        }

        record Ended() implements Input {
        }

        record NoControl() implements Input {
        }

        record Invalid(String field) implements Input {
        }
    }

    /** What the agent hears. */
    public sealed interface AgentAnswer {
        record Go(String viewer, long limitSeconds, boolean control) implements AgentAnswer {
        }

        /** Inputs of the viewer for the helper (D-272), possibly none after the wait. */
        record Inputs(List<Map<String, Object>> events) implements AgentAnswer {
        }

        record Ok() implements AgentAnswer {
        }

        record Gone() implements AgentAnswer {
        }

        record NotFound() implements AgentAnswer {
        }

        record Refused() implements AgentAnswer {
        }

        record Invalid(String field) implements AgentAnswer {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final AgentIdentity identity;
    private final Clock clock;
    private final Map<UUID, Picture> pictures = new ConcurrentHashMap<>();
    private final Map<UUID, Instant> viewerSeen = new ConcurrentHashMap<>();
    private final Map<UUID, Instant> agentSeen = new ConcurrentHashMap<>();
    private final Map<UUID, java.util.concurrent.LinkedBlockingDeque<Map<String, Object>>> inputs =
            new ConcurrentHashMap<>();
    private final Map<UUID, java.util.concurrent.atomic.AtomicInteger> sent = new ConcurrentHashMap<>();

    public ScreenSessions(Storage storage, AuditLog audit, AuditStorageState storageState, AgentIdentity identity,
            Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.identity = identity;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- console

    /** Asks for a session on one computer and sends it the signed screen task. */
    public Request request(ConsolePrincipal actor, UUID device, String requestId, String address) {
        return request(actor, device, false, requestId, address);
    }

    /** Asks for a session; with {@code control} (D-272) the person is asked to allow mouse and keyboard too. */
    public Request request(ConsolePrincipal actor, UUID device, boolean control, String requestId, String address) {
        OrganizationId org = organization(actor, "device.manage");
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            Optional<Row> d = s.queryOne("SELECT id, name, state, suspected_copy FROM app.device WHERE id = ? FOR UPDATE",
                    device);
            if (d.isEmpty() || !DeviceScope.reaches(s, actor, device)) {
                return (Request) new Request.NotFound();
            }
            if (!"active".equals(d.get().getString("state")) || Boolean.TRUE.equals(d.get().getBoolean("suspected_copy"))) {
                return new Request.NotActive();
            }
            for (Row open : s.query(SELECT + " WHERE x.device_id = ? AND x.state IN ('requested', 'active')", device)) {
                settle(s, open, now, requestId, address);
            }
            if (!s.query(SELECT + " WHERE x.device_id = ? AND x.state IN ('requested', 'active')", device).isEmpty()) {
                return new Request.Open();
            }
            UUID id = UUID.randomUUID();
            String by = shortName(actor.actorName());
            s.update("INSERT INTO app.screen_session (organization_id, id, device_id, requested_by, requested_by_name,"
                    + " state, created_at, control) VALUES (?, ?, ?, ?, ?, 'requested', ?, ?)", org, id, device,
                    actor.actor(), by, now, control);
            s.update("INSERT INTO app.device_task (organization_id, id, device_id, kind, state, created_at, created_by,"
                    + " created_by_name, expires_at, screen_session_id) VALUES (?, ?, ?, 'screen', 'waiting', ?, ?, ?,"
                    + " ?, ?)", org, UUID.randomUUID(), device, now, actor.actor(), by, now.plus(TASK_LIFETIME), id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("session", id.toString());
            details.put("control", Boolean.toString(control));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(), actor.actorName(),
                    address, "screen.session_requested", AuditResult.SUCCESS, "device", device,
                    shortName(d.get().getString("name")), details));
            return new Request.Created(find(s, id).orElseThrow());
        });
    }

    /** The session for the viewer who asked for it, with its timeouts applied. */
    public Optional<Session> get(ConsolePrincipal viewer, UUID id) {
        OrganizationId org = organization(viewer, "device.manage");
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> s.queryOne(SELECT + " WHERE x.id = ? FOR UPDATE OF x",
                id).filter(r -> viewer.actor().equals(r.getUuid("requested_by")))
                .map(r -> settle(s, r, now, null, null)));
    }

    /** The latest picture for the viewer who asked; looking keeps the session alive. */
    public Look look(ConsolePrincipal viewer, UUID id) {
        Optional<Session> session = get(viewer, id);
        if (session.isEmpty()) {
            return new Look.NotFound();
        }
        Session x = session.get();
        if (!open(x.state())) {
            return new Look.Ended(x);
        }
        viewerSeen.put(id, clock.instant());
        Picture p = pictures.get(id);
        return p == null ? new Look.Waiting(x) : new Look.Frame(p);
    }

    /** Ends the session for the viewer who asked. */
    public Optional<Session> end(ConsolePrincipal viewer, UUID id, String requestId, String address) {
        OrganizationId org = organization(viewer, "device.manage");
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne(SELECT + " WHERE x.id = ? FOR UPDATE OF x", id)
                    .filter(r -> viewer.actor().equals(r.getUuid("requested_by")));
            if (row.isEmpty()) {
                return Optional.<Session>empty();
            }
            Session x = settle(s, row.get(), now, requestId, address);
            if (open(x.state())) {
                close(s, x, "requested".equals(x.state()) ? "expired" : "ended", "viewer", now, ActorKind.USER,
                        viewer.actor(), viewer.actorName(), requestId, address);
            }
            return find(s, id);
        });
    }

    /** The latest 20 sessions of a computer, for its page. */
    public List<Session> history(ConsolePrincipal reader, UUID device) {
        OrganizationId org = organization(reader, "device.read");
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            if (!DeviceScope.reaches(s, reader, device)) {
                return List.<Session>of();
            }
            return s.query(SELECT + " WHERE x.device_id = ? ORDER BY x.created_at DESC, x.id LIMIT 20", device)
                    .stream().map(r -> settle(s, r, now, null, null)).toList();
        });
    }

    // ---------------------------------------------------------------- agent

    /** Before asking the person: is the session still waiting for an answer? */
    public AgentAnswer agentStart(Object certificates, UUID id) {
        return asDevice(certificates, id, (s, v, x, now) -> {
            if (!"requested".equals(x.state())) {
                return new AgentAnswer.Gone();
            }
            return new AgentAnswer.Go(x.requestedByName(), TIME_LIMIT.toSeconds(), x.control());
        });
    }

    /** The answer of the person at the computer, or why nobody could be asked. */
    public AgentAnswer agentAnswer(Object certificates, UUID id, Boolean accepted, String reason) {
        if (accepted == null) {
            return new AgentAnswer.Invalid("accepted");
        }
        if (!accepted && (reason == null || !REFUSALS.contains(reason))) {
            return new AgentAnswer.Invalid("reason");
        }
        return asDevice(certificates, id, (s, v, x, now) -> {
            if (!"requested".equals(x.state())) {
                return new AgentAnswer.Gone();
            }
            if (accepted) {
                s.update("UPDATE app.screen_session SET state = 'active', answered_at = ? WHERE id = ?", now, id);
                viewerSeen.put(id, now);
                agentSeen.put(id, now);
                TreeMap<String, String> details = new TreeMap<>();
                details.put("session", id.toString());
                details.put("viewer", x.requestedByName());
                audit.recordInOrganization(s, new AuditRecord(null, ActorKind.DEVICE, v.device(), v.name(), null,
                        "screen.session_accepted", AuditResult.SUCCESS, "device", v.device(), shortName(v.name()),
                        details));
                return new AgentAnswer.Ok();
            }
            s.update("UPDATE app.screen_session SET answered_at = ? WHERE id = ?", now, id);
            close(s, x, "refused", reason, now, ActorKind.DEVICE, v.device(), v.name(), null, null);
            return new AgentAnswer.Ok();
        });
    }

    /** One picture of an active session; Gone tells the agent to stop. */
    public AgentAnswer agentFrame(Object certificates, UUID id, byte[] jpeg) {
        if (jpeg == null || jpeg.length < 4 || jpeg.length > MAX_FRAME || (jpeg[0] & 0xff) != 0xff
                || (jpeg[1] & 0xff) != 0xd8) {
            return new AgentAnswer.Invalid("frame");
        }
        return asDevice(certificates, id, (s, v, x, now) -> {
            if (!"active".equals(x.state())) {
                return new AgentAnswer.Gone();
            }
            agentSeen.put(id, now);
            pictures.put(id, new Picture(jpeg, now));
            return new AgentAnswer.Ok();
        });
    }

    /** The person at the computer stopped the session, or the agent could not go on. */
    public AgentAnswer agentEnd(Object certificates, UUID id, String reason) {
        if (!"user".equals(reason) && !"failed".equals(reason)) {
            return new AgentAnswer.Invalid("reason");
        }
        return asDevice(certificates, id, (s, v, x, now) -> {
            if (open(x.state())) {
                close(s, x, "requested".equals(x.state()) ? "expired" : "ended", reason, now, ActorKind.DEVICE,
                        v.device(), v.name(), null, null);
            }
            return new AgentAnswer.Ok();
        });
    }

    // ---------------------------------------------------------------- control (D-272)

    /** Queues the viewer's inputs for a running session with control. */
    public Input input(ConsolePrincipal viewer, UUID id, List<Map<String, Object>> events) {
        if (events == null || events.isEmpty() || events.size() > MAX_EVENTS) {
            return new Input.Invalid("events");
        }
        List<Map<String, Object>> clean = new java.util.ArrayList<>();
        for (Map<String, Object> e : events) {
            Map<String, Object> c = event(e);
            if (c == null) {
                return new Input.Invalid("events");
            }
            clean.add(c);
        }
        Optional<Session> session = get(viewer, id);
        if (session.isEmpty()) {
            return new Input.NotFound();
        }
        if (!"active".equals(session.get().state())) {
            return new Input.Ended();
        }
        if (!session.get().control()) {
            return new Input.NoControl();
        }
        viewerSeen.put(id, clock.instant());
        java.util.concurrent.LinkedBlockingDeque<Map<String, Object>> queue = inputs.computeIfAbsent(id,
                k -> new java.util.concurrent.LinkedBlockingDeque<>(QUEUE));
        for (Map<String, Object> c : clean) {
            while (!queue.offerLast(c)) {
                queue.pollFirst(); // the oldest input gives way when the computer does not fetch
            }
        }
        sent.computeIfAbsent(id, k -> new java.util.concurrent.atomic.AtomicInteger()).addAndGet(clean.size());
        return new Input.Sent(clean.size());
    }

    /**
     * The viewer's inputs for the agent; waits up to {@code wait} for the first one, outside any transaction. Gone
     * when the session is over or has no control.
     */
    public AgentAnswer agentInput(Object certificates, UUID id, Duration wait) {
        AgentAnswer check = asDevice(certificates, id, (s, v, x, now) -> "active".equals(x.state()) && x.control()
                ? new AgentAnswer.Ok() : new AgentAnswer.Gone());
        if (!(check instanceof AgentAnswer.Ok)) {
            return check;
        }
        java.util.concurrent.LinkedBlockingDeque<Map<String, Object>> queue = inputs.computeIfAbsent(id,
                k -> new java.util.concurrent.LinkedBlockingDeque<>(QUEUE));
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        try {
            Map<String, Object> first = queue.pollFirst(wait.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
            if (first != null) {
                out.add(first);
                queue.drainTo(out, MAX_EVENTS - 1);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return new AgentAnswer.Inputs(List.copyOf(out));
    }

    /** A checked copy of one input, or null: click, scroll, text or one of {@link #KEYS}. */
    static Map<String, Object> event(Map<String, Object> e) {
        if (e == null || !(e.get("type") instanceof String type)) {
            return null;
        }
        Map<String, Object> c = new java.util.LinkedHashMap<>();
        c.put("type", type);
        switch (type) {
            case "click" -> {
                if (!point(e, c)) {
                    return null;
                }
                Object button = e.getOrDefault("button", "left");
                if (!"left".equals(button) && !"right".equals(button)) {
                    return null;
                }
                Object count = e.getOrDefault("count", 1);
                if (!(count instanceof Number n) || (n.intValue() != 1 && n.intValue() != 2)) {
                    return null;
                }
                c.put("button", button);
                c.put("count", n.intValue());
            }
            case "scroll" -> {
                if (!point(e, c) || !(e.get("dy") instanceof Number dy) || dy.intValue() == 0
                        || Math.abs(dy.intValue()) > 10) {
                    return null;
                }
                c.put("dy", dy.intValue());
            }
            case "text" -> {
                if (!(e.get("text") instanceof String text) || text.isEmpty() || text.length() > MAX_TEXT
                        || text.chars().anyMatch(Character::isISOControl)) {
                    return null;
                }
                c.put("text", text);
            }
            case "key" -> {
                if (!(e.get("key") instanceof String key) || !KEYS.contains(key)) {
                    return null;
                }
                c.put("key", key);
            }
            default -> {
                return null;
            }
        }
        return c;
    }

    private static boolean point(Map<String, Object> e, Map<String, Object> c) {
        if (!(e.get("x") instanceof Number x) || !(e.get("y") instanceof Number y)) {
            return false;
        }
        double dx = x.doubleValue();
        double dy = y.doubleValue();
        if (!(dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1)) {
            return false;
        }
        c.put("x", dx);
        c.put("y", dy);
        return true;
    }

    // ---------------------------------------------------------------- helpers

    private interface AgentWork {
        AgentAnswer run(StorageSession s, AgentIdentity.Check.Valid device, Session session, Instant now);
    }

    private AgentAnswer asDevice(Object certificates, UUID id, AgentWork work) {
        Optional<AgentIdentity.Claim> claim = identity.claim(certificates);
        if (claim.isEmpty()) {
            return new AgentAnswer.Refused();
        }
        Instant now = clock.instant();
        return storage.inOrganization(claim.get().organization(), Access.READ_WRITE, s -> {
            if (!(identity.check(s, claim.get(), false) instanceof AgentIdentity.Check.Valid v)) {
                return (AgentAnswer) new AgentAnswer.Refused();
            }
            Optional<Row> row = s.queryOne(SELECT + " WHERE x.id = ? AND x.device_id = ? FOR UPDATE OF x", id,
                    v.device());
            if (row.isEmpty()) {
                return new AgentAnswer.NotFound();
            }
            return work.run(s, v, settle(s, row.get(), now, null, null), now);
        });
    }

    /** Applies the timeouts to an open session and answers its state now. */
    private Session settle(StorageSession s, Row r, Instant now, String requestId, String address) {
        Session x = session(r);
        if ("requested".equals(x.state()) && !x.createdAt().plus(ANSWER_WAIT).isAfter(now)) {
            close(s, x, "expired", "no_answer", now, ActorKind.SYSTEM, null, null, requestId, address);
            return find(s, x.id()).orElseThrow();
        }
        if ("active".equals(x.state())) {
            Instant start = x.answeredAt();
            String reason = null;
            if (!start.plus(TIME_LIMIT).isAfter(now)) {
                reason = "time_limit";
            } else if (!viewerSeen.getOrDefault(x.id(), start).plus(VIEWER_IDLE).isAfter(now)) {
                reason = "idle";
            } else if (!agentSeen.getOrDefault(x.id(), start).plus(AGENT_IDLE).isAfter(now)) {
                reason = "agent_lost";
            }
            if (reason != null) {
                close(s, x, "ended", reason, now, ActorKind.SYSTEM, null, null, requestId, address);
                return find(s, x.id()).orElseThrow();
            }
        }
        return x;
    }

    private void close(StorageSession s, Session x, String state, String reason, Instant now, ActorKind kind,
            UUID actor, String actorName, String requestId, String address) {
        java.util.concurrent.atomic.AtomicInteger count = sent.remove(x.id());
        int inputCount = count == null ? 0 : count.get();
        s.update("UPDATE app.screen_session SET state = ?, ended_at = ?, end_reason = ?, inputs = ? WHERE id = ?",
                state, now, reason, x.control() ? inputCount : 0, x.id());
        inputs.remove(x.id());
        pictures.remove(x.id());
        viewerSeen.remove(x.id());
        agentSeen.remove(x.id());
        TreeMap<String, String> details = new TreeMap<>();
        details.put("session", x.id().toString());
        details.put("state", state);
        details.put("reason", reason);
        if (x.answeredAt() != null && "ended".equals(state)) {
            details.put("seconds", Long.toString(Duration.between(x.answeredAt(), now).toSeconds()));
        }
        if (x.control()) {
            details.put("inputs", Integer.toString(inputCount));
        }
        audit.recordInOrganization(s, new AuditRecord(requestId, kind, actor, actorName, address,
                "refused".equals(state) ? "screen.session_refused" : "screen.session_ended", AuditResult.SUCCESS,
                "device", x.device(), shortName(x.deviceName()), details));
    }

    private static boolean open(String state) {
        return "requested".equals(state) || "active".equals(state);
    }

    private static final String SELECT = "SELECT x.*, d.name AS device_name FROM app.screen_session x"
            + " JOIN app.device d ON d.organization_id = x.organization_id AND d.id = x.device_id";

    private static Optional<Session> find(StorageSession s, UUID id) {
        return s.queryOne(SELECT + " WHERE x.id = ?", id).map(ScreenSessions::session);
    }

    private static Session session(Row r) {
        return new Session(r.getUuid("id"), r.getUuid("device_id"), r.getString("device_name"),
                r.getUuid("requested_by"), r.getString("requested_by_name"), r.getString("state"),
                r.getInstant("created_at"), r.getInstant("answered_at"), r.getInstant("ended_at"),
                r.getString("end_reason"), Boolean.TRUE.equals(r.getBoolean("control")),
                r.getInteger("inputs") == null ? 0 : r.getInteger("inputs"));
    }

    private static String shortName(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("screen sessions: not a user with " + permission);
        }
        return p.organization();
    }
}
