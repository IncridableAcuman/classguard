package uz.classguard.identity.internal.users;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.identity.internal.users.UserAdministration.ScopeEntry;
import uz.classguard.identity.internal.users.UserAdministration.ScopeView;
import uz.classguard.organization.api.InvalidInput;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * The employee directory of an organization (map 4.12, register §1.35): every console user of the organization reads
 * the <b>active</b> people of the whole organization with their work details: name, e-mail, job title, work phone
 * (D-194), role, department (D-190) and the branches and rooms of their scope (D-186). Read only: no state, revision, sessions or links. A disabled user
 * is not listed. A platform operator (no organization) gets an empty directory.
 * <p>
 * Ordered by name regardless of capital letters, then identity; the cursor is the identity of the last person of the
 * page. Filters: text in the name, e-mail or job title (1 to 100 characters, no control character), a department, a branch (people
 * whose scope names the branch or a room of it). Unknown filter identities simply match nobody.
 */
public final class EmployeeDirectory {

    static final int MAX_SEARCH = 100;

    /** One person of the directory. */
    public record Person(UUID id, String name, String email, String jobTitle, String workPhone, String role,
            String customRoleName, UUID departmentId, String departmentName, ScopeView scope) {
    }

    public record Page(List<Person> items, UUID nextCursor) {
    }

    /** The filters of one request; every one may be {@code null}. */
    public record Filter(String search, UUID department, UUID branch) {

        public static final Filter NONE = new Filter(null, null, null);
    }

    private static final String COLUMNS = "SELECT u.id, u.name, u.email, u.job_title, u.work_phone, u.role, u.scope, c.name AS custom_role_name,"
            + " d.id AS department_id, d.name AS department_name FROM app.user_account u"
            + " LEFT JOIN app.custom_role c ON c.organization_id = u.organization_id AND c.id = u.custom_role_id"
            + " LEFT JOIN app.department_member m ON m.organization_id = u.organization_id AND m.user_id = u.id"
            + " LEFT JOIN app.department d ON d.organization_id = m.organization_id AND d.id = m.department_id"
            + " WHERE u.state = 'active'";

    private final Storage storage;

    public EmployeeDirectory(Storage storage) {
        this.storage = storage;
    }

    /**
     * @throws InvalidInput for a wrong search text ({@code search}) or page size ({@code limit})
     */
    public Page list(ConsolePrincipal reader, Filter filter, UUID after, Integer limit) {
        int size = UserAdministration.pageSize(limit);
        Filter f = filter == null ? Filter.NONE : filter;
        String search = search(f.search());
        if (reader == null || reader.organization() == null) {
            return new Page(List.of(), null);
        }
        StringBuilder sql = new StringBuilder(COLUMNS);
        List<Object> values = new ArrayList<>();
        if (search != null) {
            sql.append(" AND (strpos(lower(u.name), ?) > 0 OR strpos(lower(u.email), ?) > 0"
                    + " OR strpos(lower(coalesce(u.job_title, '')), ?) > 0)");
            values.add(search);
            values.add(search);
            values.add(search);
        }
        if (f.department() != null) {
            sql.append(" AND m.department_id = ?");
            values.add(f.department());
        }
        if (f.branch() != null) {
            sql.append(" AND u.scope = 'limited' AND EXISTS (SELECT 1 FROM app.user_scope x LEFT JOIN app.room r"
                    + " ON r.organization_id = x.organization_id AND r.id = x.room_id"
                    + " WHERE x.user_id = u.id AND (x.branch_id = ? OR r.branch_id = ?))");
            values.add(f.branch());
            values.add(f.branch());
        }
        if (after != null) {
            sql.append(" AND (lower(u.name), u.id) > (SELECT lower(a.name), a.id FROM app.user_account a"
                    + " WHERE a.id = ?)");
            values.add(after);
        }
        sql.append(" ORDER BY lower(u.name), u.id LIMIT ?");
        values.add(size + 1);
        return storage.inOrganization(reader.organization(), Access.READ_ONLY, s -> {
            List<Row> rows = s.query(sql.toString(), values.toArray());
            List<Row> page = rows.subList(0, Math.min(size, rows.size()));
            Map<UUID, ScopeView> scopes = scopes(s, page);
            List<Person> items = new ArrayList<>();
            for (Row r : page) {
                UUID id = r.getUuid("id");
                items.add(new Person(id, r.getString("name"), r.getString("email"), r.getString("job_title"),
                        r.getString("work_phone"), Permissions.apiRole(r.getString("role")), r.getString("custom_role_name"),
                        r.getUuid("department_id"), r.getString("department_name"),
                        scopes.getOrDefault(id, ScopeView.ORGANIZATION)));
            }
            UUID next = rows.size() > size ? items.get(items.size() - 1).id() : null;
            return new Page(List.copyOf(items), next);
        });
    }

    /** The scopes of the limited people of a page, read in one statement. */
    private static Map<UUID, ScopeView> scopes(StorageSession s, List<Row> page) {
        String limited = page.stream().filter(r -> "limited".equals(r.getString("scope")))
                .map(r -> r.getUuid("id").toString()).collect(Collectors.joining(","));
        Map<UUID, ScopeView> answer = new HashMap<>();
        if (limited.isEmpty()) {
            return answer;
        }
        Map<UUID, List<ScopeEntry>> branches = new HashMap<>();
        Map<UUID, List<ScopeEntry>> rooms = new HashMap<>();
        for (Row r : s.query("SELECT x.user_id, b.id AS branch_id, b.name AS branch_name, o.id AS room_id,"
                + " o.name AS room_name, o.branch_id AS room_branch FROM app.user_scope x"
                + " LEFT JOIN app.branch b ON b.organization_id = x.organization_id AND b.id = x.branch_id"
                + " LEFT JOIN app.room o ON o.organization_id = x.organization_id AND o.id = x.room_id"
                + " WHERE x.user_id = ANY (string_to_array(?, ',')::uuid[])", limited)) {
            UUID user = r.getUuid("user_id");
            if (r.getUuid("branch_id") != null) {
                branches.computeIfAbsent(user, k -> new ArrayList<>()).add(new ScopeEntry(r.getUuid("branch_id"),
                        r.getString("branch_name"), r.getUuid("branch_id")));
            } else if (r.getUuid("room_id") != null) {
                rooms.computeIfAbsent(user, k -> new ArrayList<>()).add(new ScopeEntry(r.getUuid("room_id"),
                        r.getString("room_name"), r.getUuid("room_branch")));
            }
        }
        for (Row r : page) {
            if (!"limited".equals(r.getString("scope"))) {
                continue;
            }
            UUID id = r.getUuid("id");
            answer.put(id, new ScopeView(false, sorted(branches.get(id)), sorted(rooms.get(id))));
        }
        return answer;
    }

    private static List<ScopeEntry> sorted(List<ScopeEntry> entries) {
        if (entries == null) {
            return List.of();
        }
        entries.sort(Comparator.comparing(ScopeEntry::name, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(entries);
    }

    /** The search text in lower case, or {@code null} for none. */
    static String search(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (text.length() > MAX_SEARCH || text.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidInput("search");
        }
        return text.toLowerCase(Locale.ROOT);
    }
}
