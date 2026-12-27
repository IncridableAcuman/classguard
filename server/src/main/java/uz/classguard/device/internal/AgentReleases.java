package uz.classguard.device.internal;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.platform.api.StorageSession;

/**
 * Agent releases: self-update and version management (map 6.10, 6.11; FR-AGENT-008, FR-AGENT-009, D-178, ADR-016,
 * ADR-019). Everything here is platform data of the Platform Operator ({@code release.manage}).
 * <ol>
 * <li><b>Keys</b>: the operator enters the two public keys (primary, reserve) once. The server only checks
 * signatures; the private keys stay on the offline signing computer, and the agent checks every release again with
 * the keys built into it, so a server break-in alone cannot install a program (SECURITY_ARCHITECTURE §5).</li>
 * <li><b>Registration</b>: the signed description (exact bytes, base64), its signature and the key id; the description
 * is read with the agent's rules ({@code agent/internal/update}): format 1, MAJOR.MINOR.PATCH, system, processor,
 * size up to 64 MiB, SHA-256, an unknown field only when listed under {@code optional}. Then the program file in parts
 * of 512 KiB; at completion the server checks size and SHA-256 over the parts.</li>
 * <li><b>Stages</b> (FR-AGENT-009): 5 %, at least 24 hours later 25 %, then 100 %. A device belongs to a stage when its
 * bucket (SHA-256 of release and device, 0 to 99) is below the stage, so every later stage includes the earlier
 * devices; in stage 5 the first device that asks is taken even outside the bucket ("at least one"). A next stage
 * needs the confirmed number of devices without an answer for an hour after their download.</li>
 * <li><b>Stop</b>: by the operator at any time with a reason, or by the server: at the first failure while the stage
 * has fewer than {@value #SMALL_STAGE} devices, else when {@value #FAILURE_PERCENT} % have failed (AC 2); a refused
 * release and a return to the earlier version are failures. After a stop no new device gets the release; the operator
 * may repeat the stopped stage once with a reason (AC 3).</li>
 * <li><b>Agent</b>: the heartbeat answer offers the highest rolling release for the device's system that is not its
 * own version (an older one only when the signed description allows it), unless the device already refused it or
 * returned from it. The device then fetches the description (which records it for the stage), the program, and
 * reports {@code installing}, {@code confirmed}, {@code rolled_back} or {@code refused}; each becomes a history entry
 * of the device for the organization.</li>
 * </ol>
 * The operator sees counts per stage only, never a device name (AC 4). <b>Open (Product Owner):</b> the statement of
 * the reserve key that ends a stolen primary key and the limit of version jumps (AR-17, AT-118), the launcher's own
 * update path (PA-47) and whether sleep during the 10-minute trial counts (PA-06).
 */
public class AgentReleases {

    /** The largest program file (the agent's MaxSize). */
    public static final long MAX_SIZE = 64L << 20;
    /** Size of one part of the program file. */
    public static final int PART_SIZE = 1 << 19;
    static final int SMALL_STAGE = 40;
    static final int FAILURE_PERCENT = 5;
    static final Duration FIRST_STAGE_TIME = Duration.ofHours(24);
    static final Duration NO_ANSWER_AFTER = Duration.ofHours(1);
    static final Set<String> RESULTS = Set.of("installing", "confirmed", "rolled_back", "refused");
    private static final Set<String> FAILURES = Set.of("rolled_back", "refused");
    private static final Pattern VERSION =
            Pattern.compile("(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})");
    private static final Pattern NAME = Pattern.compile("[a-z0-9]{1,16}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern REASON = Pattern.compile("[a-z]+(_[a-z]+)*");
    private static final Set<String> KNOWN = Set.of("format", "version", "os", "arch", "size", "sha256",
            "downgradeAllowed", "optional");
    private static final byte[] ED25519_PREFIX = HexFormat.of().parseHex("302a300506032b6570032100");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** The facts of a signed description. */
    public record Description(String version, String os, String arch, long size, String sha256,
            boolean downgradeAllowed) {
    }

    /** Counts of the current stage (since it started) and of the whole release. */
    public record Counts(long fetched, long installing, long confirmed, long rolledBack, long refused, long noAnswer) {
    }

    public record Release(UUID id, String version, String os, String arch, String keyId, long size, String sha256,
            boolean downgradeAllowed, String notes, String state, int stage, Instant stageStartedAt,
            boolean repeated, String stopReason, Instant stoppedAt, Instant createdAt, String createdByName,
            long revision, int partsExpected, int partsStored, Counts stageCounts, Counts totalCounts,
            Instant nextStageFrom) {
    }

    public record Key(String keyId, String publicKey, Instant changedAt, String changedByName) {
    }

    /** One version in use, for the operator's overview (map 6.11). */
    public record VersionCount(String version, long devices) {
    }

    /** The offer of the heartbeat answer. */
    public record Offer(UUID releaseId, String version) {
    }

    public sealed interface Change {
        record Done(Release release) implements Change {
        }

        record NotFound() implements Change {
        }

        record Stale(long revision) implements Change {
        }

        /** 409 with the code and, for {@code no_answer_unconfirmed}, the number to confirm. */
        record Conflict(String code, Long count) implements Change {
        }

        /** 422 with the field. */
        record Invalid(String field) implements Change {
        }
    }

    /** What the agent routes answer. */
    public sealed interface AgentAnswer {
        record Description(String keyId, String description, String signature) implements AgentAnswer {
        }

        record Saved() implements AgentAnswer {
        }

        record NotFound() implements AgentAnswer {
        }

        record Invalid(String field) implements AgentAnswer {
        }
    }

    /** Who asks on an agent route. */
    public sealed interface Caller {
        record Device(OrganizationId organization, UUID device) implements Caller {
        }

        /** 401 {@code credential_refused}. */
        record Refused() implements Caller {
        }

        /** 403 {@code organization_suspended}. */
        record Suspended() implements Caller {
        }

        /** 409 {@code suspected_copy}: a suspected copy gets no program (FR-DEV-003). */
        record Copy() implements Caller {
        }
    }

    private final Storage storage;
    private final AgentIdentity identity;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;
    /** At most this many program downloads at once; more wait for the next offer. */
    private final Semaphore downloads;

    public AgentReleases(Storage storage, AgentIdentity identity, AuditLog audit, AuditStorageState storageState,
            Clock clock, int parallelDownloads) {
        this.storage = storage;
        this.identity = identity;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
        this.downloads = new Semaphore(parallelDownloads);
    }

    // ------------------------------------------------------------------------------------------------ keys

    public List<Key> keys() {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query(
                "SELECT key_id, encode(public_key, 'base64') AS public_key, changed_at, changed_by_name"
                + " FROM app.agent_update_key ORDER BY key_id").stream()
                .map(r -> new Key(r.getString("key_id"),
                        Base64.getEncoder().encodeToString(bytes(r, "public_key")), r.getInstant("changed_at"),
                        r.getString("changed_by_name")))
                .toList());
    }

    /** Sets a public key; 32 bytes in base64. */
    public Change setKey(String keyId, String publicKey, OperatorActor actor) {
        if (!"primary".equals(keyId) && !"reserve".equals(keyId)) {
            return new Change.NotFound();
        }
        byte[] raw = decode(publicKey);
        if (raw == null || raw.length != 32 || publicKey(raw) == null) {
            return new Change.Invalid("publicKey");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            s.update("""
                    INSERT INTO app.agent_update_key (key_id, public_key, changed_at, changed_by_name)
                    VALUES (?, decode(?, 'base64'), ?, ?)
                    ON CONFLICT (key_id) DO UPDATE SET public_key = excluded.public_key,
                        changed_at = excluded.changed_at, changed_by_name = excluded.changed_by_name""",
                    keyId, Base64.getEncoder().encodeToString(raw), now, actor.operatorName());
            TreeMap<String, String> details = new TreeMap<>();
            details.put("key_id", keyId);
            details.put("key_sha256", HexFormat.of().formatHex(sha256(raw)).substring(0, 16));
            audit.recordInPlatform(s, record(actor, "agent.update_key_set", "agent_update_key", null, keyId,
                    details));
            return (Change) new Change.Done(null);
        });
    }

    // ------------------------------------------------------------------------------------------------ releases

    public List<Release> list() {
        return storage.inPlatform(Access.READ_ONLY, s -> {
            List<Release> out = new ArrayList<>();
            for (Row r : s.query("SELECT * FROM app.agent_release")) {
                out.add(release(s, r));
            }
            out.sort(Comparator.comparing(Release::os).thenComparing(Release::arch)
                    .thenComparing((a, b) -> compare(b.version(), a.version())));
            return out;
        });
    }

    public Optional<Release> get(UUID id) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT * FROM app.agent_release WHERE id = ?",
                id).map(r -> release(s, r)));
    }

    /** Registers a signed release; the program file follows in parts. */
    public Change register(String keyId, String description, String signature, String notes, OperatorActor actor) {
        if (!"primary".equals(keyId) && !"reserve".equals(keyId)) {
            return new Change.Invalid("keyId");
        }
        byte[] data = decode(description);
        if (data == null || data.length < 2 || data.length > 4096) {
            return new Change.Invalid("description");
        }
        byte[] sig = decode(signature);
        if (sig == null || sig.length != 64) {
            return new Change.Invalid("signature");
        }
        String note = notes == null || notes.isBlank() ? null : notes.strip();
        if (note != null && (note.length() > 500 || note.chars().anyMatch(c -> Character.isISOControl(c)
                && c != '\n'))) {
            return new Change.Invalid("notes");
        }
        Description d;
        try {
            d = parse(data);
        } catch (IllegalArgumentException e) {
            return new Change.Invalid("description");
        }
        storageState.refuseOrdinaryChange();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            return storage.inPlatform(Access.READ_WRITE, s -> {
                Optional<Row> key = s.queryOne("SELECT encode(public_key, 'base64') AS public_key"
                        + " FROM app.agent_update_key WHERE key_id = ?", keyId);
                if (key.isEmpty()) {
                    return (Change) new Change.Conflict("key_missing", null);
                }
                if (!verify(bytes(key.get(), "public_key"), data, sig)) {
                    return new Change.Invalid("signature");
                }
                s.update("""
                        INSERT INTO app.agent_release (id, version, os, arch, key_id, description, signature, size,
                            sha256, downgrade_allowed, notes, state, stage, repeated, created_at, created_by_name,
                            changed_at, changed_by_name, revision)
                        VALUES (?, ?, ?, ?, ?, decode(?, 'base64'), decode(?, 'base64'), ?, ?, ?, ?, 'uploading', 0,
                            false, ?, ?, ?, ?, 1)""",
                        id, d.version(), d.os(), d.arch(), keyId, Base64.getEncoder().encodeToString(data),
                        Base64.getEncoder().encodeToString(sig), d.size(), d.sha256(),
                        d.downgradeAllowed(), note, now, actor.operatorName(), now, actor.operatorName());
                audit.recordInPlatform(s, record(actor, "agent.release_registered", "agent_release", id,
                        name(d.version(), d.os(), d.arch()), details(d, keyId)));
                return new Change.Done(release(s, s.queryOne("SELECT * FROM app.agent_release WHERE id = ?", id)
                        .orElseThrow()));
            });
        } catch (StorageException.Conflict e) {
            if ("23505".equals(e.sqlState())) {
                return new Change.Conflict("version_exists", null);
            }
            throw e;
        }
    }

    /** Stores one part of the program file (base64); only while the release is uploading. */
    public Change storePart(UUID id, int part, String data) {
        byte[] raw = decode(data);
        if (raw == null || raw.length == 0 || raw.length > PART_SIZE) {
            return new Change.Invalid("data");
        }
        storageState.refuseOrdinaryChange();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT state, size FROM app.agent_release WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (!"uploading".equals(row.get().getString("state"))) {
                return new Change.Conflict("state_conflict", null);
            }
            long size = row.get().getLong("size");
            int expected = parts(size);
            if (part < 0 || part >= expected) {
                return new Change.Invalid("part");
            }
            long length = part == expected - 1 ? size - (long) part * PART_SIZE : PART_SIZE;
            if (raw.length != length) {
                return new Change.Invalid("data");
            }
            s.update("""
                    INSERT INTO app.agent_release_part (release_id, part, data) VALUES (?, ?, decode(?, 'base64'))
                    ON CONFLICT (release_id, part) DO UPDATE SET data = excluded.data""", id, part,
                    Base64.getEncoder().encodeToString(raw));
            return new Change.Done(null);
        });
    }

    /** Checks the stored file against the signed size and checksum; then the release can be rolled out. */
    public Change complete(UUID id, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        Optional<Row> row = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT * FROM app.agent_release WHERE id = ?", id));
        if (row.isEmpty()) {
            return new Change.NotFound();
        }
        if (!"uploading".equals(row.get().getString("state"))) {
            return new Change.Conflict("state_conflict", null);
        }
        long size = row.get().getLong("size");
        int expected = parts(size);
        MessageDigest digest = sha256();
        long total = 0;
        for (int part = 0; part < expected; part++) {
            int p = part;
            Optional<byte[]> data = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT encode(data, 'base64') AS data FROM app.agent_release_part WHERE release_id = ?"
                    + " AND part = ?", id, p)
                    .map(r -> bytes(r, "data")));
            if (data.isEmpty()) {
                return new Change.Conflict("parts_missing", (long) (expected - part));
            }
            digest.update(data.get());
            total += data.get().length;
        }
        boolean matches = total == size
                && HexFormat.of().formatHex(digest.digest()).equals(row.get().getString("sha256"));
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> locked = s.queryOne("SELECT * FROM app.agent_release WHERE id = ? FOR UPDATE", id);
            if (locked.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (!"uploading".equals(locked.get().getString("state"))) {
                return new Change.Conflict("state_conflict", null);
            }
            if (!matches) {
                s.update("DELETE FROM app.agent_release_part WHERE release_id = ?", id);
                return new Change.Conflict("package_mismatch", null);
            }
            s.update("UPDATE app.agent_release SET state = 'registered', changed_at = ?, changed_by_name = ?,"
                    + " revision = revision + 1 WHERE id = ?", now, actor.operatorName(), id);
            audit.recordInPlatform(s, record(actor, "agent.release_uploaded", "agent_release", id,
                    name(locked.get()), new TreeMap<>(Map.of("size", Long.toString(size)))));
            return new Change.Done(release(s, s.queryOne("SELECT * FROM app.agent_release WHERE id = ?", id)
                    .orElseThrow()));
        });
    }

    /** Deletes a release that never reached a device. */
    public Change delete(UUID id, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.agent_release WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (!Set.of("uploading", "registered").contains(row.get().getString("state"))) {
                return new Change.Conflict("state_conflict", null);
            }
            s.update("DELETE FROM app.agent_release WHERE id = ?", id);
            audit.recordInPlatform(s, record(actor, "agent.release_deleted", "agent_release", id, name(row.get()),
                    new TreeMap<>()));
            return new Change.Done(null);
        });
    }

    /**
     * Starts the next stage: 5 from registered, 25 at least 24 hours after 5 started, 100 after 25.
     *
     * @param confirmedNoAnswer the number of devices without an answer the operator saw; must match when not zero
     */
    public Change startStage(UUID id, int stage, Long confirmedNoAnswer, long revision, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.agent_release WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            Row r = row.get();
            if (r.getLong("revision") != revision) {
                return new Change.Stale(r.getLong("revision"));
            }
            String state = r.getString("state");
            int current = r.getInteger("stage");
            boolean allowed = ("registered".equals(state) && stage == 5)
                    || ("rolling".equals(state) && ((current == 5 && stage == 25) || (current == 25 && stage == 100)));
            if (!allowed) {
                return new Change.Conflict("state_conflict", null);
            }
            if (current == 5 && r.getInstant("stage_started_at").plus(FIRST_STAGE_TIME).isAfter(now)) {
                return new Change.Conflict("too_early", null);
            }
            if (current > 0) {
                long noAnswer = counts(s, id, r.getInstant("stage_started_at"), now).noAnswer();
                if (noAnswer > 0 && (confirmedNoAnswer == null || confirmedNoAnswer != noAnswer)) {
                    return new Change.Conflict("no_answer_unconfirmed", noAnswer);
                }
            }
            s.update("UPDATE app.agent_release SET state = 'rolling', stage = ?, stage_started_at = ?,"
                    + " repeated = false, changed_at = ?, changed_by_name = ?, revision = revision + 1 WHERE id = ?",
                    stage, now, now, actor.operatorName(), id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("stage_before", Integer.toString(current));
            details.put("stage_after", Integer.toString(stage));
            if (confirmedNoAnswer != null && confirmedNoAnswer > 0) {
                details.put("no_answer_confirmed", Long.toString(confirmedNoAnswer));
            }
            audit.recordInPlatform(s, record(actor, "agent.release_stage_started", "agent_release", id, name(r),
                    details));
            return new Change.Done(release(s, s.queryOne("SELECT * FROM app.agent_release WHERE id = ?", id)
                    .orElseThrow()));
        });
    }

    /** Stops a rolling release; no further device gets it. */
    public Change stop(UUID id, String reason, long revision, OperatorActor actor) {
        String why = reason(reason);
        if (why == null) {
            return new Change.Invalid("reason");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.agent_release WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (row.get().getLong("revision") != revision) {
                return new Change.Stale(row.get().getLong("revision"));
            }
            if (!"rolling".equals(row.get().getString("state"))) {
                return new Change.Conflict("state_conflict", null);
            }
            stopNow(s, id, why, now, actor.operatorName());
            audit.recordInPlatform(s, record(actor, "agent.release_stopped", "agent_release", id, name(row.get()),
                    new TreeMap<>(Map.of("reason", why, "stage", row.get().getInteger("stage").toString()))));
            return new Change.Done(release(s, s.queryOne("SELECT * FROM app.agent_release WHERE id = ?", id)
                    .orElseThrow()));
        });
    }

    /** Repeats a stopped stage once, with a recorded reason (FR-AGENT-009 alternative flow). */
    public Change repeat(UUID id, String reason, long revision, OperatorActor actor) {
        String why = reason(reason);
        if (why == null) {
            return new Change.Invalid("reason");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.agent_release WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            Row r = row.get();
            if (r.getLong("revision") != revision) {
                return new Change.Stale(r.getLong("revision"));
            }
            if (!"stopped".equals(r.getString("state"))) {
                return new Change.Conflict("state_conflict", null);
            }
            if (Boolean.TRUE.equals(r.getBoolean("repeated"))) {
                return new Change.Conflict("repeat_used", null);
            }
            s.update("UPDATE app.agent_release SET state = 'rolling', stopped_at = NULL, stage_started_at = ?,"
                    + " repeated = true, changed_at = ?, changed_by_name = ?, revision = revision + 1 WHERE id = ?",
                    now, now, actor.operatorName(), id);
            audit.recordInPlatform(s, record(actor, "agent.release_stage_repeated", "agent_release", id, name(r),
                    new TreeMap<>(Map.of("reason", why, "stage", r.getInteger("stage").toString()))));
            return new Change.Done(release(s, s.queryOne("SELECT * FROM app.agent_release WHERE id = ?", id)
                    .orElseThrow()));
        });
    }

    // ------------------------------------------------------------------------------------------------ agent

    /** The device of an agent request, from the key of its TLS connection only. */
    public Caller caller(Object connectionCertificates) {
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Caller.Refused();
        }
        return storage.inOrganization(claim.get().organization(), Access.READ_ONLY,
                s -> switch (identity.check(s, claim.get(), false)) {
                    case AgentIdentity.Check.Refused r -> (Caller) new Caller.Refused();
                    case AgentIdentity.Check.Suspended x -> new Caller.Suspended();
                    case AgentIdentity.Check.Valid v -> v.suspectedCopy() ? new Caller.Copy()
                            : new Caller.Device(claim.get().organization(), v.device());
                });
    }

    /**
     * The release the heartbeat answer offers to a device, if any.
     *
     * @param platform what the agent reports, for example {@code windows-amd64}; without it nothing is offered
     */
    public Optional<Offer> offer(UUID device, String platform, String agentVersion) {
        if (platform == null) {
            return Optional.empty();
        }
        int dash = platform.indexOf('-');
        if (dash < 0) {
            return Optional.empty();
        }
        String os = platform.substring(0, dash);
        String arch = platform.substring(dash + 1);
        return storage.inPlatform(Access.READ_ONLY, s -> {
            List<Row> rolling = new ArrayList<>(s.query("SELECT id, version, stage, stage_started_at,"
                    + " downgrade_allowed FROM app.agent_release WHERE state = 'rolling' AND os = ? AND arch = ?",
                    os, arch));
            rolling.sort((a, b) -> compare(b.getString("version"), a.getString("version")));
            for (Row r : rolling) {
                String version = r.getString("version");
                int c = compare(version, agentVersion);
                if (c == 0 || (c < 0 && !Boolean.TRUE.equals(r.getBoolean("downgrade_allowed")))) {
                    continue;
                }
                UUID release = r.getUuid("id");
                Optional<Row> mine = s.queryOne("SELECT result FROM app.agent_release_device WHERE release_id = ?"
                        + " AND device_id = ?", release, device);
                if (mine.isPresent()) {
                    String result = mine.get().getString("result");
                    if (result == null || "installing".equals(result)) {
                        return Optional.of(new Offer(release, version));
                    }
                    continue; // refused, returned from, or confirmed already
                }
                if (inStage(s, release, device, r.getInteger("stage"), r.getInstant("stage_started_at"))) {
                    return Optional.of(new Offer(release, version));
                }
            }
            return Optional.empty();
        });
    }

    /** The signed description for a device; the first fetch counts the device for the current stage. */
    public AgentAnswer description(UUID device, UUID releaseId) {
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT id, state, stage, stage_started_at, repeated, key_id,"
                    + " encode(description, 'base64') AS description, encode(signature, 'base64') AS signature"
                    + " FROM app.agent_release WHERE id = ? FOR SHARE", releaseId);
            if (row.isEmpty() || "uploading".equals(row.get().getString("state"))) {
                return (AgentAnswer) new AgentAnswer.NotFound();
            }
            Row r = row.get();
            boolean known = s.queryOne("SELECT 1 AS one FROM app.agent_release_device WHERE release_id = ? AND"
                    + " device_id = ?", releaseId, device).isPresent();
            if (!known) {
                if (!"rolling".equals(r.getString("state"))
                        || !inStage(s, releaseId, device, r.getInteger("stage"), r.getInstant("stage_started_at"))) {
                    return new AgentAnswer.NotFound();
                }
                s.update("INSERT INTO app.agent_release_device (release_id, device_id, stage, repeated, fetched_at)"
                        + " VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING", releaseId, device, r.getInteger("stage"),
                        r.getBoolean("repeated"), now);
            }
            Base64.Encoder b64 = Base64.getEncoder();
            return new AgentAnswer.Description(r.getString("key_id"), b64.encodeToString(bytes(r, "description")),
                    b64.encodeToString(bytes(r, "signature")));
        });
    }

    /** Whether the server can take one more download now. */
    public boolean tryDownload() {
        return downloads.tryAcquire();
    }

    public void downloadDone() {
        downloads.release();
    }

    /** The size of the program file for a device that fetched the description, if it may download it. */
    public Optional<Long> packageSize(UUID device, UUID releaseId) {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("""
                SELECT r.size FROM app.agent_release r
                JOIN app.agent_release_device d ON d.release_id = r.id AND d.device_id = ?
                WHERE r.id = ? AND r.state IN ('registered', 'rolling', 'stopped')""", device, releaseId)
                .map(row -> row.getLong("size")));
    }

    /** Writes the program file part by part; each part is read in its own short transaction. */
    public void writePackage(UUID releaseId, long size, OutputStream out) throws IOException {
        int expected = parts(size);
        for (int part = 0; part < expected; part++) {
            int p = part;
            byte[] data = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT encode(data, 'base64') AS data FROM app.agent_release_part WHERE release_id = ?"
                    + " AND part = ?", releaseId, p)
                    .map(r -> bytes(r, "data")))
                    .orElseThrow(() -> new IOException("agent release: part missing"));
            out.write(data);
        }
        out.flush();
    }

    /**
     * Records what the device reports and adds a history entry for the organization. A failure may stop the release.
     */
    public AgentAnswer result(OrganizationId organization, UUID device, UUID releaseId,
            String result, String reason, String version) {
        if (result == null || !RESULTS.contains(result)) {
            return new AgentAnswer.Invalid("result");
        }
        String why = reason == null || reason.isEmpty() ? null : reason;
        if (why != null && (why.length() > 40 || !REASON.matcher(why).matches())) {
            return new AgentAnswer.Invalid("reason");
        }
        Instant now = clock.instant();
        Optional<String> releaseVersion = storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> release = s.queryOne("SELECT * FROM app.agent_release WHERE id = ? FOR UPDATE", releaseId);
            Optional<Row> mine = s.queryOne("SELECT result FROM app.agent_release_device WHERE release_id = ? AND"
                    + " device_id = ? FOR UPDATE", releaseId, device);
            if (release.isEmpty() || mine.isEmpty()) {
                return Optional.<String>empty();
            }
            String before = mine.get().getString("result");
            boolean change = before == null || ("installing".equals(before) && !"installing".equals(result));
            if (!change) {
                return Optional.of("");
            }
            s.update("UPDATE app.agent_release_device SET result = ?, reason = ?, answered_at = ? WHERE release_id = ?"
                    + " AND device_id = ?", result, why, now, releaseId, device);
            Row r = release.get();
            if (FAILURES.contains(result) && "rolling".equals(r.getString("state"))) {
                Counts c = counts(s, releaseId, r.getInstant("stage_started_at"), now);
                long failed = c.rolledBack() + c.refused();
                boolean limit = c.fetched() < SMALL_STAGE ? failed >= 1 : failed * 100 >= c.fetched() * FAILURE_PERCENT;
                if (limit) {
                    String text = "Stopped by the server: " + failed + " of " + c.fetched()
                            + " devices of the stage failed.";
                    stopNow(s, releaseId, text, now, "ClassGuard");
                    TreeMap<String, String> details = new TreeMap<>();
                    details.put("reason", text);
                    details.put("stage", r.getInteger("stage").toString());
                    audit.recordInPlatform(s, new AuditRecord(null, ActorKind.SYSTEM, null, "ClassGuard", null,
                            "agent.release_stopped", AuditResult.SUCCESS, "agent_release", releaseId, name(r),
                            details));
                }
            }
            return Optional.of(r.getString("version"));
        });
        if (releaseVersion.isEmpty()) {
            return new AgentAnswer.NotFound();
        }
        if (!releaseVersion.get().isEmpty()) {
            String summary = summary(releaseVersion.get(), result, why);
            storage.inOrganization(organization, Access.READ_WRITE, s -> s.update("INSERT INTO app.device_event"
                    + " (organization_id, id, device_id, occurred_at, type, summary) VALUES (?, ?, ?, ?, ?, ?)",
                    organization, UUID.randomUUID(), device, now, "agent_update_" + result, summary));
        }
        return new AgentAnswer.Saved();
    }

    /** The agent versions in use across organizations, for the operator (map 6.11): counts only. */
    public List<VersionCount> versionsInUse() {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query(
                "SELECT version, devices FROM lookup.agent_versions()").stream()
                .map(r -> new VersionCount(r.getString("version"), r.getLong("devices"))).toList());
    }

    // ------------------------------------------------------------------------------------------------ helpers

    static String summary(String version, String result, String reason) {
        return switch (result) {
            case "installing" -> "Agent " + version + " downloaded and verified; the computer restarts the agent"
                    + " into it.";
            case "confirmed" -> "Agent updated to " + version + "; the new version is working.";
            case "rolled_back" -> "Agent " + version + " did not work (" + reasonText(reason)
                    + "); the computer returned to the earlier version.";
            default -> "The computer refused agent " + version + " (" + reasonText(reason) + ").";
        };
    }

    private static String reasonText(String reason) {
        if (reason == null) {
            return "no reason given";
        }
        return switch (reason) {
            case "crashed" -> "it stopped again and again";
            case "no_heartbeat" -> "no heartbeat was accepted within 10 minutes";
            case "signature" -> "the signature does not verify with the built-in key";
            case "format" -> "the description is not understood";
            case "system" -> "it is for another system";
            case "older" -> "it is not newer";
            case "size", "checksum" -> "the downloaded file is not the signed one";
            default -> reason.replace('_', ' ');
        };
    }

    private void stopNow(StorageSession s, UUID id, String reason, Instant now, String by) {
        s.update("UPDATE app.agent_release SET state = 'stopped', stop_reason = ?, stopped_at = ?, changed_at = ?,"
                + " changed_by_name = ?, revision = revision + 1 WHERE id = ?", reason, now, now, by, id);
    }

    private boolean inStage(StorageSession s, UUID release, UUID device, int stage, Instant stageStarted) {
        if (bucket(release, device) < stage) {
            return true;
        }
        // Stage 5 takes at least one device: the first that asks while the stage has none.
        return stage == 5 && s.queryOne("SELECT 1 AS one FROM app.agent_release_device WHERE release_id = ?"
                + " AND fetched_at >= ? LIMIT 1", release, stageStarted).isEmpty();
    }

    /** 0 to 99 from SHA-256 of release and device: the same device stays in the same bucket of a release. */
    static int bucket(UUID release, UUID device) {
        ByteBuffer b = ByteBuffer.allocate(32);
        b.putLong(release.getMostSignificantBits()).putLong(release.getLeastSignificantBits())
                .putLong(device.getMostSignificantBits()).putLong(device.getLeastSignificantBits());
        byte[] h = sha256(b.array());
        long v = ((h[0] & 0xffL) << 24) | ((h[1] & 0xffL) << 16) | ((h[2] & 0xffL) << 8) | (h[3] & 0xffL);
        return (int) (v % 100);
    }

    private Counts counts(StorageSession s, UUID release, Instant since, Instant now) {
        Row r = s.queryOne("""
                SELECT count(*) AS fetched,
                       count(*) FILTER (WHERE result = 'installing') AS installing,
                       count(*) FILTER (WHERE result = 'confirmed') AS confirmed,
                       count(*) FILTER (WHERE result = 'rolled_back') AS rolled_back,
                       count(*) FILTER (WHERE result = 'refused') AS refused,
                       count(*) FILTER (WHERE result IS NULL AND fetched_at < ?) AS no_answer
                FROM app.agent_release_device WHERE release_id = ? AND fetched_at >= ?""",
                now.minus(NO_ANSWER_AFTER), release, since == null ? Instant.EPOCH : since).orElseThrow();
        return new Counts(r.getLong("fetched"), r.getLong("installing"), r.getLong("confirmed"),
                r.getLong("rolled_back"), r.getLong("refused"), r.getLong("no_answer"));
    }

    private Release release(StorageSession s, Row r) {
        UUID id = r.getUuid("id");
        Instant now = clock.instant();
        long size = r.getLong("size");
        long stored = s.queryOne("SELECT count(*) AS n FROM app.agent_release_part WHERE release_id = ?", id)
                .map(x -> x.getLong("n")).orElse(0L);
        Instant started = r.getInstant("stage_started_at");
        Counts stage = started == null ? new Counts(0, 0, 0, 0, 0, 0) : counts(s, id, started, now);
        Counts total = counts(s, id, Instant.EPOCH, now);
        int st = r.getInteger("stage");
        Instant next = st == 5 && started != null ? started.plus(FIRST_STAGE_TIME) : null;
        return new Release(id, r.getString("version"), r.getString("os"), r.getString("arch"),
                r.getString("key_id"), size, r.getString("sha256"), Boolean.TRUE.equals(r.getBoolean(
                "downgrade_allowed")), r.getString("notes"), r.getString("state"), st, started,
                Boolean.TRUE.equals(r.getBoolean("repeated")), r.getString("stop_reason"), r.getInstant("stopped_at"),
                r.getInstant("created_at"), r.getString("created_by_name"), r.getLong("revision"), parts(size),
                (int) stored, stage, total, next);
    }

    static int parts(long size) {
        return (int) ((size + PART_SIZE - 1) / PART_SIZE);
    }

    /**
     * Reads a description with the agent's rules.
     *
     * @throws IllegalArgumentException when it is not acceptable
     */
    static Description parse(byte[] data) {
        Map<?, ?> fields;
        try {
            fields = JSON.readValue(data, Map.class);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("not JSON");
        }
        if (fields == null) {
            throw new IllegalArgumentException("not an object");
        }
        Set<Object> optional = Set.of();
        if (fields.get("optional") != null) {
            if (!(fields.get("optional") instanceof List<?> list) || !list.stream().allMatch(String.class::isInstance)) {
                throw new IllegalArgumentException("optional");
            }
            optional = Set.copyOf(list);
        }
        for (Object name : fields.keySet()) {
            if (!KNOWN.contains(name) && !optional.contains(name)) {
                throw new IllegalArgumentException("unknown field " + name);
            }
        }
        if (!(fields.get("format") instanceof Integer format) || format != 1) {
            throw new IllegalArgumentException("format");
        }
        String version = string(fields, "version", VERSION);
        String os = string(fields, "os", NAME);
        String arch = string(fields, "arch", NAME);
        String sha = string(fields, "sha256", SHA);
        Object size = fields.get("size");
        if (!(size instanceof Integer || size instanceof Long)) {
            throw new IllegalArgumentException("size");
        }
        long length = ((Number) size).longValue();
        if (length <= 0 || length > MAX_SIZE) {
            throw new IllegalArgumentException("size");
        }
        Object downgrade = fields.get("downgradeAllowed");
        if (downgrade != null && !(downgrade instanceof Boolean)) {
            throw new IllegalArgumentException("downgradeAllowed");
        }
        return new Description(version, os, arch, length, sha, Boolean.TRUE.equals(downgrade));
    }

    private static String string(Map<?, ?> fields, String name, Pattern pattern) {
        if (!(fields.get(name) instanceof String value) || !pattern.matcher(value).matches()) {
            throw new IllegalArgumentException(name);
        }
        return value;
    }

    /** Orders MAJOR.MINOR.PATCH; a value of another form is below every version. */
    static int compare(String a, String b) {
        int[] va = version(a);
        int[] vb = version(b);
        if (va == null || vb == null) {
            return va == null ? (vb == null ? 0 : -1) : 1;
        }
        for (int i = 0; i < 3; i++) {
            if (va[i] != vb[i]) {
                return Integer.compare(va[i], vb[i]);
            }
        }
        return 0;
    }

    private static int[] version(String v) {
        if (v == null) {
            return null;
        }
        var m = VERSION.matcher(v);
        if (!m.matches()) {
            return null;
        }
        return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))};
    }

    static boolean verify(byte[] rawKey, byte[] data, byte[] signature) {
        PublicKey key = publicKey(rawKey);
        if (key == null) {
            return false;
        }
        try {
            Signature v = Signature.getInstance("Ed25519");
            v.initVerify(key);
            v.update(data);
            return v.verify(signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    private static PublicKey publicKey(byte[] raw) {
        byte[] encoded = new byte[ED25519_PREFIX.length + raw.length];
        System.arraycopy(ED25519_PREFIX, 0, encoded, 0, ED25519_PREFIX.length);
        System.arraycopy(raw, 0, encoded, ED25519_PREFIX.length, raw.length);
        try {
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            return null;
        }
    }

    private static String reason(String reason) {
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty() || why.length() > 500 || why.chars().anyMatch(Character::isISOControl)) {
            return null;
        }
        return why;
    }

    private static byte[] decode(String base64) {
        if (base64 == null) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** A bytea column read as {@code encode(column, 'base64')} (the storage passes no byte arrays). */
    private static byte[] bytes(Row r, String column) {
        return Base64.getMimeDecoder().decode(r.getString(column));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] sha256(byte[] data) {
        return sha256().digest(data);
    }

    private static String name(String version, String os, String arch) {
        return version + " " + os + "/" + arch;
    }

    private static String name(Row r) {
        return name(r.getString("version"), r.getString("os"), r.getString("arch"));
    }

    private static TreeMap<String, String> details(Description d, String keyId) {
        TreeMap<String, String> m = new TreeMap<>();
        m.put("version", d.version());
        m.put("system", d.os() + "/" + d.arch());
        m.put("size", Long.toString(d.size()));
        m.put("sha256", d.sha256());
        m.put("key_id", keyId);
        if (d.downgradeAllowed()) {
            m.put("downgrade_allowed", "true");
        }
        return m;
    }

    private static AuditRecord record(OperatorActor actor, String action, String targetKind, UUID targetId,
            String targetName, TreeMap<String, String> details) {
        return new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(), actor.operatorName(),
                actor.networkAddress(), action, AuditResult.SUCCESS, targetKind, targetId, targetName, details);
    }
}
