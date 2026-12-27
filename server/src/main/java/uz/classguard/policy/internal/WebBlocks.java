package uz.classguard.policy.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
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
 * DNS filtering and its statistics (map 8.13 to 8.15, D-261, D-262).
 * <ul>
 * <li>The organization's switch {@code dnsFilter} (no row = off): when on, the signed rules carry {@code dnsFilter:
 * true} and the agents run their DNS filter, which answers "no such domain" for the domains of the active rule set in
 * {@code block} mode. Read with {@code policy.read}, changed with {@code policy.manage} by a user who reaches the whole
 * organization, with the revision; recorded as {@code siterules.dns_filter_changed}.</li>
 * <li>{@code PUT /agent/v1/web-blocks}: the agent sends, for each of the last 14 days of its clock and each rule set,
 * the number of lookups its filter blocked that day. Only an active device that is not a suspected copy may send. A
 * value is the total of its day, so the larger of the stored and the sent value is kept (a repeat changes nothing; a
 * lost file on the computer never lowers a count). Unknown rule sets are skipped. No domain, address, time of day or
 * account reaches the server (D-262).</li>
 * <li>Statistics: totals per day, rule set and room (the room the computer is in now) for the last 7, 30 or 90 days of
 * the organization's time zone. A reader limited to branches or rooms (D-186) counts only computers in rooms it
 * reaches.</li>
 * </ul>
 */
public class WebBlocks {

    public static final int MAX_COUNTS = 500;
    public static final long MAX_COUNT = 10_000_000L;
    static final int SENT_DAYS = 14;
    static final int KEEP_DAYS = 180;
    public static final List<Integer> RANGES = List.of(7, 30, 90);

    /** One count as the agent sends it. */
    public record Count(String day, String ruleSetId, Long count) {
    }

    public sealed interface Outcome {
        record Stored(int stored) implements Outcome {
        }

        record NotActive() implements Outcome {
        }

        record Refused() implements Outcome {
        }

        record Suspended() implements Outcome {
        }

        record Invalid(String field) implements Outcome {
        }
    }

    public record Setting(boolean dnsFilter, long revision, Instant changedAt, String changedByName) {
    }

    public sealed interface Change {
        record Done(Setting setting) implements Change {
        }

        record OldRevision() implements Change {
        }
    }

    public record DayTotal(String day, long count) {
    }

    public record RuleSetTotal(UUID id, String name, long count) {
    }

    /** A room's total; {@code id} null for computers in no room. */
    public record RoomTotal(UUID id, String name, UUID branch, long count) {
    }

    public record Statistics(int days, boolean dnsFilter, long total, long devices, List<DayTotal> byDay,
            List<RuleSetTotal> byRuleSet, List<RoomTotal> byRoom) {
    }

    private final Storage storage;
    private final AgentIdentity identity;
    private final AuditLog audit;
    private final AuditStorageState storageState;
    private final Clock clock;

    public WebBlocks(Storage storage, AgentIdentity identity, AuditLog audit, AuditStorageState storageState,
            Clock clock) {
        this.storage = storage;
        this.identity = identity;
        this.audit = audit;
        this.storageState = storageState;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- the switch

    /** Whether the organization's agents run the DNS filter (for the signed rules). */
    static boolean dnsFilter(StorageSession s) {
        return s.queryOne("SELECT dns_filter FROM app.web_filter_setting")
                .map(r -> Boolean.TRUE.equals(r.getBoolean("dns_filter"))).orElse(false);
    }

    public Setting setting(ConsolePrincipal reader) {
        OrganizationId organization = organization(reader, "policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY, WebBlocks::setting);
    }

    private static Setting setting(StorageSession s) {
        return s.queryOne("SELECT dns_filter, revision, changed_at, changed_by_name FROM app.web_filter_setting")
                .map(r -> new Setting(Boolean.TRUE.equals(r.getBoolean("dns_filter")), r.getLong("revision"),
                        r.getInstant("changed_at"), r.getString("changed_by_name")))
                .orElse(new Setting(false, 0, null, null));
    }

    /** Turns the DNS filter on or off; {@code revision} is the one read (0 before any change). */
    public Change change(ConsolePrincipal admin, Boolean dnsFilter, Long revision, String requestId, String address) {
        OrganizationId organization = organization(admin, "policy.manage");
        if (!admin.scope().organizationWide()) {
            throw new IllegalStateException("web filter: not organization-wide");
        }
        if (dnsFilter == null) {
            throw new PolicyInvalid("dnsFilter");
        }
        if (revision == null || revision < 0) {
            throw new PolicyInvalid("revision");
        }
        storageState.refuseOrdinaryChange();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String name = actorName(admin);
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            Optional<Row> row = s.queryOne("SELECT dns_filter, revision FROM app.web_filter_setting FOR UPDATE");
            long current = row.map(r -> r.getLong("revision")).orElse(0L);
            boolean before = row.map(r -> Boolean.TRUE.equals(r.getBoolean("dns_filter"))).orElse(false);
            if (current != revision) {
                return new Change.OldRevision();
            }
            if (before == dnsFilter) {
                return new Change.Done(setting(s));
            }
            if (row.isEmpty()) {
                s.update("INSERT INTO app.web_filter_setting (organization_id, dns_filter, changed_at, changed_by_name,"
                        + " revision) VALUES (?, ?, ?, ?, 1)", organization, dnsFilter, now, name);
            } else {
                s.update("UPDATE app.web_filter_setting SET dns_filter = ?, changed_at = ?, changed_by_name = ?,"
                        + " revision = revision + 1", dnsFilter, now, name);
            }
            TreeMap<String, String> details = new TreeMap<>();
            details.put("dns_filter_before", Boolean.toString(before));
            details.put("dns_filter_after", Boolean.toString(dnsFilter));
            audit.recordInOrganization(s, new AuditRecord(requestId, ActorKind.USER, admin.actor(), admin.actorName(),
                    address, "siterules.dns_filter_changed", AuditResult.SUCCESS, "organization", organization.value(), null,
                    details));
            return new Change.Done(setting(s));
        });
    }

    // ---------------------------------------------------------------- receiving

    public Outcome report(List<Count> counts, Object connectionCertificates) {
        Optional<String> invalid = check(counts, LocalDate.now(clock.withZone(ZoneId.of("UTC"))));
        if (invalid.isPresent()) {
            return new Outcome.Invalid(invalid.get());
        }
        Optional<AgentIdentity.Claim> claim = identity.claim(connectionCertificates);
        if (claim.isEmpty()) {
            return new Outcome.Refused();
        }
        OrganizationId organization = claim.get().organization();
        return storage.inOrganization(organization, Access.READ_WRITE, s -> switch (identity.check(s, claim.get(),
                true)) {
            case AgentIdentity.Check.Refused r -> new Outcome.Refused();
            case AgentIdentity.Check.Suspended x -> new Outcome.Suspended();
            case AgentIdentity.Check.Valid v -> store(s, organization, v, counts);
        });
    }

    /** The day of a count may be up to 14 days before and 1 day after the server's date (computer clocks, zones). */
    static Optional<String> check(List<Count> counts, LocalDate today) {
        if (counts == null || counts.size() > MAX_COUNTS) {
            return Optional.of("counts");
        }
        Set<String> seen = new HashSet<>();
        for (Count c : counts) {
            if (c == null || c.day() == null || c.ruleSetId() == null || c.count() == null) {
                return Optional.of("counts");
            }
            LocalDate day;
            try {
                day = LocalDate.parse(c.day());
            } catch (DateTimeParseException e) {
                return Optional.of("day");
            }
            if (day.isBefore(today.minusDays(SENT_DAYS)) || day.isAfter(today.plusDays(1))) {
                return Optional.of("day");
            }
            try {
                UUID.fromString(c.ruleSetId());
            } catch (IllegalArgumentException e) {
                return Optional.of("ruleSetId");
            }
            if (c.ruleSetId().length() != 36) {
                return Optional.of("ruleSetId");
            }
            if (c.count() < 1 || c.count() > MAX_COUNT) {
                return Optional.of("count");
            }
            if (!seen.add(c.day() + "/" + c.ruleSetId().toLowerCase(java.util.Locale.ROOT))) {
                return Optional.of("counts");
            }
        }
        return Optional.empty();
    }

    private Outcome store(StorageSession s, OrganizationId organization, AgentIdentity.Check.Valid device,
            List<Count> counts) {
        boolean copy = s.queryOne("SELECT suspected_copy FROM app.device WHERE id = ?", device.device())
                .map(r -> Boolean.TRUE.equals(r.getBoolean("suspected_copy"))).orElse(true);
        if (!"active".equals(device.state()) || copy) {
            return new Outcome.NotActive();
        }
        Set<UUID> known = new HashSet<>();
        for (Row r : s.query("SELECT id FROM app.site_rule_set")) {
            known.add(r.getUuid("id"));
        }
        int stored = 0;
        for (Count c : counts) {
            UUID set = UUID.fromString(c.ruleSetId());
            if (!known.contains(set)) {
                continue;
            }
            stored += s.update("INSERT INTO app.web_block_count (organization_id, device_id, rule_set_id, day, count,"
                    + " received_at) VALUES (?, ?, ?, ?::date, ?, now())"
                    + " ON CONFLICT (organization_id, device_id, rule_set_id, day) DO UPDATE"
                    + " SET count = EXCLUDED.count, received_at = EXCLUDED.received_at"
                    + " WHERE app.web_block_count.count < EXCLUDED.count", organization, device.device(), set,
                    c.day(), c.count());
        }
        s.update("DELETE FROM app.web_block_count WHERE device_id = ? AND day < current_date - ?", device.device(),
                KEEP_DAYS);
        return new Outcome.Stored(stored);
    }

    // ---------------------------------------------------------------- reading

    /** The statistics of the last {@code days} days, for the whole organization or one branch or room. */
    public Statistics statistics(ConsolePrincipal reader, int days, UUID branch, UUID room) {
        if (!RANGES.contains(days)) {
            throw new PolicyInvalid("days");
        }
        OrganizationId organization = organization(reader, "policy.read");
        return storage.inOrganization(organization, Access.READ_ONLY, s -> {
            ZoneId zone = ZoneId.of(Timetables.zoneOf(s));
            LocalDate today = LocalDate.now(clock.withZone(zone));
            LocalDate from = today.minusDays(days - 1L);
            List<Row> rows = s.query("SELECT to_char(c.day, 'YYYY-MM-DD') AS day, c.device_id, c.rule_set_id,"
                    + " rs.name AS set_name, rd.room_id, r.name AS room_name, r.branch_id, c.count"
                    + " FROM app.web_block_count c"
                    + " JOIN app.site_rule_set rs ON rs.organization_id = c.organization_id AND rs.id = c.rule_set_id"
                    + " LEFT JOIN app.room_device rd ON rd.organization_id = c.organization_id"
                    + " AND rd.device_id = c.device_id"
                    + " LEFT JOIN app.room r ON r.organization_id = rd.organization_id AND r.id = rd.room_id"
                    + " WHERE c.day >= ?::date AND c.day <= ?::date", from.toString(), today.toString());
            Map<String, Long> byDay = new LinkedHashMap<>();
            for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
                byDay.put(d.toString(), 0L);
            }
            Map<UUID, RuleSetTotal> sets = new LinkedHashMap<>();
            Map<String, RoomTotal> rooms = new LinkedHashMap<>();
            Set<UUID> devices = new HashSet<>();
            long total = 0;
            for (Row r : rows) {
                UUID roomId = r.getUuid("room_id");
                UUID branchId = r.getUuid("branch_id");
                if (roomId == null ? !reader.scope().organizationWide() : !reader.scope().reachesRoom(roomId)) {
                    continue;
                }
                if ((room != null && !room.equals(roomId)) || (branch != null && !branch.equals(branchId))) {
                    continue;
                }
                long n = r.getLong("count");
                total += n;
                devices.add(r.getUuid("device_id"));
                byDay.merge(r.getString("day"), n, Long::sum);
                UUID set = r.getUuid("rule_set_id");
                RuleSetTotal st = sets.get(set);
                sets.put(set, new RuleSetTotal(set, r.getString("set_name"), (st == null ? 0 : st.count()) + n));
                String key = roomId == null ? "" : roomId.toString();
                RoomTotal rt = rooms.get(key);
                rooms.put(key, new RoomTotal(roomId, r.getString("room_name"), branchId,
                        (rt == null ? 0 : rt.count()) + n));
            }
            List<DayTotal> dayTotals = new ArrayList<>();
            byDay.forEach((d, n) -> dayTotals.add(new DayTotal(d, n)));
            List<RuleSetTotal> setTotals = new ArrayList<>(sets.values());
            setTotals.sort(Comparator.comparingLong(RuleSetTotal::count).reversed()
                    .thenComparing(RuleSetTotal::name, String.CASE_INSENSITIVE_ORDER));
            List<RoomTotal> roomTotals = new ArrayList<>(rooms.values());
            roomTotals.sort(Comparator.comparingLong(RoomTotal::count).reversed()
                    .thenComparing(t -> t.name() == null ? "" : t.name(), String.CASE_INSENSITIVE_ORDER));
            return new Statistics(days, dnsFilter(s), total, devices.size(), dayTotals, setTotals, roomTotals);
        });
    }

    private static String actorName(ConsolePrincipal admin) {
        String name = admin.actorName() == null || admin.actorName().isBlank() ? "unknown" : admin.actorName();
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static OrganizationId organization(ConsolePrincipal p, String permission) {
        if (p == null || p.organization() == null || !p.permissions().contains(permission)) {
            throw new IllegalStateException("web filter: not a user with " + permission);
        }
        return p.organization();
    }
}
