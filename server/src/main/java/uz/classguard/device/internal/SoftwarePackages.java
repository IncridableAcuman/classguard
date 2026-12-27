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
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Semaphore;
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
 * Software packages of an organization (map 9.7 to 9.12, D-258): program installers that its computers install
 * through signed device tasks ({@link DeviceTasks#software}).
 * <ul>
 * <li>A holder of {@code device.manage} uploads a package in parts of 512 KiB (at most {@link #MAX_SIZE}): a Windows
 * Installer file ({@code .msi}, installed with {@code msiexec /i <file> /qn /norestart}) or a program file
 * ({@code .exe}) with one of the fixed silent switches ({@code nsis} {@code /S}, {@code inno}
 * {@code /VERYSILENT /SUPPRESSMSGBOXES /NORESTART}, {@code quiet} {@code /quiet /norestart}); never free arguments.
 * Completing checks that every part is there and the file starts like its type, then records the SHA-256, which the
 * signed install task carries so the agent refuses any other file.</li>
 * <li>{@code programName} is the name the program has in the Windows list of installed programs; with it, the package
 * can also be removed from computers.</li>
 * <li>Archiving hides a package from new deployments; tasks already created keep it.</li>
 * <li>The agent downloads a package only while its device has an open install task for it.</li>
 * </ul>
 * <li>D-269: a package may also be a plain file ({@code fileType} {@code file}, {@link #startFile}): a device task of
 * kind {@code file} writes it under its name into the fixed ClassGuard folder of the computer.</li>
 * {@code device.read} lists the packages. Every change writes one audit record.
 */
public class SoftwarePackages {

    public static final long MAX_SIZE = 128L << 20;
    public static final int PART_SIZE = 1 << 19;
    public static final Set<String> SILENT = Set.of("msi", "nsis", "inno", "quiet");
    private static final byte[] MSI_START = HexFormat.of().parseHex("d0cf11e0a1b11ae1");
    private static final byte[] EXE_START = {'M', 'Z'};

    public record Package(UUID id, String name, String version, String fileType, String silent, String programName,
            long size, String sha256, String state, Instant createdAt, String createdByName, Instant readyAt,
            Instant archivedAt, int partsExpected, int partsStored) {

        public String fileName() {
            if ("file".equals(fileType)) {
                return name;
            }
            String base = (name + "-" + version).replaceAll("[^A-Za-z0-9._-]+", "_");
            return base + "." + fileType;
        }
    }

    public sealed interface Change {
        record Done(Package pkg) implements Change {
        }

        record NotFound() implements Change {
        }

        record Conflict(String code) implements Change {
        }

        record Invalid(String field) implements Change {
        }
    }

    /** What the agent may download. */
    public sealed interface Download {
        record File(Package pkg) implements Download {
        }

        record NotFound() implements Download {
        }

        record Refused() implements Download {
        }

        record Busy() implements Download {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final AgentIdentity identity;
    private final Clock clock;
    private final Semaphore downloads;

    public SoftwarePackages(Storage storage, AuditLog audit, AuditStorageState storageState, AgentIdentity identity,
            Clock clock, int parallelDownloads) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.identity = identity;
        this.clock = clock;
        this.downloads = new Semaphore(parallelDownloads);
    }

    /** The packages that are not archived, newest first, and the archived ones after them. */
    public List<Package> list(ConsolePrincipal reader) {
        OrganizationId org = organization(reader, "device.read");
        return storage.inOrganization(org, Access.READ_ONLY, s -> s.query(SELECT
                + " ORDER BY p.archived_at IS NOT NULL, p.created_at DESC, p.id").stream()
                .map(SoftwarePackages::pkg).toList());
    }

    public Optional<Package> get(ConsolePrincipal reader, UUID id) {
        OrganizationId org = organization(reader, "device.read");
        return storage.inOrganization(org, Access.READ_ONLY, s -> find(s, id));
    }

    /** Starts an upload: name, version, file name (its extension gives the type), silent switches, program name. */
    public Change start(ConsolePrincipal actor, String name, String version, String fileName, String silent,
            String programName, Long size, String requestId, String address) {
        OrganizationId org = organization(actor, "device.manage");
        String n = text(name, 100);
        if (n == null) {
            return new Change.Invalid("name");
        }
        String v = text(version, 50);
        if (v == null) {
            return new Change.Invalid("version");
        }
        String lower = fileName == null ? "" : fileName.strip().toLowerCase(Locale.ROOT);
        String type = lower.endsWith(".msi") ? "msi" : lower.endsWith(".exe") ? "exe" : null;
        if (type == null) {
            return new Change.Invalid("fileName");
        }
        String sw = "msi".equals(type) ? "msi" : silent;
        if (sw == null || !SILENT.contains(sw) || ("exe".equals(type) && "msi".equals(sw))) {
            return new Change.Invalid("silent");
        }
        String program = programName == null || programName.isBlank() ? null : text(programName, 200);
        if (programName != null && !programName.isBlank() && program == null) {
            return new Change.Invalid("programName");
        }
        if (size == null || size < 2 || size > MAX_SIZE) {
            return new Change.Invalid("size");
        }
        storageState.refuseOrdinaryChange();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            if (s.queryOne("SELECT id FROM app.software_package WHERE lower(name) = lower(?) AND lower(version) ="
                    + " lower(?) AND archived_at IS NULL", n, v).isPresent()) {
                return (Change) new Change.Conflict("name_used");
            }
            s.update("INSERT INTO app.software_package (organization_id, id, name, version, file_type, silent,"
                    + " program_name, size, state, created_at, created_by_name) VALUES (?, ?, ?, ?, ?, ?, ?, ?,"
                    + " 'uploading', ?, ?)", org, id, n, v, type, sw, program, size, now, actorName(actor));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("version", v);
            details.put("type", type);
            details.put("size", Long.toString(size));
            record(s, actor, requestId, address, "software.upload_started", id, n, details);
            return new Change.Done(find(s, id).orElseThrow());
        });
    }

    /** Names Windows keeps for devices; no file may have them, with or without an extension. */
    private static final java.util.regex.Pattern RESERVED = java.util.regex.Pattern.compile(
            "(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?");

    /** A file name that is safe on Windows and Linux: no folder, no reserved name, no leading dot or trailing dot. */
    public static String safeFileName(String value) {
        String n = text(value, 100);
        if (n == null || n.matches(".*[\\\\/:*?\"<>|].*") || n.startsWith(".") || n.endsWith(".")
                || n.endsWith(" ") || RESERVED.matcher(n).matches()) {
            return null;
        }
        return n;
    }

    /** D-269: starts the upload of a plain file for computers; its name is the file name on the computer. */
    public Change startFile(ConsolePrincipal actor, String fileName, Long size, String requestId, String address) {
        OrganizationId org = organization(actor, "device.manage");
        String n = safeFileName(fileName);
        if (n == null) {
            return new Change.Invalid("fileName");
        }
        if (size == null || size < 1 || size > MAX_SIZE) {
            return new Change.Invalid("size");
        }
        storageState.refuseOrdinaryChange();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            if (s.queryOne("SELECT id FROM app.software_package WHERE lower(name) = lower(?) AND file_type = 'file'"
                    + " AND archived_at IS NULL", n).isPresent()) {
                return (Change) new Change.Conflict("name_used");
            }
            s.update("INSERT INTO app.software_package (organization_id, id, name, file_type, size, state, created_at,"
                    + " created_by_name) VALUES (?, ?, ?, 'file', ?, 'uploading', ?, ?)", org, id, n, size, now,
                    actorName(actor));
            TreeMap<String, String> details = new TreeMap<>();
            details.put("type", "file");
            details.put("size", Long.toString(size));
            record(s, actor, requestId, address, "software.upload_started", id, n, details);
            return new Change.Done(find(s, id).orElseThrow());
        });
    }

    /** Stores one part (base64) of a package being uploaded. */
    public Change storePart(ConsolePrincipal actor, UUID id, int part, String data) {
        OrganizationId org = organization(actor, "device.manage");
        byte[] raw = decode(data);
        if (raw == null || raw.length == 0 || raw.length > PART_SIZE) {
            return new Change.Invalid("data");
        }
        storageState.refuseOrdinaryChange();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT state, size FROM app.software_package WHERE id = ? FOR UPDATE", id);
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
            s.update("INSERT INTO app.software_package_part (organization_id, package_id, part, data)"
                    + " VALUES (?, ?, ?, decode(?, 'base64')) ON CONFLICT (organization_id, package_id, part)"
                    + " DO UPDATE SET data = excluded.data", org, id, part, Base64.getEncoder().encodeToString(raw));
            return new Change.Done(null);
        });
    }

    /** Checks the stored file and makes the package ready for deployment. */
    public Change complete(ConsolePrincipal actor, UUID id, String requestId, String address) {
        OrganizationId org = organization(actor, "device.manage");
        storageState.refuseOrdinaryChange();
        Optional<Row> row = storage.inOrganization(org, Access.READ_ONLY, s -> s.queryOne(
                "SELECT * FROM app.software_package WHERE id = ?", id));
        if (row.isEmpty()) {
            return new Change.NotFound();
        }
        if (!"uploading".equals(row.get().getString("state"))) {
            return new Change.Conflict("state_conflict");
        }
        long size = row.get().getLong("size");
        String fileType = row.get().getString("file_type");
        // A plain file (D-269) may hold anything; the agent only writes it, never runs it.
        byte[] start = "msi".equals(fileType) ? MSI_START : "exe".equals(fileType) ? EXE_START : new byte[0];
        MessageDigest digest = sha256();
        boolean recognized = false;
        for (int part = 0; part < parts(size); part++) {
            int p = part;
            Optional<byte[]> data = storage.inOrganization(org, Access.READ_ONLY, s -> s.queryOne(
                    "SELECT encode(data, 'base64') AS data FROM app.software_package_part WHERE package_id = ?"
                    + " AND part = ?", id, p).map(r -> Base64.getMimeDecoder().decode(r.getString("data"))));
            if (data.isEmpty()) {
                return new Change.Conflict("parts_missing");
            }
            if (part == 0) {
                recognized = data.get().length >= start.length
                        && Arrays.equals(Arrays.copyOf(data.get(), start.length), start);
            }
            digest.update(data.get());
        }
        if (!recognized) {
            storage.inOrganization(org, Access.READ_WRITE, s -> s.update(
                    "DELETE FROM app.software_package_part WHERE package_id = ?", id));
            return new Change.Conflict("msi".equals(row.get().getString("file_type")) ? "not_msi" : "not_exe");
        }
        String sha = HexFormat.of().formatHex(digest.digest());
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            Optional<Row> locked = s.queryOne("SELECT state, name FROM app.software_package WHERE id = ? FOR UPDATE",
                    id);
            if (locked.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (!"uploading".equals(locked.get().getString("state"))) {
                return new Change.Conflict("state_conflict");
            }
            s.update("UPDATE app.software_package SET state = 'ready', sha256 = ?, ready_at = ? WHERE id = ?", sha,
                    now, id);
            TreeMap<String, String> details = new TreeMap<>();
            details.put("sha256", sha);
            details.put("size", Long.toString(size));
            record(s, actor, requestId, address, "software.package_ready", id, locked.get().getString("name"),
                    details);
            return new Change.Done(find(s, id).orElseThrow());
        });
    }

    /** Archives a ready package (no new deployments) or deletes an upload that was not finished. */
    public Change archive(ConsolePrincipal actor, UUID id, String requestId, String address) {
        OrganizationId org = organization(actor, "device.manage");
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant();
        return storage.inOrganization(org, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT state, name, archived_at FROM app.software_package WHERE id = ?"
                    + " FOR UPDATE", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            if (row.get().getInstant("archived_at") != null) {
                return new Change.Conflict("state_conflict");
            }
            String name = row.get().getString("name");
            if ("uploading".equals(row.get().getString("state"))) {
                s.update("DELETE FROM app.software_package WHERE id = ?", id);
                record(s, actor, requestId, address, "software.upload_deleted", id, name, new TreeMap<>());
                return new Change.Done(null);
            }
            s.update("UPDATE app.software_package SET archived_at = ? WHERE id = ?", now, id);
            record(s, actor, requestId, address, "software.package_archived", id, name, new TreeMap<>());
            return new Change.Done(find(s, id).orElseThrow());
        });
    }

    // ---------------------------------------------------------------- agent

    /**
     * The package for the agent of the connection: only a ready package for which its device has an open install
     * or file task (waiting or delivered, not expired).
     */
    public Download forAgent(Object connectionCertificates, UUID id) {
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Download.Refused();
        }
        Instant now = clock.instant();
        // The identity check records the contact, so the transaction writes.
        return storage.inOrganization(claim.get().organization(), Access.READ_WRITE, s -> {
            if (!(identity.check(s, claim.get(), false) instanceof AgentIdentity.Check.Valid v)) {
                return (Download) new Download.Refused();
            }
            boolean open = s.queryOne("SELECT 1 FROM app.device_task WHERE device_id = ? AND package_id = ?"
                    + " AND kind IN ('install', 'file') AND state IN ('waiting', 'delivered') AND expires_at > ? LIMIT 1",
                    v.device(), id, now).isPresent();
            Optional<Package> pkg = find(s, id);
            if (!open || pkg.isEmpty() || !"ready".equals(pkg.get().state())) {
                return new Download.NotFound();
            }
            return new Download.File(pkg.get());
        });
    }

    public boolean tryDownload() {
        return downloads.tryAcquire();
    }

    public void downloadDone() {
        downloads.release();
    }

    /** Writes the package part by part; each part is read in its own short transaction of the organization. */
    public void write(OrganizationId org, Package pkg, OutputStream out) throws IOException {
        for (int part = 0; part < parts(pkg.size()); part++) {
            int p = part;
            byte[] data = storage.inOrganization(org, Access.READ_ONLY, s -> s.queryOne(
                    "SELECT encode(data, 'base64') AS data FROM app.software_package_part WHERE package_id = ?"
                    + " AND part = ?", pkg.id(), p).map(r -> Base64.getMimeDecoder().decode(r.getString("data"))))
                    .orElseThrow(() -> new IOException("software package: part missing"));
            out.write(data);
        }
        out.flush();
    }

    /** The organization of the agent's connection, for {@link #write}. */
    public Optional<OrganizationId> organizationOf(Object connectionCertificates) {
        return identity.claim(connectionCertificates).map(AgentIdentity.Claim::organization);
    }

    // ---------------------------------------------------------------- helpers

    private static final String SELECT = "SELECT p.*, (SELECT count(*) FROM app.software_package_part x"
            + " WHERE x.organization_id = p.organization_id AND x.package_id = p.id) AS stored"
            + " FROM app.software_package p";

    static Optional<Package> find(StorageSession s, UUID id) {
        return s.queryOne(SELECT + " WHERE p.id = ?", id).map(SoftwarePackages::pkg);
    }

    static int parts(long size) {
        return (int) ((size + PART_SIZE - 1) / PART_SIZE);
    }

    private static Package pkg(Row r) {
        long size = r.getLong("size");
        return new Package(r.getUuid("id"), r.getString("name"), r.getString("version"), r.getString("file_type"),
                r.getString("silent"), r.getString("program_name"), size, r.getString("sha256"), r.getString("state"),
                r.getInstant("created_at"), r.getString("created_by_name"), r.getInstant("ready_at"),
                r.getInstant("archived_at"), parts(size), r.getLong("stored").intValue());
    }

    /** A trimmed single-line text of 1 to {@code max} characters, or {@code null}. */
    static String text(String value, int max) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (v.isEmpty() || v.length() > max || v.chars().anyMatch(Character::isISOControl)) {
            return null;
        }
        return v;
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

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private void record(StorageSession s, ConsolePrincipal actor, String requestId, String address, String action,
            UUID id, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, actor.actor(), actor.actorName(),
                address, action, AuditResult.SUCCESS, "software_package", id, name, details));
    }

    private static String actorName(ConsolePrincipal p) {
        String name = p.actorName() == null || p.actorName().isBlank() ? "?" : p.actorName();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("software packages: not a user with " + permission);
        }
        return p.organization();
    }
}
