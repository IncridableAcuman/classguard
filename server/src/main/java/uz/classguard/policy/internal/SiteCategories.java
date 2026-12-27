package uz.classguard.policy.internal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * Site categories (map 8.6, D-263) from the open UT1 lists (Université Toulouse Capitole, CC BY-SA 4.0).
 * <ul>
 * <li>A fixed catalog ({@link #CATALOG}) names the categories a rule set may block, each with the UT1 folder it is
 * taken from.</li>
 * <li>The Platform Operator ({@code release.manage}) uploads a category's file in parts: the UT1 {@code domains} file,
 * plain or gzip, or the category's {@code .tar.gz} as UT1 publishes it (its {@code domains} member is read). On
 * completion every valid domain (lower case, at least two labels, no address) becomes the first 8 bytes of its SHA-256;
 * they are sorted as unsigned numbers without repeats into the category's list
 * ({@code "CGCAT001"}, the count as 4 bytes, then 8 bytes each, big-endian), which replaces the earlier one. The
 * domains themselves are not kept.</li>
 * <li>The signed rules name, for every category of a rule set that has a list, its SHA-256 and count
 * ({@code categoryLists}); the agent downloads the list ({@code GET /agent/v1/site-categories/{id}}), checks the
 * SHA-256 and blocks a name when the hash of the name or of one of its parent domains is in the list, in its DNS
 * filter only (D-261): the lists are far too long for browser policies.</li>
 * </ul>
 */
public class SiteCategories implements AutoCloseable {

    /** One category of the catalog: its id, the UT1 folder and the English name the console translates. */
    public record Category(String id, String source, String name) {
    }

    public static final List<Category> CATALOG = List.of(
            new Category("adult", "adult", "Adult content"),
            new Category("gambling", "gambling", "Gambling"),
            new Category("games", "games", "Games"),
            new Category("social_networks", "social_networks", "Social networks"),
            new Category("chat", "chat", "Chat and messengers"),
            new Category("dating", "dating", "Dating"),
            new Category("audio_video", "audio-video", "Audio and video"),
            new Category("shopping", "shopping", "Shopping"),
            new Category("ads", "publicite", "Advertising"),
            new Category("malware", "malware", "Malware"),
            new Category("phishing", "phishing", "Phishing"),
            new Category("cryptojacking", "cryptojacking", "Cryptocurrency mining"),
            new Category("vpn", "vpn", "VPN and proxies"),
            new Category("redirector", "redirector", "Anonymizers and redirectors"),
            new Category("warez", "warez", "Pirated software"),
            new Category("drugs", "drogue", "Drugs"),
            new Category("violence", "agressif", "Violence and hate"));

    public static final String ATTRIBUTION = "Category lists: UT1 blacklists, Université Toulouse Capitole, CC BY-SA 4.0";
    public static final long MAX_UPLOAD = 256L << 20;
    public static final int PART_SIZE = 1 << 20;
    public static final int MAX_DOMAINS = 10_000_000;
    static final byte[] MAGIC = "CGCAT001".getBytes(StandardCharsets.US_ASCII);
    static final Duration FRESH = Duration.ofMinutes(1);
    private static final Pattern DOMAIN = Pattern.compile(
            "(?=.{4,253}$)([a-z0-9_]([a-z0-9_-]{0,61}[a-z0-9_])?\\.)+[a-z]([a-z0-9-]{0,61}[a-z0-9])?");

    /** The Platform Operator who changes the lists, for the audit record. */
    public record Operator(UUID operatorId, String operatorName, String networkAddress, String requestId) {
    }

    /** A category's list that agents can download. */
    public record Ready(String category, int domains, long size, String sha256, Instant importedAt,
            String importedByName) {
    }

    /** An upload not finished. */
    public record Upload(UUID id, String category, long size, int partsExpected, int partsStored, Instant createdAt,
            String createdByName) {
    }

    public sealed interface Change {
        record Started(Upload upload) implements Change {
        }

        record Imported(Ready list) implements Change {
        }

        record Stored() implements Change {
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
    private final AgentIdentity identity;
    private final Clock clock;
    private final Semaphore downloads = new Semaphore(8);
    private volatile Map<String, Ready> snapshot;
    private volatile Instant snapshotAt = Instant.EPOCH;

    public SiteCategories(Storage storage, AuditLog audit, AuditStorageState storageState, AgentIdentity identity,
            Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.identity = identity;
        this.clock = clock;
    }

    public static Optional<Category> find(String id) {
        return CATALOG.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    /** The category lists that exist now (read at most every minute; at once after a change on this server). */
    public Map<String, Ready> ready() {
        Map<String, Ready> current = snapshot;
        if (current == null || Duration.between(snapshotAt, clock.instant()).compareTo(FRESH) > 0) {
            current = storage.inPlatform(Access.READ_ONLY, s -> {
                Map<String, Ready> m = new LinkedHashMap<>();
                for (Row r : s.query("SELECT * FROM app.site_category_list ORDER BY category")) {
                    m.put(r.getString("category"), ready(r));
                }
                return Map.copyOf(m);
            });
            snapshot = current;
            snapshotAt = clock.instant();
        }
        return current;
    }

    /**
     * The lists as last read, without reading: for the signed rules, which are built inside an organization's
     * transaction. Kept fresh by {@link #refreshEvery} and reloaded after a change on this server.
     */
    public Map<String, Ready> cached() {
        Map<String, Ready> current = snapshot;
        return current == null ? Map.of() : current;
    }

    private java.util.concurrent.ScheduledExecutorService refresher;

    /** Reads the lists now and then every {@code period} on a daemon thread, until {@link #close()}. */
    public void refreshEvery(Duration period) {
        refresher = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-site-categories");
            thread.setDaemon(true);
            return thread;
        });
        refresher.scheduleWithFixedDelay(() -> {
            try {
                snapshotAt = Instant.EPOCH;
                ready();
            } catch (RuntimeException e) {
                // the database is not reachable now: the last lists stay
            }
        }, 0, period.toSeconds(), java.util.concurrent.TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        if (refresher != null) {
            refresher.shutdownNow();
        }
    }

    private void forget() {
        snapshotAt = Instant.EPOCH;
        ready();
    }

    public List<Upload> uploads() {
        return storage.inPlatform(Access.READ_ONLY, s -> s.query("""
                SELECT u.*, (SELECT count(*) FROM app.site_category_upload_part p WHERE p.upload_id = u.id) AS stored
                  FROM app.site_category_upload u ORDER BY u.created_at DESC""").stream().map(SiteCategories::upload)
                .toList());
    }

    /** Starts the upload of a category's file of {@code size} bytes. */
    public Change start(String category, Long size, Operator actor) {
        if (category == null || find(category).isEmpty()) {
            return new Change.Invalid("category");
        }
        if (size == null || size < 1 || size > MAX_UPLOAD) {
            return new Change.Invalid("size");
        }
        storageState.refuseOrdinaryChange();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            // One upload per category at a time: a new one replaces an unfinished one.
            s.update("DELETE FROM app.site_category_upload WHERE category = ?", category);
            s.update("INSERT INTO app.site_category_upload (id, category, size, created_at, created_by_name)"
                    + " VALUES (?, ?, ?, ?, ?)", id, category, size, now, actor.operatorName());
            return (Change) new Change.Started(new Upload(id, category, size, parts(size), 0, now,
                    actor.operatorName()));
        });
    }

    /** Stores one part (base64) of an upload. */
    public Change storePart(UUID id, int part, String data) {
        byte[] raw = decode(data);
        if (raw == null || raw.length == 0 || raw.length > PART_SIZE) {
            return new Change.Invalid("data");
        }
        storageState.refuseOrdinaryChange();
        return storage.inPlatform(Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT size FROM app.site_category_upload WHERE id = ?", id);
            if (row.isEmpty()) {
                return (Change) new Change.NotFound();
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
            s.update("INSERT INTO app.site_category_upload_part (upload_id, part, data) VALUES (?, ?, decode(?, 'base64'))"
                    + " ON CONFLICT (upload_id, part) DO UPDATE SET data = excluded.data", id, part,
                    Base64.getEncoder().encodeToString(raw));
            return new Change.Stored();
        });
    }

    /**
     * Reads the uploaded file, builds the category's list and makes it the one agents download; the upload is removed
     * either way. 409 {@code parts_missing}; 422 {@code file} when no domain could be read, {@code size} with more
     * than {@link #MAX_DOMAINS}.
     */
    public Change complete(UUID id, Operator actor) {
        storageState.refuseOrdinaryChange();
        Optional<Row> row = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("""
                SELECT u.*, (SELECT count(*) FROM app.site_category_upload_part p WHERE p.upload_id = u.id) AS stored
                  FROM app.site_category_upload u WHERE u.id = ?""", id));
        if (row.isEmpty()) {
            return new Change.NotFound();
        }
        Upload upload = upload(row.get());
        if (upload.partsStored() != upload.partsExpected()) {
            return new Change.Conflict("parts_missing");
        }
        long[] hashes;
        try (InputStream in = new PartStream(id, upload.partsExpected())) {
            hashes = hashes(in);
        } catch (TooMany e) {
            dropUpload(id);
            return new Change.Invalid("size");
        } catch (IOException e) {
            dropUpload(id);
            return new Change.Invalid("file");
        }
        if (hashes.length == 0) {
            dropUpload(id);
            return new Change.Invalid("file");
        }
        byte[] list = list(hashes);
        String sha = HexFormat.of().formatHex(sha256().digest(list));
        Instant now = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        Change done = storage.inPlatform(Access.READ_WRITE, s -> {
            s.update("DELETE FROM app.site_category_list WHERE category = ?", upload.category());
            s.update("INSERT INTO app.site_category_list (category, domain_count, size, sha256, imported_at,"
                    + " imported_by_name) VALUES (?, ?, ?, ?, ?, ?)", upload.category(), hashes.length, list.length, sha,
                    now, actor.operatorName());
            for (int part = 0, at = 0; at < list.length; part++, at += PART_SIZE) {
                byte[] chunk = Arrays.copyOfRange(list, at, Math.min(list.length, at + PART_SIZE));
                s.update("INSERT INTO app.site_category_list_part (category, part, data) VALUES (?, ?,"
                        + " decode(?, 'base64'))", upload.category(), part, Base64.getEncoder().encodeToString(chunk));
            }
            s.update("DELETE FROM app.site_category_upload WHERE id = ?", id);
            TreeMap<String, String> details = new TreeMap<>(Map.of("domains", Integer.toString(hashes.length),
                    "sha256", sha, "size", Long.toString(upload.size())));
            audit.recordInPlatform(s, new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(),
                    actor.operatorName(), actor.networkAddress(), "sitecategory.imported", AuditResult.SUCCESS,
                    "site_category", target(upload.category()), upload.category(), details));
            return (Change) new Change.Imported(new Ready(upload.category(), hashes.length, list.length, sha, now,
                    actor.operatorName()));
        });
        forget();
        return done;
    }

    /** Removes a category's list (rule sets naming it then block nothing for it) or an unfinished upload of it. */
    public Change delete(String category, Operator actor) {
        if (category == null || find(category).isEmpty()) {
            return new Change.NotFound();
        }
        storageState.refuseOrdinaryChange();
        Change done = storage.inPlatform(Access.READ_WRITE, s -> {
            int uploads = s.update("DELETE FROM app.site_category_upload WHERE category = ?", category);
            int lists = s.update("DELETE FROM app.site_category_list WHERE category = ?", category);
            if (uploads + lists == 0) {
                return (Change) new Change.NotFound();
            }
            if (lists > 0) {
                audit.recordInPlatform(s, new AuditRecord(actor.requestId(), ActorKind.OPERATOR, actor.operatorId(),
                        actor.operatorName(), actor.networkAddress(), "sitecategory.deleted", AuditResult.SUCCESS,
                        "site_category", target(category), category, new TreeMap<>()));
            }
            return new Change.Stored();
        });
        forget();
        return done;
    }

    private void dropUpload(UUID id) {
        storage.inPlatform(Access.READ_WRITE, s -> s.update("DELETE FROM app.site_category_upload WHERE id = ?", id));
    }

    // ---------------------------------------------------------------- agents

    public sealed interface Download {
        record Allowed(Ready list) implements Download {
        }

        record Refused() implements Download {
        }

        record Suspended() implements Download {
        }

        record NotActive() implements Download {
        }

        record NotFound() implements Download {
        }
    }

    /** May the device of the TLS key download the category's list? Only an active device that is not a copy. */
    public Download mayDownload(String category, Object connectionCertificates) {
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Download.Refused();
        }
        OrganizationId organization = claim.get().organization();
        Download checked = storage.inOrganization(organization, Access.READ_ONLY, s -> switch (identity.check(s,
                claim.get(), false)) {
            case AgentIdentity.Check.Refused r -> new Download.Refused();
            case AgentIdentity.Check.Suspended x -> new Download.Suspended();
            case AgentIdentity.Check.Valid v -> "active".equals(v.state()) && !v.suspectedCopy() ? null
                    : new Download.NotActive();
        });
        if (checked != null) {
            return checked;
        }
        Ready list = ready().get(category);
        return list == null ? new Download.NotFound() : new Download.Allowed(list);
    }

    public boolean tryDownload() {
        return downloads.tryAcquire();
    }

    public void downloadDone() {
        downloads.release();
    }

    /** Writes the list part by part, each read in its own short transaction. */
    public void write(Ready list, OutputStream out) throws IOException {
        int expected = (int) ((list.size() + PART_SIZE - 1) / PART_SIZE);
        for (int part = 0; part < expected; part++) {
            int p = part;
            byte[] data = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT encode(data, 'base64') AS data FROM app.site_category_list_part WHERE category = ?"
                    + " AND part = ?", list.category(), p).map(r -> Base64.getMimeDecoder().decode(r.getString("data"))))
                    .orElseThrow(() -> new IOException("site category: part missing"));
            out.write(data);
        }
        out.flush();
    }

    // ---------------------------------------------------------------- the list format

    /** The first 8 bytes of the SHA-256 of the domain, as the agent computes them. */
    static long hash(String domain) {
        return ByteBuffer.wrap(sha256().digest(domain.getBytes(StandardCharsets.US_ASCII))).getLong();
    }

    /** The domain as a list holds it, or null for a line that is not a domain (an address, a comment, a path). */
    static String domain(String line) {
        String d = line.strip().toLowerCase(Locale.ROOT);
        if (d.endsWith(".")) {
            d = d.substring(0, d.length() - 1);
        }
        return DOMAIN.matcher(d).matches() ? d : null;
    }

    static final class TooMany extends IOException {
        private static final long serialVersionUID = 1L;
    }

    /**
     * The sorted unsigned hashes of every domain of the file: plain text, gzip, or a tar archive (gzip or not) whose
     * member named {@code domains} is read.
     */
    static long[] hashes(InputStream raw) throws IOException {
        InputStream in = ungzip(raw);
        PushbackInputStream peek = new PushbackInputStream(in, 512);
        byte[] head = peek.readNBytes(512);
        peek.unread(head);
        InputStream text = isTar(head) ? tarMember(peek) : peek;
        long[] out = new long[1 << 16];
        int n = 0;
        BufferedReader reader = new BufferedReader(new InputStreamReader(text, StandardCharsets.ISO_8859_1), 1 << 16);
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            String d = domain(line);
            if (d == null) {
                continue;
            }
            if (n == out.length) {
                if (n >= MAX_DOMAINS * 2) {
                    throw new TooMany();
                }
                out = Arrays.copyOf(out, n * 2);
            }
            out[n++] = hash(d) ^ Long.MIN_VALUE; // signed order of the flipped value = unsigned order
        }
        Arrays.sort(out, 0, n);
        int unique = 0;
        for (int i = 0; i < n; i++) {
            if (unique == 0 || out[i] != out[unique - 1]) {
                out[unique++] = out[i];
            }
        }
        if (unique > MAX_DOMAINS) {
            throw new TooMany();
        }
        long[] result = new long[unique];
        for (int i = 0; i < unique; i++) {
            result[i] = out[i] ^ Long.MIN_VALUE;
        }
        return result;
    }

    static byte[] list(long[] hashes) {
        ByteBuffer b = ByteBuffer.allocate(MAGIC.length + 4 + hashes.length * 8);
        b.put(MAGIC).putInt(hashes.length);
        for (long h : hashes) {
            b.putLong(h);
        }
        return b.array();
    }

    private static InputStream ungzip(InputStream raw) throws IOException {
        PushbackInputStream p = new PushbackInputStream(raw, 2);
        int a = p.read();
        int b = p.read();
        if (b >= 0) {
            p.unread(b);
        }
        if (a >= 0) {
            p.unread(a);
        }
        return a == 0x1f && b == 0x8b ? new GZIPInputStream(p, 1 << 16) : p;
    }

    private static boolean isTar(byte[] head) {
        return head.length == 512 && new String(head, 257, 5, StandardCharsets.US_ASCII).equals("ustar");
    }

    /** The member whose name ends in "domains" of a tar archive, as a stream bounded to its size. */
    private static InputStream tarMember(InputStream in) throws IOException {
        while (true) {
            byte[] header = in.readNBytes(512);
            if (header.length < 512 || header[0] == 0) {
                throw new IOException("site category: no domains file in the archive");
            }
            String name = new String(header, 0, 100, StandardCharsets.US_ASCII).replace("\0", "").strip();
            String sizeText = new String(header, 124, 12, StandardCharsets.US_ASCII).replace("\0", "").strip();
            long size = sizeText.isEmpty() ? 0 : Long.parseLong(sizeText, 8);
            char type = (char) header[156];
            if ((type == '0' || type == '\0') && (name.equals("domains") || name.endsWith("/domains"))) {
                return new Bounded(in, size);
            }
            long skip = (size + 511) / 512 * 512;
            in.skipNBytes(skip);
        }
    }

    /** At most {@code left} bytes of a stream. */
    private static final class Bounded extends InputStream {
        private final InputStream in;
        private long left;

        Bounded(InputStream in, long left) {
            this.in = in;
            this.left = left;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) {
                return -1;
            }
            int b = in.read();
            if (b >= 0) {
                left--;
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (left <= 0) {
                return -1;
            }
            int n = in.read(buffer, offset, (int) Math.min(length, left));
            if (n > 0) {
                left -= n;
            }
            return n;
        }
    }

    /** The parts of an upload in order, each read in its own short transaction. */
    private final class PartStream extends InputStream {
        private final UUID id;
        private final int parts;
        private int next;
        private byte[] current = new byte[0];
        private int at;

        PartStream(UUID id, int parts) {
            this.id = id;
            this.parts = parts;
        }

        private boolean fill() throws IOException {
            while (at >= current.length) {
                if (next >= parts) {
                    return false;
                }
                int p = next++;
                current = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                        "SELECT encode(data, 'base64') AS data FROM app.site_category_upload_part WHERE upload_id = ?"
                        + " AND part = ?", id, p).map(r -> Base64.getMimeDecoder().decode(r.getString("data"))))
                        .orElseThrow(() -> new IOException("site category: part missing"));
                at = 0;
            }
            return true;
        }

        @Override
        public int read() throws IOException {
            return fill() ? current[at++] & 0xff : -1;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (length == 0) {
                return 0;
            }
            if (!fill()) {
                return -1;
            }
            int n = Math.min(length, current.length - at);
            System.arraycopy(current, at, buffer, offset, n);
            at += n;
            return n;
        }
    }

    // ---------------------------------------------------------------- helpers

    /** A stable id of a category for the audit record's target. */
    static UUID target(String category) {
        return UUID.nameUUIDFromBytes(("site-category:" + category).getBytes(StandardCharsets.US_ASCII));
    }

    static int parts(long size) {
        return (int) ((size + PART_SIZE - 1) / PART_SIZE);
    }

    private static Ready ready(Row r) {
        return new Ready(r.getString("category"), r.getInteger("domain_count"), r.getLong("size"),
                r.getString("sha256"), r.getInstant("imported_at"), r.getString("imported_by_name"));
    }

    private static Upload upload(Row r) {
        long size = r.getLong("size");
        return new Upload(r.getUuid("id"), r.getString("category"), size, parts(size), r.getLong("stored").intValue(),
                r.getInstant("created_at"), r.getString("created_by_name"));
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
}
