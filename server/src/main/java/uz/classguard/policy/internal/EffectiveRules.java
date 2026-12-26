package uz.classguard.policy.internal;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.RulesSigningKey;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * The effective rules of a device (classroom track C-4, D-178), computed and signed by the server. The content holds
 * everything the agent needs to decide by itself, also offline: the room, the organization's time zone, the published
 * version of the room's rule set (outside lessons), the lessons with the published version of their rule set, and the
 * mode, domains and pages of each version used. A device in no room gets a document without rules.
 * <ul>
 * <li>{@code checksum}: SHA-256 (hex) of the canonical JSON of the content; it changes exactly when what the device must
 * apply changes, and serves as the ETag of the agent route (304 when unchanged).</li>
 * <li>The signed document is the content plus {@code checksum} and {@code issuedAt}, written as canonical JSON
 * ({@link CanonicalJson}); the Ed25519 signature covers exactly these bytes, which are sent as base64 so nothing
 * re-encodes them. The agent verifies the signature with the public key of its installation and refuses a document
 * older than the one it applied ({@code issuedAt}).</li>
 * </ul>
 * Rule versions never change (0022), so a version key {@code <set id>/<version>} names one content forever.
 */
public class EffectiveRules {

    public static final int FORMAT = 1;

    /** The console's view: the content, its checksum, and the key the agent would see, if one is configured. */
    public record Preview(Map<String, Object> content, String checksum, String keyId) {
    }

    public sealed interface Delivery {
        record Signed(byte[] document, byte[] signature, String keyId, String checksum) implements Delivery {
        }

        record NotModified(String checksum) implements Delivery {
        }

        record Refused() implements Delivery {
        }

        record Suspended() implements Delivery {
        }

        /** No signing key is configured: rules are not delivered unsigned. */
        record Unavailable() implements Delivery {
        }
    }

    private final Storage storage;
    private final RoomReach rooms;
    private final AgentIdentity agents;
    private final RulesSigningKey key;
    private final Clock clock;

    public EffectiveRules(Storage storage, RoomReach rooms, AgentIdentity agents, RulesSigningKey key, Clock clock) {
        this.storage = storage;
        this.rooms = rooms;
        this.agents = agents;
        this.key = key;
        this.clock = clock;
    }

    /** What a device of the organization gets now, for the console ({@code policy.read}); empty for an unknown device. */
    public Optional<Preview> preview(ConsolePrincipal reader, UUID device) {
        if (reader == null || reader.organization() == null || !reader.permissions().contains("policy.read")) {
            throw new IllegalStateException("effective rules: not a user with policy.read");
        }
        OrganizationId organization = reader.organization();
        // D-186: a limited reader sees the rules of a device only while it is in a room the reader reaches.
        return storage.inOrganization(organization, Access.READ_ONLY, s -> rooms.placement(s, device)
                .filter(p -> reader.scope().organizationWide() || (p.room() != null
                        && reader.scope().reachesRoom(p.room()))).map(p -> {
            Map<String, Object> content = content(s, organization, p);
            return new Preview(content, checksum(content), key.available() ? key.keyId() : null);
        }));
    }

    /**
     * The signed rules for the agent of the connection; {@code knownChecksum} is the ETag the agent sent (If-None-Match).
     */
    public Delivery deliver(Object connectionCertificates, String knownChecksum) {
        Optional<AgentIdentity.Claim> claim = agents.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Delivery.Refused();
        }
        return storage.inOrganization(claim.get().organization(), Access.READ_WRITE, s -> {
            AgentIdentity.Check check = agents.check(s, claim.get(), false);
            if (check instanceof AgentIdentity.Check.Suspended) {
                return new Delivery.Suspended();
            }
            if (!(check instanceof AgentIdentity.Check.Valid)) {
                return new Delivery.Refused();
            }
            if (!key.available()) {
                return new Delivery.Unavailable();
            }
            Optional<RoomReach.Placement> placement = rooms.placement(s, claim.get().device());
            if (placement.isEmpty()) {
                return new Delivery.Refused();
            }
            Map<String, Object> content = content(s, claim.get().organization(), placement.get());
            String checksum = checksum(content);
            if (checksum.equals(knownChecksum)) {
                return new Delivery.NotModified(checksum);
            }
            Map<String, Object> document = new TreeMap<>(content);
            document.put("checksum", checksum);
            document.put("issuedAt", clock.instant().truncatedTo(ChronoUnit.MILLIS).toString());
            byte[] bytes = CanonicalJson.bytes(document);
            return new Delivery.Signed(bytes, key.sign(bytes), key.keyId(), checksum);
        });
    }

    /** The content of the rules of a device (without time of issue). */
    static Map<String, Object> content(StorageSession s, OrganizationId organization, RoomReach.Placement placement) {
        Map<String, Object> content = new TreeMap<>();
        content.put("format", FORMAT);
        content.put("organizationId", organization.value().toString());
        content.put("deviceId", placement.device().toString());
        content.put("timeZone", Timetables.zoneOf(s));
        Map<String, Object> sets = new TreeMap<>();
        String outside = null;
        List<Object> lessons = new ArrayList<>();
        if (placement.room() == null) {
            content.put("room", null);
        } else {
            Map<String, Object> room = new LinkedHashMap<>();
            room.put("id", placement.room().toString());
            room.put("name", placement.roomName());
            content.put("room", room);
            String versions = " JOIN app.site_rule_set s ON s.organization_id = x.organization_id AND s.id = x.rule_set_id"
                    + " JOIN app.site_rule_version v ON v.organization_id = s.organization_id AND v.rule_set_id = s.id"
                    + " AND v.version = s.current_version";
            String columns = "s.id AS set_id, s.name AS set_name, v.version, v.mode, array_to_string(v.domains, E'\\n')"
                    + " AS domains, array_to_string(v.pages, E'\\n') AS pages";
            Optional<Row> assigned = s.queryOne("SELECT " + columns + " FROM app.room_site_rules x" + versions
                    + " WHERE x.room_id = ?", placement.room());
            if (assigned.isPresent()) {
                outside = put(sets, assigned.get());
            }
            for (Row r : s.query("SELECT x.weekday, x.starts_at::text AS starts_at, x.ends_at::text AS ends_at, "
                    + columns + " FROM app.room_lesson x" + versions + " WHERE x.room_id = ?"
                    + " ORDER BY x.weekday, x.starts_at", placement.room())) {
                Map<String, Object> lesson = new TreeMap<>();
                lesson.put("weekday", r.getInteger("weekday"));
                lesson.put("start", r.getString("starts_at").substring(0, 5));
                lesson.put("end", r.getString("ends_at").substring(0, 5));
                lesson.put("ruleSet", put(sets, r));
                lessons.add(lesson);
            }
        }
        content.put("outsideLessons", outside);
        content.put("lessons", lessons);
        content.put("ruleSets", sets);
        return content;
    }

    private static String put(Map<String, Object> sets, Row r) {
        String id = r.getUuid("set_id") + "/" + r.getInteger("version");
        Map<String, Object> set = new TreeMap<>();
        set.put("name", r.getString("set_name"));
        set.put("mode", r.getString("mode"));
        set.put("domains", lines(r.getString("domains")));
        set.put("pages", lines(r.getString("pages")));
        sets.put(id, set);
        return id;
    }

    private static List<Object> lines(String joined) {
        return joined == null || joined.isEmpty() ? List.of() : List.copyOf(Arrays.asList((Object[]) joined.split("\n")));
    }

    static String checksum(Map<String, Object> content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(CanonicalJson.bytes(content)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
