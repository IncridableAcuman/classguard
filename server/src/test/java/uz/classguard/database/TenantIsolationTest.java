package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Tenant isolation over every table, with data of two organizations and of the platform, on the real PostgreSQL
 * with the real application account (DATABASE_ARCHITECTURE §3, §3.4; AT-019, AT-020; readiness plan §5). The tables
 * are read from the database, so a new table is covered at once: it needs a row rule of the right form and, if it
 * belongs to an organization, rows in the seed below.
 */
class TenantIsolationTest {

    /** Tables without row rules, with their written reason (as in AT-019). */
    private static final List<String> EXCEPTIONS = List.of("app.databasechangelog", "app.databasechangeloglock",
            "app.structure_version");

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static OrganizationId a;
    private static OrganizationId b;
    /** Customer table → column with the organization. */
    private static final Map<String, String> CUSTOMER = new LinkedHashMap<>();
    private static final List<String> PLATFORM = new ArrayList<>();

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        a = organization("tenant-a");
        b = organization("tenant-b");
        for (OrganizationId org : List.of(a, b)) {
            String id = "'" + org.value() + "'";
            sql("WITH u AS (INSERT INTO app.user_account (organization_id, id, email, name, role, state,"
                    + " password_hash, created_at, revision) VALUES (" + id + ", gen_random_uuid(), 'u@example.org',"
                    + " 'U', 'owner', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1) RETURNING id),"
                    + " s AS (INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at,"
                    + " last_activity_at) SELECT " + id + ", gen_random_uuid(), u.id, encode(sha256(gen_random_uuid()"
                    + "::text::bytea), 'hex'), now(), now() FROM u)"
                    + " INSERT INTO app.user_known_browser (organization_id, id, user_id, value_hash, started_at,"
                    + " expires_at) SELECT " + id + ", gen_random_uuid(), u.id, encode(sha256(gen_random_uuid()::text"
                    + "::bytea), 'hex'), now(), now() + interval '1 day' FROM u;"
                    + " INSERT INTO app.organization_audit_window (organization_id, window_start, first_at, last_at)"
                    + " VALUES (" + id + ", to_timestamp(0), to_timestamp(0), to_timestamp(0));"
                    + " INSERT INTO app.organization_audit_window_account (organization_id, window_start, account_id)"
                    + " VALUES (" + id + ", to_timestamp(0), gen_random_uuid());"
                    + " INSERT INTO app.context_check (organization_id, id, note) VALUES (" + id + ", 1, 'x');");
            // Identity completion (0027, D-181 to D-184): factor, recovery code, notice and network of the seed user.
            sql("INSERT INTO app.user_second_factor (organization_id, user_id, secret_ciphertext, key_id, created_at)"
                    + " SELECT " + id + ", u.id, repeat('A', 24), '0123456789abcdef', now() FROM app.user_account u"
                    + " WHERE u.organization_id = " + id + ";"
                    + " INSERT INTO app.user_recovery_code (organization_id, id, user_id, code_hash, created_at)"
                    + " SELECT " + id + ", gen_random_uuid(), u.id, chr(36) || 'argon2id' || chr(36), now()"
                    + " FROM app.user_account u WHERE u.organization_id = " + id + ";"
                    + " INSERT INTO app.user_notice (organization_id, id, user_id, kind, details, created_at)"
                    + " SELECT " + id + ", gen_random_uuid(), u.id, 'unusual_sign_in', '{}', now()"
                    + " FROM app.user_account u WHERE u.organization_id = " + id + ";"
                    + " INSERT INTO app.user_sign_in_network (organization_id, user_id, network, last_seen_at)"
                    + " SELECT " + id + ", u.id, '192.0.2.0/24', now() FROM app.user_account u"
                    + " WHERE u.organization_id = " + id + ";");
            // Device tables (0014, M4-1 enrollment): a device with its credential and history in each organization.
            sql("WITH d AS (INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at,"
                    + " suspected_copy, revision) VALUES (" + id + ", gen_random_uuid(), 'PC', 'linux', 'pending',"
                    + " 'corporate', now(), false, 1) RETURNING id),"
                    + " c AS (INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint,"
                    + " started_at) SELECT " + id + ", gen_random_uuid(), d.id, encode(sha256(gen_random_uuid()::text"
                    + "::bytea), 'hex'), now() FROM d)"
                    + " INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                    + " SELECT " + id + ", gen_random_uuid(), d.id, now(), 'enrolled', 'Enrolled' FROM d;"
                    // Inventory (0031, FR-INV-001) of the seed device.
                    + " INSERT INTO app.device_inventory (organization_id, device_id, collected_at, received_at,"
                    + " confirmed_at, model, unknown) SELECT " + id + ", d.id, now(), now(), now(), 'Seed model', '{}'"
                    + " FROM app.device d WHERE d.organization_id = " + id + ";"
                    // Setting result (0057, D-240) of the seed device.
                    + " INSERT INTO app.device_setting_result (organization_id, device_id, setting, result,"
                    + " rules_checksum, reported_at, received_at) SELECT " + id + ", d.id, 'firewall', 'applied', '"
                    + "a".repeat(64) + "', now(), now() FROM app.device d WHERE d.organization_id = " + id + ";"
                    // Installed software (0035, FR-INV-001 AC-07.2) of the seed device.
                    + " INSERT INTO app.device_software (organization_id, device_id, name, version) SELECT " + id
                    + ", d.id, 'Seed program', '1.0' FROM app.device d WHERE d.organization_id = " + id + ";"
                    // Metrics (0036, map section 10) of the seed device: one sample and its hour.
                    + " INSERT INTO app.device_metric (organization_id, device_id, received_at, period_seconds, cpu_avg)"
                    + " SELECT " + id + ", d.id, now(), 300, 12.5 FROM app.device d WHERE d.organization_id = " + id + ";"
                    + " INSERT INTO app.device_metric_hour (organization_id, device_id, hour_start, samples)"
                    + " SELECT " + id + ", d.id, date_trunc('hour', now()), 1 FROM app.device d"
                    + " WHERE d.organization_id = " + id + ";"
                    // Disk and battery health (0077, D-271) of the seed device.
                    + " INSERT INTO app.device_health (organization_id, device_id, read_at, battery_health)"
                    + " SELECT " + id + ", d.id, now(), 80 FROM app.device d WHERE d.organization_id = " + id + ";"
                    + " INSERT INTO app.device_disk_health (organization_id, device_id, position, name, status)"
                    + " SELECT " + id + ", d.id, 0, 'disk 0', 'ok' FROM app.device d WHERE d.organization_id = " + id
                    + ";"
                    // Disk health history (0085, map 23.2): one day of the seed device's disk.
                    + " INSERT INTO app.device_disk_day (organization_id, device_id, day, name, status, wear_percent)"
                    + " SELECT " + id + ", d.id, current_date, 'disk 0', 'ok', 10 FROM app.device d"
                    + " WHERE d.organization_id = " + id + ";"
                    // Map 23 part 2 (0083, D-281): a busy program, an update and an error count of the seed device.
                    + " INSERT INTO app.device_program_sample (organization_id, device_id, received_at, name, cpu,"
                    + " memory_bytes) SELECT " + id + ", d.id, now(), 'app.exe', 1, 1 FROM app.device d"
                    + " WHERE d.organization_id = " + id + ";"
                    + " INSERT INTO app.device_update (organization_id, device_id, name, installed_at)"
                    + " SELECT " + id + ", d.id, 'KB1', now() FROM app.device d WHERE d.organization_id = " + id + ";"
                    + " INSERT INTO app.device_error_count (organization_id, device_id, received_at, span_start, source,"
                    + " event_id, count) SELECT " + id + ", d.id, now(), now(), 'disk', 7, 1 FROM app.device d"
                    + " WHERE d.organization_id = " + id + ";"
                    // Smart Bell (0080, D-275): the setting and the seed device as a bell computer.
                    + " INSERT INTO app.bell_setting (organization_id, enabled, at_start, at_end, warning_minutes, sound,"
                    + " changed_at, changed_by_name, revision) VALUES (" + id + ", true, true, true, 5, 'bell', now(),"
                    + " 'X', 1);"
                    + " INSERT INTO app.bell_device (organization_id, device_id, added_at)"
                    + " SELECT " + id + ", d.id, now() FROM app.device d WHERE d.organization_id = " + id + ";");
            // Alerts (0040, map section 12): an open alert of the seed device, the kinds and a user's muted kinds.
            sql("INSERT INTO app.device_alert (organization_id, id, device_id, kind, level, opened_at, seen_at)"
                    + " SELECT " + id + ", gen_random_uuid(), d.id, 'disk_low', 'warning', now(), now()"
                    + " FROM app.device d WHERE d.organization_id = " + id + ";"
                    + " INSERT INTO app.alert_setting (organization_id, disabled_kinds, changed_at, revision)"
                    + " VALUES (" + id + ", '{}', now(), 1);"
                    + " INSERT INTO app.user_alert_preference (organization_id, user_id, muted_kinds)"
                    + " SELECT " + id + ", u.id, '{}' FROM app.user_account u WHERE u.organization_id = " + id
                    + " LIMIT 1;");
            // API tokens (0051, map 19.1): one active token.
            sql("INSERT INTO app.api_token (organization_id, id, name, prefix, token_hash, permissions, created_by,"
                    + " created_by_name, created_at, expires_at) VALUES (" + id + ", gen_random_uuid(), 'Seed',"
                    + " 'cg_abcdef', md5(random()::text) || md5(random()::text), '{device.read}', gen_random_uuid(),"
                    + " 'Seed', now(), now() + interval '30 days');");
            // Webhooks and SIEM export (0052, map 19.4, 19.7): one address with one delivery, the cursor, the SIEM.
            sql("INSERT INTO app.webhook_endpoint (organization_id, id, name, url, events, enabled, secret_version,"
                    + " created_at, created_by_name, changed_at, revision) VALUES (" + id + ", gen_random_uuid(),"
                    + " 'Seed', 'https://example.org/h', '{alert.opened}', true, 1, now(), 'Seed', now(), 1);"
                    + " INSERT INTO app.webhook_delivery (organization_id, id, endpoint_id, event_key, event_type,"
                    + " payload, created_at, state, next_attempt_at) SELECT " + id + ", gen_random_uuid(), e.id, 'k',"
                    + " 'test', '{}', now(), 'queued', now() FROM app.webhook_endpoint e WHERE e.organization_id = "
                    + id + ";"
                    + " INSERT INTO app.integration_cursor (organization_id, audit_position, alert_since) VALUES ("
                    + id + ", 0, now());"
                    + " INSERT INTO app.siem_setting (organization_id, enabled, host, port, changed_at, revision,"
                    + " audit_position, alert_since) VALUES (" + id + ", false, 'siem.example.org', 6514, now(), 1,"
                    + " 0, now());");
            // E-mail of alerts (0046, map 12.7): the SMTP server and one queued e-mail.
            sql("INSERT INTO app.email_setting (organization_id, enabled, host, port, security, from_address,"
                    + " changed_at, revision) VALUES (" + id + ", false, 'smtp.example.org', 587, 'starttls',"
                    + " 'a@example.org', now(), 1);"
                    + " INSERT INTO app.email_message (organization_id, id, reason, recipient, subject, body,"
                    + " created_at, state, next_attempt_at) VALUES (" + id + ", gen_random_uuid(), 'test',"
                    + " 'u@example.org', 'S', 'B', now(), 'queued', now());"
                    // Waiting second reset (0061, FR-IAM-009/4) of a user of the organization.
                    + " INSERT INTO app.pending_reset (organization_id, id, user_id, kind, requested_by,"
                    + " requested_at, effective_at) SELECT organization_id, gen_random_uuid(), id, 'factor', id, now(),"
                    + " now() + interval '24 hours' FROM app.user_account WHERE organization_id = " + id + " LIMIT 1;"
                    // Access recovery by the Platform Operator (0062, D-247) for a user of the organization.
                    + " INSERT INTO app.access_recovery (organization_id, id, user_id, lost, code_hash, contact,"
                    + " contact_note, started_by, started_at, wait_hours, wait_from, checked_at) SELECT organization_id,"
                    + " gen_random_uuid(), id, 'password', 'h', 'phone', 'called', id, now(), 24, now(), now()"
                    + " FROM app.user_account WHERE organization_id = " + id + " LIMIT 1;"
                    // E-mail verification (0058, D-243): a code of a user of the organization.
                    + " INSERT INTO app.email_verification (organization_id, user_id, code_hash, sent_at, expires_at)"
                    + " SELECT organization_id, id, repeat('a', 64), now(), now() + interval '15 minutes'"
                    + " FROM app.user_account WHERE organization_id = " + id + " LIMIT 1;");
            // Report schedules (0041, map section 15): a schedule and a stored run.
            sql("INSERT INTO app.report_schedule (organization_id, id, report_id, frequency, period_days, next_run_at,"
                    + " created_at, created_by, created_by_name) VALUES (" + id + ", gen_random_uuid(), 'devices',"
                    + " 'weekly', 7, now(), now(), gen_random_uuid(), 'Seed');"
                    + " INSERT INTO app.report_run (organization_id, id, report_id, generated_at, content, rows_count)"
                    + " VALUES (" + id + ", gen_random_uuid(), 'devices', now(), 'seed', 0);");
            // Dashboard (0042, map section 14): a line of history and a user's widgets.
            sql("INSERT INTO app.organization_daily_statistic (organization_id, day, devices, active, online,"
                    + " seen_last_day, open_critical, open_warning, devices_unwanted, rules_current, rules_total,"
                    + " recorded_at) VALUES (" + id + ", current_date, 1, 1, 0, 1, 0, 1, 0, 0, 1, now());"
                    + " INSERT INTO app.user_dashboard (organization_id, user_id, widgets, changed_at, revision)"
                    + " SELECT " + id + ", u.id, '{devices}', now(), 1 FROM app.user_account u"
                    + " WHERE u.organization_id = " + id + " LIMIT 1;");
            // Subscription (0049, map section 17): the trial and its event come with the organization; a code and
            // an invoice here.
            sql("INSERT INTO app.activation_code (organization_id, id, code_hash, plan_id, plan_name, device_limit,"
                    + " period_days, state, created_at, created_by_name, expires_at) VALUES (" + id
                    + ", gen_random_uuid(), encode(sha256(gen_random_uuid()::text::bytea), 'hex'), gen_random_uuid(),"
                    + " 'P', 10, 30, 'open', now(), 'O', now() + interval '30 days');"
                    + " INSERT INTO app.invoice (organization_id, id, number, issued_at, plan_id, plan_name,"
                    + " device_limit, period_days, periods, amount_uzs, state, issued_by_name, revision) VALUES (" + id
                    + ", gen_random_uuid(), 'CG-20261226-' || upper(substr(md5(random()::text), 1, 6)), now(),"
                    + " gen_random_uuid(), 'P', 10, 30, 1, 0, 'issued', 'O', 1);");
            // Unwanted software list (0037, APP-01).
            sql("INSERT INTO app.unwanted_software (organization_id, id, pattern, created_at, created_by_name)"
                    + " VALUES (" + id + ", gen_random_uuid(), 'Seed', now(), 'Seed');");
            // Security incidents (0047, map 13.15): an incident with a note.
            sql("WITH i AS (INSERT INTO app.security_incident (organization_id, id, title, severity, state, opened_at,"
                    + " opened_by, opened_by_name, changed_at, changed_by_name, revision) VALUES (" + id
                    + ", gen_random_uuid(), 'Seed', 'low', 'open', now(), gen_random_uuid(), 'Seed', now(), 'Seed', 1)"
                    + " RETURNING id) INSERT INTO app.security_incident_note (organization_id, id, incident_id,"
                    + " written_at, author_id, author_name, text) SELECT " + id + ", gen_random_uuid(), i.id, now(),"
                    + " gen_random_uuid(), 'Seed', 'Seed' FROM i;");
            // Groups, policies, enrollment tokens and password resets (0013 to 0016), so that every customer table
            // has rows of both organizations.
            sql("WITH g AS (INSERT INTO app.device_group (organization_id, id, name, created_at, revision) VALUES ("
                    + id + ", gen_random_uuid(), 'Seed group', now(), 1) RETURNING id),"
                    + " m AS (INSERT INTO app.device_group_member (organization_id, group_id, device_id, added_at)"
                    + " SELECT " + id + ", g.id, d.id, now() FROM g, app.device d WHERE d.organization_id = " + id
                    + "),"
                    + " p AS (INSERT INTO app.policy (organization_id, id, name, draft_changed_at,"
                    + " draft_changed_by_name, created_at, revision) VALUES (" + id + ", gen_random_uuid(), 'Seed',"
                    + " now(), 'X', now(), 1) RETURNING id),"
                    + " v AS (INSERT INTO app.policy_version (organization_id, policy_id, version, published_at,"
                    + " published_by, published_by_name, firewall) SELECT " + id + ", p.id, 1, now(),"
                    + " gen_random_uuid(), 'X', true FROM p)"
                    + " INSERT INTO app.policy_assignment (organization_id, policy_id, group_id, assigned_at)"
                    + " SELECT " + id + ", p.id, g.id, now() FROM p, g;"
                    // Branches and rooms (0021, classroom track C-1), with the seed device in the room.
                    + " WITH br AS (INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ("
                    + id + ", gen_random_uuid(), 'Seed branch', now(), 1) RETURNING id),"
                    + " r AS (INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision)"
                    + " SELECT " + id + ", gen_random_uuid(), br.id, 'Seed room', now(), 1 FROM br RETURNING id)"
                    + " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at) SELECT " + id
                    + ", d.id, r.id, now() FROM r, app.device d WHERE d.organization_id = " + id + ";"
                    // Buildings, floors and departments (0029, map section 3): the seed room in all of them.
                    + " WITH bu AS (INSERT INTO app.building (organization_id, id, branch_id, name, created_at, revision)"
                    + " SELECT " + id + ", gen_random_uuid(), b.id, 'Seed building', now(), 1 FROM app.branch b"
                    + " WHERE b.organization_id = " + id + " RETURNING id, branch_id),"
                    + " fl AS (INSERT INTO app.floor (organization_id, id, building_id, name, level, created_at, revision)"
                    + " SELECT " + id + ", gen_random_uuid(), bu.id, 'Seed floor', 1, now(), 1 FROM bu RETURNING id, building_id)"
                    + " UPDATE app.room r SET building_id = fl.building_id, floor_id = fl.id FROM fl"
                    + " WHERE r.organization_id = " + id + ";"
                    + " WITH de AS (INSERT INTO app.department (organization_id, id, name, created_at, revision) VALUES ("
                    + id + ", gen_random_uuid(), 'Seed department', now(), 1) RETURNING id),"
                    + " dr AS (INSERT INTO app.department_room (organization_id, room_id, department_id) SELECT " + id
                    + ", r.id, de.id FROM de, app.room r WHERE r.organization_id = " + id + ")"
                    + " INSERT INTO app.department_member (organization_id, user_id, department_id) SELECT " + id
                    + ", u.id, de.id FROM de, app.user_account u WHERE u.organization_id = " + id + ";"
                    // Room-device API (0081, D-277): a sensor of the seed room, its values, counts and an event.
                    + " WITH se AS (INSERT INTO app.room_sensor (organization_id, id, room_id, name, kind, prefix,"
                    + " token_hash, created_at, created_by_name) SELECT " + id + ", gen_random_uuid(), r.id, 'Seed sensor',"
                    + " 'camera', 'cgr_seed00', encode(sha256(gen_random_uuid()::text::bytea), 'hex'), now(), 'X'"
                    + " FROM app.room r WHERE r.organization_id = " + id + " RETURNING id, room_id),"
                    + " co AS (INSERT INTO app.room_condition (organization_id, room_id, people, people_at) SELECT " + id
                    + ", se.room_id, 12, now() FROM se),"
                    + " cd AS (INSERT INTO app.room_count_day (organization_id, room_id, day, entries, exits) SELECT " + id
                    + ", se.room_id, current_date, 3, 1 FROM se)"
                    + " INSERT INTO app.room_event (organization_id, id, room_id, sensor_id, kind, occurred_at,"
                    + " received_at) SELECT " + id + ", gen_random_uuid(), se.room_id, se.id, 'unusual', now(), now()"
                    + " FROM se;"
                    // Room alerts (0084, map 22.3, 22.5, D-283): the organization's limits and an open alert.
                    + " INSERT INTO app.room_alert_setting (organization_id, co2_warning, co2_critical, temperature_min,"
                    + " temperature_max, humidity_min, humidity_max, changed_at, changed_by_name, revision) VALUES ("
                    + id + ", 1000, 1500, 18, 26, 30, 60, now(), 'X', 1);"
                    + " INSERT INTO app.room_alert (organization_id, id, room_id, kind, level, opened_at, seen_at)"
                    + " SELECT " + id + ", gen_random_uuid(), r.id, 'co2_high', 'warning', now(), now() FROM app.room r"
                    + " WHERE r.organization_id = " + id + ";"
                    // Custom roles and scopes (0028, map section 2): a role, the seed user limited to the seed room,
                    // and a limited invitation for the same room.
                    + " INSERT INTO app.custom_role (organization_id, id, name, permissions, created_at, revision)"
                    + " VALUES (" + id + ", gen_random_uuid(), 'Seed role', '{device.read}', now(), 1);"
                    + " INSERT INTO app.user_scope (organization_id, id, user_id, room_id) SELECT " + id
                    + ", gen_random_uuid(), u.id, r.id FROM app.user_account u, app.room r WHERE u.organization_id = "
                    + id + " AND r.organization_id = " + id + " AND u.email = 'u@example.org';"
                    + " WITH i AS (INSERT INTO app.invitation (organization_id, id, email, role, scope, first_owner,"
                    + " token_hash, created_at, expires_at, state, revision) VALUES (" + id + ", gen_random_uuid(),"
                    + " 'scoped@example.org', 'read_only', 'limited', false,"
                    + " encode(sha256(gen_random_uuid()::text::bytea), 'hex'), now(), now() + interval '72 hours',"
                    + " 'open', 1) RETURNING id)"
                    + " INSERT INTO app.invitation_scope (organization_id, id, invitation_id, room_id) SELECT " + id
                    + ", gen_random_uuid(), i.id, r.id FROM i, app.room r WHERE r.organization_id = " + id + ";"
                    // Website rules (0022, classroom track C-2): a published set used by the seed room.
                    + " WITH s AS (INSERT INTO app.site_rule_set (organization_id, id, name, draft_mode, draft_domains,"
                    + " draft_pages, draft_changed_at, draft_changed_by_name, current_version, created_at, revision)"
                    + " VALUES (" + id + ", gen_random_uuid(), 'Seed rules', 'block', '{games.example}', '{}', now(),"
                    + " 'X', 1, now(), 1) RETURNING id),"
                    + " v AS (INSERT INTO app.site_rule_version (organization_id, rule_set_id, version, mode, domains,"
                    + " pages, published_at, published_by, published_by_name) SELECT " + id + ", s.id, 1, 'block',"
                    + " '{games.example}', '{}', now(), gen_random_uuid(), 'X' FROM s)"
                    + " INSERT INTO app.room_site_rules (organization_id, room_id, rule_set_id, assigned_at)"
                    + " SELECT " + id + ", r.id, s.id, now() FROM s, app.room r WHERE r.organization_id = " + id + ";"
                    // Lesson timetables (0026, classroom track C-3): the time zone and one lesson in the seed room.
                    + " INSERT INTO app.timetable_setting (organization_id, time_zone, changed_at, changed_by_name,"
                    + " revision) VALUES (" + id + ", 'Asia/Tashkent', now(), 'X', 1);"
                    + " INSERT INTO app.room_timetable (organization_id, room_id, changed_at, changed_by_name, revision)"
                    + " SELECT " + id + ", r.id, now(), 'X', 1 FROM app.room r WHERE r.organization_id = " + id + ";"
                    + " INSERT INTO app.room_lesson (organization_id, id, room_id, weekday, starts_at, ends_at,"
                    + " rule_set_id) SELECT " + id + ", gen_random_uuid(), t.room_id, 1, '08:30', '09:15', s.id"
                    + " FROM app.room_timetable t, app.site_rule_set s WHERE t.organization_id = " + id
                    + " AND s.organization_id = " + id + ";"
                    // DNS filter switch and one block count of the seed device and set (0068, D-261, D-262).
                    + " INSERT INTO app.web_filter_setting (organization_id, dns_filter, changed_at, changed_by_name,"
                    + " revision) VALUES (" + id + ", true, now(), 'X', 1);"
                    + " INSERT INTO app.web_block_count (organization_id, device_id, rule_set_id, day, count, received_at)"
                    + " SELECT " + id + ", d.id, s.id, current_date, 3, now() FROM app.device d, app.site_rule_set s"
                    + " WHERE d.organization_id = " + id + " AND s.organization_id = " + id + ";"
                    // Rule set levels (0033, map section 7): the seed set on the organization, branch, group, device.
                    + " INSERT INTO app.organization_site_rules (organization_id, rule_set_id, assigned_at) SELECT "
                    + id + ", s.id, now() FROM app.site_rule_set s WHERE s.organization_id = " + id + ";"
                    + " INSERT INTO app.branch_site_rules (organization_id, branch_id, rule_set_id, assigned_at)"
                    + " SELECT " + id + ", b.id, s.id, now() FROM app.branch b, app.site_rule_set s"
                    + " WHERE b.organization_id = " + id + " AND s.organization_id = " + id + ";"
                    + " INSERT INTO app.group_site_rules (organization_id, group_id, rule_set_id, priority, assigned_at)"
                    + " SELECT " + id + ", g.id, s.id, 10, now() FROM app.device_group g, app.site_rule_set s"
                    + " WHERE g.organization_id = " + id + " AND s.organization_id = " + id + ";"
                    + " INSERT INTO app.device_site_rules (organization_id, device_id, rule_set_id, assigned_at)"
                    + " SELECT " + id + ", d.id, s.id, now() FROM app.device d, app.site_rule_set s"
                    + " WHERE d.organization_id = " + id + " AND s.organization_id = " + id + ";"
                    + " INSERT INTO app.enrollment_token (organization_id, id, token_hash, state, created_at,"
                    + " created_by, created_by_name, expires_at) SELECT " + id + ", gen_random_uuid(),"
                    + " encode(sha256(gen_random_uuid()::text::bytea), 'hex'), 'open', now(), u.id, 'U',"
                    + " now() + interval '24 hours' FROM app.user_account u WHERE u.organization_id = " + id
                    + " LIMIT 1;"
                    // Room enrollment codes (0032, C-7): a code of the seed room, used by the seed device.
                    + " WITH c AS (INSERT INTO app.room_enrollment_code (organization_id, id, room_id, code_hash, state,"
                    + " max_uses, use_count, created_at, created_by, created_by_name, expires_at, last_used_at)"
                    + " SELECT " + id + ", gen_random_uuid(), r.id, encode(sha256(gen_random_uuid()::text::bytea),"
                    + " 'hex'), 'open', 50, 1, now(), u.id, 'U', now() + interval '7 days', now()"
                    + " FROM app.room r, app.user_account u WHERE r.organization_id = " + id
                    + " AND u.organization_id = " + id + " AND u.email = 'u@example.org' RETURNING id)"
                    + " INSERT INTO app.room_enrollment_code_use (organization_id, device_id, code_id, used_at)"
                    + " SELECT " + id + ", d.id, c.id, now() FROM c, app.device d WHERE d.organization_id = " + id
                    + " LIMIT 1;"
                    // Trusted rules keys (0066, map 7.17) of the seed device.
                    + " INSERT INTO app.device_rules_key (organization_id, device_id, key_ids, reported_at) SELECT "
                    + id + ", d.id, '0123456789abcdef', now() FROM app.device d WHERE d.organization_id = " + id
                    + " LIMIT 1;"
                    // Typed device tasks (0039, map section 11): a lock task of the seed device.
                    + " INSERT INTO app.device_task (organization_id, id, device_id, kind, state, created_at,"
                    + " created_by, created_by_name, expires_at) SELECT " + id + ", gen_random_uuid(), d.id, 'lock',"
                    + " 'waiting', now(), u.id, 'U', now() + interval '15 minutes' FROM app.device d, app.user_account u"
                    + " WHERE d.organization_id = " + id + " AND u.organization_id = " + id
                    + " AND u.email = 'u@example.org' LIMIT 1;"
                    // Software packages (0071, map 9.7): one package with one part.
                    + " WITH p AS (INSERT INTO app.software_package (organization_id, id, name, version, file_type,"
                    + " silent, size, state, created_at, created_by_name) VALUES (" + id + ", gen_random_uuid(), 'P',"
                    + " '1', 'exe', 'quiet', 1, 'uploading', now(), 'U') RETURNING organization_id, id)"
                    + " INSERT INTO app.software_package_part (organization_id, package_id, part, data)"
                    + " SELECT organization_id, id, 0, '\\x4d'::bytea FROM p;"
                    // Screen sessions (0076, map 11.7): an ended session of the seed device.
                    + " INSERT INTO app.screen_session (organization_id, id, device_id, requested_by, requested_by_name,"
                    + " state, created_at, answered_at, ended_at, end_reason) SELECT " + id + ", gen_random_uuid(),"
                    + " d.id, gen_random_uuid(), 'U', 'ended', now(), now(), now(), 'viewer' FROM app.device d"
                    + " WHERE d.organization_id = " + id + " LIMIT 1;"
                    + " WITH r AS (INSERT INTO app.user_account (organization_id, id, email, name, role, state,"
                    + " password_hash, created_at, revision) VALUES (" + id + ", gen_random_uuid(), 'r@example.org',"
                    + " 'R', 'read_only', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1) RETURNING id)"
                    + " INSERT INTO app.password_reset (organization_id, id, user_id, started_by, token_hash, reason,"
                    + " started_at, expires_at, state) SELECT " + id + ", gen_random_uuid(), r.id, u.id,"
                    + " encode(sha256(gen_random_uuid()::text::bytea), 'hex'), 'Seed', now(),"
                    + " now() + interval '1 hour', 'open' FROM r, app.user_account u WHERE u.organization_id = " + id
                    + " AND u.email = 'u@example.org';");
        }
        sql("INSERT INTO app.context_check (organization_id, id, note) VALUES (NULL, 1, 'platform');"
                + " INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind, state) VALUES"
                + " (gen_random_uuid(), repeat('a', 64), '192.0.2.1', now(), 'password', 'failure');"
                + " INSERT INTO app.telemetry_hour (kind, hour_start, hour_end, count) VALUES ('storage',"
                + " date_trunc('hour', now()), date_trunc('hour', now()) + interval '1 hour', 1);"
                + " INSERT INTO app.operator_account (id, email, name, state, password_hash, created_at, completed_at,"
                + " revision) VALUES (gen_random_uuid(), 'op@example.org', 'Op', 'active',"
                + " chr(36) || 'argon2id' || chr(36) || 'v=19', now(), now(), 1);"
                + " INSERT INTO app.job (name, next_start_at) VALUES ('tenant_check', now()) ON CONFLICT DO NOTHING;"
                + " INSERT INTO app.subscription_plan (id, name, device_limit, period_days, price_uzs, archived,"
                + " created_at, changed_at, changed_by_name, revision) VALUES (gen_random_uuid(), 'Seed plan', 10,"
                + " 30, 0, false, now(), now(), 'Op', 1);"
                + " INSERT INTO app.operator_setup_link (id, operator_id, token_hash, created_at, expires_at, state)"
                + " SELECT gen_random_uuid(), id, repeat('b', 64), now(), now() + interval '1 hour', 'open'"
                + " FROM app.operator_account;"
                + " INSERT INTO app.operator_session (id, operator_id, token_hash, started_at, last_activity_at)"
                + " SELECT gen_random_uuid(), id, repeat('c', 64), now(), now() FROM app.operator_account;"
                + " INSERT INTO app.operator_known_browser (id, operator_id, value_hash, started_at, expires_at)"
                + " SELECT gen_random_uuid(), id, repeat('d', 64), now(), now() + interval '1 day'"
                + " FROM app.operator_account;"
                + " INSERT INTO app.operator_second_factor (operator_id, secret_ciphertext, key_id, created_at)"
                + " SELECT id, repeat('A', 24), '0123456789abcdef', now() FROM app.operator_account;"
                + " INSERT INTO app.operator_recovery_code (id, operator_id, code_hash, created_at)"
                + " SELECT gen_random_uuid(), id, chr(36) || 'argon2id' || chr(36), now() FROM app.operator_account;"
                + " INSERT INTO app.sign_in_challenge (id, token_hash, account_id, step, canonical_email,"
                + " failure_key_hash, created_at, expires_at) SELECT gen_random_uuid(), repeat('e', 64), id, 'verify',"
                + " email, repeat('f', 64), now(), now() + interval '5 minutes' FROM app.operator_account;"
                + " INSERT INTO app.platform_audit_window (window_start, first_at, last_at) VALUES (to_timestamp(0),"
                + " to_timestamp(0), to_timestamp(0));"
                // 0045 (map 18): an inquiry from the public page; a platform table.
                + " INSERT INTO app.inquiry (id, created_at, name, phone, language, state, revision) VALUES"
                + " (gen_random_uuid(), now(), 'Seed', '+998 90 123 45 67', 'uz', 'new', 1);"
                // 0050 (D-224): a feature the Platform Operator turned off for organization A.
                + " INSERT INTO app.organization_feature_off (organization_id, feature, turned_off_at,"
                + " turned_off_by_name) VALUES ('" + a.value() + "', 'reports', now(), 'Op');"
                // 0059 (D-245): a Payme transaction of an invoice of organization A.
                + " INSERT INTO app.payment_transaction (provider, provider_id, organization_id, invoice_id,"
                + " invoice_number, amount_tiyin, state, provider_time, created_at) VALUES ('payme', 'seed1', '"
                + a.value() + "', gen_random_uuid(), 'CG-20260101-ABCDEF', 100, 1, now(), now());"
                // 0065 (map 6.10): an update key, a release with one part and one device's answer.
                + " INSERT INTO app.agent_update_key (key_id, public_key, changed_at, changed_by_name) VALUES"
                + " ('primary', decode(repeat('ab', 32), 'hex'), now(), 'Op');"
                + " INSERT INTO app.agent_release (id, version, os, arch, key_id, description, signature, size, sha256,"
                + " downgrade_allowed, state, stage, stage_started_at, repeated, created_at, created_by_name,"
                + " changed_at, changed_by_name, revision) VALUES ('00000000-0000-0000-0000-00000000a6e1', '1.0.0',"
                + " 'windows', 'amd64', 'primary', '{}'::bytea, decode(repeat('cd', 64), 'hex'), 1, repeat('a', 64),"
                + " false, 'rolling', 5, now(), false, now(), 'Op', now(), 'Op', 1);"
                + " INSERT INTO app.agent_release_part (release_id, part, data) VALUES"
                + " ('00000000-0000-0000-0000-00000000a6e1', 0, 'x'::bytea);"
                + " INSERT INTO app.agent_release_device (release_id, device_id, stage, repeated, fetched_at) VALUES"
                + " ('00000000-0000-0000-0000-00000000a6e1', gen_random_uuid(), 5, false, now());"
                // 0067 (map 6.4): an installer being uploaded, with one part.
                + " INSERT INTO app.agent_installer (id, version, size, state, created_at, created_by_name) VALUES"
                + " ('00000000-0000-0000-0000-00000000a6e2', '0.2.0', 1, 'uploading', now(), 'Op');"
                + " INSERT INTO app.agent_installer_part (installer_id, part, data) VALUES"
                + " ('00000000-0000-0000-0000-00000000a6e2', 0, 'x'::bytea);"
                // 0072 (map 8.6): a site category upload and a list, one part each.
                + " INSERT INTO app.site_category_upload (id, category, size, created_at, created_by_name) VALUES"
                + " ('00000000-0000-0000-0000-00000000a6e3', 'games', 1, now(), 'Op');"
                + " INSERT INTO app.site_category_upload_part (upload_id, part, data) VALUES"
                + " ('00000000-0000-0000-0000-00000000a6e3', 0, 'x'::bytea);"
                + " INSERT INTO app.site_category_list (category, domain_count, size, sha256, imported_at,"
                + " imported_by_name) VALUES ('games', 1, 20, repeat('a', 64), now(), 'Op');"
                + " INSERT INTO app.site_category_list_part (category, part, data) VALUES ('games', 0, 'x'::bytea);");
        for (String row : sql("""
                SELECT n.nspname || '.' || c.relname || '|' || coalesce((SELECT a.attname FROM pg_attribute a
                         WHERE a.attrelid = c.oid AND a.attname = 'organization_id' AND NOT a.attisdropped), '')
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p') AND NOT c.relispartition
                 ORDER BY 1;""").split("\n")) {
            String table = row.split("\\|", -1)[0];
            String column = row.split("\\|", -1)[1];
            if (EXCEPTIONS.contains(table) || table.equals("app.context_check")) {
                continue;
            }
            if (table.equals("app.organization")) {
                CUSTOMER.put(table, "id");
            } else if (table.equals("app.organization_feature_off")) {
                // 0050 (D-224): what the Platform Operator turned off per organization; read by the server in the
                // platform context only, never by organization users; a platform table.
                PLATFORM.add(table);
            } else if (table.equals("app.payment_transaction")) {
                // 0059 (D-245): a payment provider's transaction; the provider's calls come without an organization
                // context; a platform table.
                PLATFORM.add(table);
            } else if (table.equals("app.sign_in_challenge")) {
                // 0027: organization_id names the account's organization, but the second sign-in step is found by
                // the hash of its value before any organization context exists; a platform table.
                PLATFORM.add(table);
            } else if (!column.isEmpty()) {
                CUSTOMER.put(table, column);
            } else {
                PLATFORM.add(table);
            }
        }
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static OrganizationId organization(String name) {
        return ((CreationResult.Created) TestOrganizations.creation(storage, TestAuditLogs.real())
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static long adminCount(String table, String column, OrganizationId org) {
        return Long.parseLong(sql("SELECT count(*) FROM " + table + " WHERE " + column + " = '" + org.value() + "';"));
    }

    /** Every table, and every part of a divided table, has exactly one forced row rule of its kind. */
    @Test
    void everyTableHasOneRowRuleOfItsKind() {
        String[] rules = sql("""
                SELECT t.name || '|' || t.relrowsecurity || '|' || t.relforcerowsecurity || '|' || t.parent || '|'
                       || (SELECT count(*) FROM pg_policies pol WHERE pol.schemaname || '.' || pol.tablename = t.name
                           AND pol.permissive = 'PERMISSIVE')
                       || '|' || coalesce((SELECT string_agg(pol.permissive || ':' || pol.cmd || ':'
                       || (pol.qual = pol.with_check) || ':' || pol.qual, ';') FROM pg_policies pol
                       WHERE pol.schemaname || '.' || pol.tablename = t.name AND pol.permissive = 'PERMISSIVE'), '')
                  FROM (SELECT n.nspname || '.' || c.relname AS name, c.relrowsecurity, c.relforcerowsecurity,
                               coalesce((SELECT pn.nspname || '.' || pc.relname FROM pg_inherits i
                                  JOIN pg_class pc ON pc.oid = i.inhparent
                                  JOIN pg_namespace pn ON pn.oid = pc.relnamespace WHERE i.inhrelid = c.oid), '')
                                  AS parent
                          FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                         WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p')) t
                 WHERE t.name NOT IN ('app.databasechangelog', 'app.databasechangeloglock',
                       'app.structure_version', 'app.context_check')
                 ORDER BY 1;""").split("\n");
        assertThat(rules).hasSizeGreaterThan(20);
        // Restrictive rules only narrow what a permissive rule allows; the only ones are the insert rules of 0018
        // (a new device is pending, a new credential is not ended), for the application account, and those of 0060
        // (D-246): the operator setup account changes only operator accounts that still have a one-time password.
        assertThat(sql("""
                SELECT string_agg(schemaname || '.' || tablename || ' ' || policyname || ' ' || cmd || ' '
                       || roles::text, ',' ORDER BY tablename, policyname)
                  FROM pg_policies WHERE schemaname IN ('app', 'audit') AND permissive = 'RESTRICTIVE';"""))
                .isEqualTo("app.device device_insert_pending INSERT {classguard_app},"
                        + "app.device_credential device_credential_insert_new INSERT {classguard_app},"
                        + "app.operator_account operator_account_setup_insert INSERT {classguard_operator_setup},"
                        + "app.operator_account operator_account_setup_update UPDATE {classguard_operator_setup},"
                        + "app.operator_known_browser operator_known_browser_setup UPDATE {classguard_operator_setup},"
                        + "app.operator_recovery_code operator_recovery_code_setup DELETE {classguard_operator_setup},"
                        + "app.operator_second_factor operator_second_factor_setup DELETE {classguard_operator_setup},"
                        + "app.operator_session operator_session_setup UPDATE {classguard_operator_setup}");
        assertThat(CUSTOMER).as("customer tables found").containsKeys("app.organization", "app.user_account",
                "app.user_session", "app.user_known_browser", "audit.organization_record", "app.invitation");
        assertThat(PLATFORM).as("platform tables found").contains("audit.platform_record", "app.sign_in_failure",
                "app.operator_account", "app.telemetry_hour", "app.sign_in_serial");
        for (String line : rules) {
            String[] f = line.split("\\|", 6);
            String table = f[3].isEmpty() ? f[0] : f[3];
            assertThat(f[1] + f[2]).as(line + ": row rules enabled and forced").isEqualTo("truetrue");
            if (!f[3].isEmpty()) {
                // A part of a divided table: reached through its table, whose rule applies; read directly, its
                // forced row rules without a rule of its own show nothing (and the application has no right on it).
                assertThat(f[4]).as(line + ": a part has no rule of its own").isEqualTo("0");
                assertThat(sql("SELECT has_table_privilege('classguard_app', '" + f[0] + "', 'SELECT,INSERT,UPDATE,"
                        + "DELETE');")).as(line + ": no right on the part").isEqualTo("f");
                continue;
            }
            assertThat(f[4]).as(line + ": exactly one permissive rule").isEqualTo("1");
            assertThat(f[5]).as(line + ": permissive, for all commands, same rule for reading and writing")
                    .startsWith("PERMISSIVE:ALL:true:");
            String qual = f[5].substring("PERMISSIVE:ALL:true:".length());
            if (CUSTOMER.containsKey(table)) {
                assertThat(qual).as(line).contains("current_setting('classguard.context'::text, true) = 'organization'")
                        .contains(CUSTOMER.get(table) + " = (NULLIF(current_setting('classguard.organization_id'");
            } else {
                assertThat(PLATFORM).as(table + " is a platform table").contains(table);
                assertThat(qual).as(line)
                        .isEqualTo("(current_setting('classguard.context'::text, true) = 'platform'::text)");
            }
        }
    }

    /** Organization A sees all its rows and no row of B, in every customer table. */
    @Test
    void organizationASeesOnlyItsOwnRowsInEveryCustomerTable() {
        CUSTOMER.forEach((table, column) -> {
            assertThat(adminCount(table, column, b)).as(table + ": the seed has rows of B").isPositive();
            long seen = storage.inOrganization(a, Access.READ_ONLY, s -> s.queryOne(
                    "SELECT count(*) AS n FROM " + table).orElseThrow().getLong("n"));
            long ofB = storage.inOrganization(a, Access.READ_ONLY, s -> s.queryOne(
                    "SELECT count(*) AS n FROM " + table + " WHERE " + column + " = ?", b).orElseThrow()
                    .getLong("n"));
            assertThat(ofB).as(table + ": rows of B seen by A").isZero();
            assertThat(seen).as(table + ": all rows of A").isEqualTo(adminCount(table, column, a));
        });
    }

    /** Organization B changes and removes nothing of A, in every customer table. */
    @Test
    void organizationBChangesNothingOfA() {
        Map<String, Long> before = new LinkedHashMap<>();
        CUSTOMER.forEach((table, column) -> before.put(table, adminCount(table, column, a)));
        CUSTOMER.forEach((table, column) -> {
            for (String change : List.of("DELETE FROM " + table + " WHERE " + column + " = ?",
                    "UPDATE " + table + " SET " + column + " = " + column + " WHERE " + column + " = ?")) {
                try {
                    int changed = storage.inOrganization(b, Access.READ_WRITE, s -> s.update(change, a));
                    assertThat(changed).as(change).isZero();
                } catch (StorageException.NotPermitted refused) {
                    // No right for this change at all: also nothing changed.
                }
            }
        });
        CUSTOMER.forEach((table, column) -> assertThat(adminCount(table, column, a)).as(table)
                .isEqualTo(before.get(table)));
    }

    /** The platform context sees no customer row; an organization context sees no platform row. */
    @Test
    void platformAndOrganizationContextsDoNotMix() {
        CUSTOMER.keySet().forEach(table -> {
            long seen = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT count(*) AS n FROM " + table).orElseThrow().getLong("n"));
            assertThat(seen).as("platform: " + table).isZero();
        });
        for (String table : PLATFORM) {
            assertThat(Long.parseLong(sql("SELECT count(*) FROM " + table + ";"))).as(table + ": the seed has rows")
                    .isPositive();
            try {
                long seen = storage.inOrganization(a, Access.READ_ONLY, s -> s.queryOne(
                        "SELECT count(*) AS n FROM " + table).orElseThrow().getLong("n"));
                assertThat(seen).as("A: " + table).isZero();
            } catch (StorageException.NotPermitted refused) {
                // The application has no right to read this table at all.
            }
        }
    }

    /** Without a context the application account sees nothing in any table and adds nothing (no bypass). */
    @Test
    void withoutAContextTheApplicationSeesAndAddsNothing() {
        List<String> tables = new ArrayList<>(CUSTOMER.keySet());
        tables.addAll(PLATFORM);
        tables.add("app.context_check");
        String list = String.join(",", tables.stream().map(t -> "'" + t + "'").toList());
        var result = database.psql("classguard", "SET ROLE classguard_app;\n"
                + "DO $$ DECLARE t text; n bigint; seen text := ''; BEGIN\n"
                + " FOREACH t IN ARRAY ARRAY[" + list + "] LOOP\n"
                + "  BEGIN EXECUTE format('SELECT count(*) FROM %s', t) INTO n;\n"
                + "   IF n > 0 THEN seen := seen || t || '=' || n || ' '; END IF;\n"
                + "  EXCEPTION WHEN insufficient_privilege THEN NULL; END;\n"
                + " END LOOP;\n"
                + " IF seen <> '' THEN RAISE EXCEPTION 'visible without context: %', seen; END IF;\n"
                + "END $$;\n"
                + "SELECT current_setting('row_security');");
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
        assertThat(result.getStdout().strip()).as("row security is on").isEqualTo("on");
        var insert = database.psql("classguard", "SET ROLE classguard_app; INSERT INTO app.user_account"
                + " (organization_id, id, email, name, role, state, password_hash, created_at, revision) VALUES ('"
                + a.value() + "', gen_random_uuid(), 'x@example.org', 'X', 'owner', 'active',"
                + " chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);");
        assertThat(insert.getExitCode()).isNotZero();
        assertThat(insert.getStderr()).contains("row-level security");
    }
}
