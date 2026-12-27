package uz.classguard.device.internal;

import java.io.IOException;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * The Windows installer of this server (map 6.4, D-177, D-176). The Platform Operator builds the MSI with
 * {@code agent/packaging/windows/build-msi.sh} (server name, certificate authority, rules key and update keys built in)
 * and uploads it here in parts; once its size and SHA-256 are checked and it starts like a Windows Installer file, it
 * replaces the earlier one. Organization users who may enroll computers ({@code device.enroll}) download it and run it
 * with a room code: {@code msiexec /i ClassGuardAgent-x.y.z.msi /qn ROOMCODE=...}. The package holds no secret (the
 * room code is given at installation), so any such user may download it.
 */
public class AgentInstallers {

    public static final long MAX_SIZE = 64L << 20;
    public static final int PART_SIZE = 1 << 19;
    /** The first bytes of every Windows Installer file (an OLE compound file). */
    private static final byte[] MSI_START = HexFormat.of().parseHex("d0cf11e0a1b11ae1");
    /** Windows Installer product versions: major and minor at most 255, build at most 65535. */
    private static final Pattern VERSION = Pattern.compile("(0|[1-9][0-9]{0,2})\\.(0|[1-9][0-9]{0,2})\\.(0|[1-9][0-9]{0,4})");

    public record Installer(UUID id, String version, long size, String sha256, String notes, String state,
            Instant createdAt, String createdByName, Instant readyAt, int partsExpected, int partsStored) {

        public String fileName() {
            return "ClassGuardAgent-" + version + ".msi";
        }
    }

    public sealed interface Change {
        record Done(Installer installer) implements Change {
        }

        record NotFound() implements Change {
        }

        record Conflict(String code) implements Change {
        }

        record Invalid(String field) implements Change {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;
    private final Semaphore downloads;

    public AgentInstallers(Storage storage, AuditLog audit, AuditStorageState storageState, Clock clock,
            int parallelDownloads) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
        this.downloads = new Semaphore(parallelDownloads);
    }

    /** Every installer, the ready one first: at most one ready and the uploads not finished. */
    public List<Installer> list() {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query("""
                SELECT i.*, (SELECT count(*) FROM app.agent_installer_part p WHERE p.installer_id = i.id) AS stored
                  FROM app.agent_installer i ORDER BY i.state = 'ready' DESC, i.created_at DESC""")
                .stream().map(AgentInstallers::installer).toList());
    }

    /** The installer organization users download, if one is ready. */
    public Optional<Installer> ready() {
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("""
                SELECT i.*, (SELECT count(*) FROM app.agent_installer_part p WHERE p.installer_id = i.id) AS stored
                  FROM app.agent_installer i WHERE i.state = 'ready'""")
                .map(AgentInstallers::installer));
    }

    /** Starts an upload of a new installer: its version, size and optional notes. */
    public Change start(String version, Long size, String notes, OperatorActor actor) {
        Matcher m = version == null ? null : VERSION.matcher(version);
        if (m == null || !m.matches() || Integer.parseInt(m.group(1)) > 255 || Integer.parseInt(m.group(2)) > 255
                || Integer.parseInt(m.group(3)) > 65535) {
            return new Change.Invalid("version");
        }
        if (size == null || size < MSI_START.length || size > MAX_SIZE) {
            return new Change.Invalid("size");
        }
        String note = notes == null || notes.isBlank() ? null : notes.strip();
        if (note != null && (note.length() > 500 || note.chars().anyMatch(c -> Character.isISOControl(c)
                && c != '\n'))) {
            return new Change.Invalid("notes");
        }
        storageState.refuseOrdinaryChange();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            s.update("""
                    INSERT INTO app.agent_installer (id, version, size, notes, state, created_at, created_by_name)
                    VALUES (?, ?, ?, ?, 'uploading', ?, ?)""", id, version, size, note, now, actor.operatorName());
            return (Change) new Change.Done(get(s, id));
        });
    }

    /** Stores one part (base64) of an installer being uploaded. */
    public Change storePart(UUID id, int part, String data) {
        byte[] raw = decode(data);
        if (raw == null || raw.length == 0 || raw.length > PART_SIZE) {
            return new Change.Invalid("data");
        }
        storageState.refuseOrdinaryChange();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT state, size FROM app.agent_installer WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (!"uploading".equals(row.get().getString("state"))) {
                return new Change.Conflict("state_conflict");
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
                    INSERT INTO app.agent_installer_part (installer_id, part, data) VALUES (?, ?, decode(?, 'base64'))
                    ON CONFLICT (installer_id, part) DO UPDATE SET data = excluded.data""", id, part,
                    Base64.getEncoder().encodeToString(raw));
            return new Change.Done(null);
        });
    }

    /**
     * Checks the stored file (every part there, a Windows Installer file) and makes it the installer organizations
     * download; the earlier ready installer is deleted.
     */
    public Change complete(UUID id, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        Optional<Row> row = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT * FROM app.agent_installer WHERE id = ?", id));
        if (row.isEmpty()) {
            return new Change.NotFound();
        }
        if (!"uploading".equals(row.get().getString("state"))) {
            return new Change.Conflict("state_conflict");
        }
        long size = row.get().getLong("size");
        int expected = parts(size);
        MessageDigest digest = sha256();
        boolean msi = false;
        for (int part = 0; part < expected; part++) {
            int p = part;
            Optional<byte[]> data = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT encode(data, 'base64') AS data FROM app.agent_installer_part WHERE installer_id = ?"
                    + " AND part = ?", id, p).map(r -> bytes(r, "data")));
            if (data.isEmpty()) {
                return new Change.Conflict("parts_missing");
            }
            if (part == 0) {
                msi = data.get().length >= MSI_START.length
                        && Arrays.equals(Arrays.copyOf(data.get(), MSI_START.length), MSI_START);
            }
            digest.update(data.get());
        }
        if (!msi) {
            storage.inPlatform(Access.READ_WRITE, s -> s.update(
                    "DELETE FROM app.agent_installer_part WHERE installer_id = ?", id));
            return new Change.Conflict("not_msi");
        }
        String sha = HexFormat.of().formatHex(digest.digest());
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> locked = s.queryOne("SELECT * FROM app.agent_installer WHERE id = ? FOR UPDATE", id);
            if (locked.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (!"uploading".equals(locked.get().getString("state"))) {
                return new Change.Conflict("state_conflict");
            }
            s.update("DELETE FROM app.agent_installer WHERE state = 'ready'");
            s.update("UPDATE app.agent_installer SET state = 'ready', sha256 = ?, ready_at = ? WHERE id = ?", sha, now,
                    id);
            TreeMap<String, String> details = new TreeMap<>(Map.of("version", locked.get().getString("version"),
                    "size", Long.toString(size), "sha256", sha));
            audit.recordInPlatform(s, record(actor, "agent.installer_uploaded", id,
                    locked.get().getString("version"), details));
            return new Change.Done(get(s, id));
        });
    }

    /** Deletes an installer: an upload not finished, or the ready one (then organizations have none). */
    public Change delete(UUID id, OperatorActor actor) {
        storageState.refuseOrdinaryChange();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT * FROM app.agent_installer WHERE id = ? FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            s.update("DELETE FROM app.agent_installer WHERE id = ?", id);
            audit.recordInPlatform(s, record(actor, "agent.installer_deleted", id, row.get().getString("version"),
                    new TreeMap<>(Map.of("state", row.get().getString("state")))));
            return new Change.Done(null);
        });
    }

    public boolean tryDownload() {
        return downloads.tryAcquire();
    }

    public void downloadDone() {
        downloads.release();
    }

    /** Writes the ready installer part by part; each part is read in its own short transaction. */
    public void write(Installer installer, OutputStream out) throws IOException {
        int expected = parts(installer.size());
        for (int part = 0; part < expected; part++) {
            int p = part;
            byte[] data = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT encode(data, 'base64') AS data FROM app.agent_installer_part WHERE installer_id = ?"
                    + " AND part = ?", installer.id(), p).map(r -> bytes(r, "data")))
                    .orElseThrow(() -> new IOException("agent installer: part missing"));
            out.write(data);
        }
        out.flush();
    }

    static int parts(long size) {
        return (int) ((size + PART_SIZE - 1) / PART_SIZE);
    }

    private static Installer get(uz.classguard.platform.api.StorageSession s, UUID id) {
        return s.queryOne("""
                SELECT i.*, (SELECT count(*) FROM app.agent_installer_part p WHERE p.installer_id = i.id) AS stored
                  FROM app.agent_installer i WHERE i.id = ?""", id).map(AgentInstallers::installer).orElseThrow();
    }

    private static Installer installer(Row r) {
        long size = r.getLong("size");
        return new Installer(r.getUuid("id"), r.getString("version"), size, r.getString("sha256"),
                r.getString("notes"), r.getString("state"), r.getInstant("created_at"),
                r.getString("created_by_name"), r.getInstant("ready_at"), parts(size),
                r.getLong("stored").intValue());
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

    private static AuditRecord record(OperatorActor actor, String action, UUID targetId, String version,
            TreeMap<String, String> details) {
        return new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(), actor.operatorName(),
                actor.networkAddress(), action, AuditResult.SUCCESS, "agent_installer", targetId,
                "ClassGuardAgent-" + version + ".msi", details);
    }
}
