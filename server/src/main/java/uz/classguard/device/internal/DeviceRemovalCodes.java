package uz.classguard.device.internal;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * Removal codes of the agent (map 6.15, D-267). Removing the agent from an enrolled computer (the MSI or the Debian
 * package) needs a one-time code that a holder of {@code device.manage} creates for that computer on its device page.
 * The code has 60 random bits (twelve characters A-Z and 2-7, shown as three groups of four), is returned only once
 * and is stored as the SHA-256 of {@code <device id>:<code>}; it is open for 24 hours, and a new code replaces the
 * earlier one. While it is open, every heartbeat answer carries a permit signed with the rules key (purpose
 * {@code removal-permit}, the device id, that hash and the expiry); the agent keeps it on disk and accepts the code
 * also while offline. Cancelling ends the permit at the next heartbeat. Without a rules signing key no code is
 * created (409 {@code rules_key_missing}): the agent could not check it.
 */
public class DeviceRemovalCodes {

    public static final Duration LIFETIME = Duration.ofHours(24);
    static final String PURPOSE = "removal-permit";
    static final int FORMAT = 1;
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final Set<String> OPEN_STATES = Set.of("pending", "active");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final SecureRandom RANDOM = new SecureRandom();

    /** An open code as the heartbeat sees it. */
    public record Open(String codeHash, Instant expiresAt) {
    }

    /** What the device page shows: whether a code is open, until when and who created it. */
    public record Status(boolean open, Instant expiresAt, Instant createdAt, String createdByName) {
    }

    public sealed interface Change {
        /** The new code (shown once) or, after a cancel, {@code null}. */
        record Done(String code, Instant expiresAt) implements Change {
        }

        record NotFound() implements Change {
        }

        record StateConflict(String state) implements Change {
        }

        record NoKey() implements Change {
        }
    }

    private final Storage storage;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final RulesSigningKey key;
    private final Clock clock;

    public DeviceRemovalCodes(Storage storage, AuditLog audit, AuditStorageState storageState, RulesSigningKey key,
            Clock clock) {
        this.storage = storage;
        this.audit = audit;
        this.storageState = storageState;
        this.key = key;
        this.clock = clock;
    }

    /** The removal code state of a device the user reaches; empty when unknown or out of reach (D-186). */
    public Optional<Status> status(ConsolePrincipal admin, UUID device) {
        OrganizationId organization = manager(admin);
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            if (!DeviceScope.reaches(s, admin, device)) {
                return Optional.<Status>empty();
            }
            return s.queryOne("SELECT removal_code_expires_at, removal_code_created_at, removal_code_created_by"
                    + " FROM app.device WHERE id = ?", device).map(r -> {
                        Instant ends = r.getInstant("removal_code_expires_at");
                        boolean open = ends != null && ends.isAfter(now);
                        return new Status(open, open ? ends : null, open ? r.getInstant("removal_code_created_at")
                                : null, open ? r.getString("removal_code_created_by") : null);
                    });
        });
    }

    /** Creates a new code for the device (replacing an open one); a history entry and an audit record. */
    public Change create(ConsolePrincipal admin, UUID device, String requestId, String address) {
        OrganizationId organization = manager(admin);
        if (!key.available()) {
            return new Change.NoKey();
        }
        storageState.refuseOrdinaryChange();
        Instant now = now();
        Instant ends = now.plus(LIFETIME);
        String code = newCode();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, admin, device);
            if (found.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            String state = found.get().getString("state");
            if (!OPEN_STATES.contains(state)) {
                return new Change.StateConflict(state);
            }
            s.update("UPDATE app.device SET removal_code_hash = ?, removal_code_expires_at = ?,"
                    + " removal_code_created_at = ?, removal_code_created_by = ? WHERE id = ?",
                    hash(device, code), ends, now, shortName(admin.actorName()), device);
            event(s, organization, device, now, "removal_code_created",
                    "Removal code created by " + admin.actorName() + "; valid until " + ends + ".");
            record(s, admin, requestId, address, "device.removal_code_created", device, found.get().getString("name"),
                    new TreeMap<>(Map.of("expires_at", ends.toString())));
            return new Change.Done(shown(code), ends);
        });
    }

    /** Ends an open code; without one nothing is recorded. */
    public Change cancel(ConsolePrincipal admin, UUID device, String requestId, String address) {
        OrganizationId organization = manager(admin);
        storageState.refuseOrdinaryChange();
        Instant now = now();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> found = lock(s, admin, device);
            if (found.isEmpty()) {
                return (Change) new Change.NotFound();
            }
            Instant ends = found.get().getInstant("removal_code_expires_at");
            if (ends == null) {
                return new Change.Done(null, null);
            }
            s.update("UPDATE app.device SET removal_code_hash = NULL, removal_code_expires_at = NULL,"
                    + " removal_code_created_at = NULL, removal_code_created_by = NULL WHERE id = ?", device);
            if (ends.isAfter(now)) {
                event(s, organization, device, now, "removal_code_cancelled",
                        "Removal code cancelled by " + admin.actorName() + ".");
                record(s, admin, requestId, address, "device.removal_code_cancelled", device,
                        found.get().getString("name"), new TreeMap<>());
            }
            return new Change.Done(null, null);
        });
    }

    /** The signed permit for the heartbeat answer, or empty without a signing key. */
    public Optional<Map<String, Object>> permit(UUID device, Open open) {
        if (!key.available()) {
            return Optional.empty();
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("purpose", PURPOSE);
        document.put("format", FORMAT);
        document.put("deviceId", device.toString());
        document.put("codeHash", open.codeHash());
        document.put("issuedAt", now().truncatedTo(ChronoUnit.SECONDS).toString());
        document.put("expiresAt", open.expiresAt().truncatedTo(ChronoUnit.SECONDS).toString());
        byte[] bytes = JSON.writeValueAsBytes(document);
        Map<String, Object> signed = new LinkedHashMap<>();
        signed.put("document", Base64.getEncoder().encodeToString(bytes));
        signed.put("signature", Base64.getEncoder().encodeToString(key.sign(bytes)));
        signed.put("keyId", key.keyId());
        return Optional.of(signed);
    }

    /** SHA-256 (hex) of {@code <device id>:<code>} with the code in capitals, without dashes or spaces. */
    static String hash(UUID device, String code) {
        String normal = code.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((device + ":" + normal).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static String newCode() {
        StringBuilder b = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            b.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return b.toString();
    }

    static String shown(String code) {
        return code.substring(0, 4) + "-" + code.substring(4, 8) + "-" + code.substring(8);
    }

    private static Optional<Row> lock(StorageSession s, ConsolePrincipal admin, UUID device) {
        if (!DeviceScope.reaches(s, admin, device)) {
            return Optional.empty();
        }
        return s.queryOne("SELECT name, state, removal_code_expires_at FROM app.device WHERE id = ? FOR UPDATE",
                device);
    }

    private static void event(StorageSession s, OrganizationId organization, UUID device, Instant now, String type,
            String summary) {
        s.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, ?, ?)", organization, UUID.randomUUID(), device, now, type,
                summary.length() > 500 ? summary.substring(0, 500) : summary);
    }

    private void record(StorageSession s, ConsolePrincipal admin, String requestId, String address, String action,
            UUID device, String name, TreeMap<String, String> details) {
        audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                address, action, AuditResult.SUCCESS, "device", device, shortName(name), details));
    }

    private static String shortName(String name) {
        return name != null && name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId manager(ConsolePrincipal p) {
        if (p == null || p.organization() == null || !p.permissions().contains("device.manage")) {
            throw new IllegalStateException("removal codes: not a user with device.manage");
        }
        return p.organization();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
