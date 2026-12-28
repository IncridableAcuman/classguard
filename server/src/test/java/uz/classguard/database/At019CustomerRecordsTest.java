package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageException;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * AT-019 (FR-ORG-004/1): each type of customer record cannot be stored without an organization, with the real
 * application account. Also: every table of the schemas has forced row rules (DATABASE_ARCHITECTURE §3.4), and a
 * record of a foreign organization cannot be stored. The list grows with every customer table.
 */
class At019CustomerRecordsTest {

    private static final UUID ORG = UUID.fromString("0a0a0a0a-0000-4000-8000-00000000000a");
    private static final String HASH = "a".repeat(64);
    private static final String NOW = "now()";
    private static final String WINDOW = "to_timestamp(floor(extract(epoch FROM now()) / 900) * 900)";

    /** One valid insert per customer table, with the organization as the first parameter. */
    private static final List<String> CUSTOMER_INSERTS = List.of(
            "INSERT INTO app.organization (id, sign_in_name, display_name, state, created_at, revision)"
                    + " VALUES (?, 'at-019', 'AT-019', 'active', " + NOW + ", 1)",
            "INSERT INTO app.invitation (organization_id, id, email, role, first_owner, token_hash, created_at,"
                    + " expires_at, state, revision) VALUES (?, gen_random_uuid(), 'a@example.org', 'owner', true, '"
                    + HASH + "', " + NOW + ", " + NOW + " + interval '1 hour', 'open', 1)",
            "INSERT INTO app.organization_chain (organization_id, last_position, last_value) VALUES (?, 0, '" + HASH
                    + "')",
            "INSERT INTO app.device_group (organization_id, id, name, created_at, revision)"
                    + " VALUES (?, gen_random_uuid(), 'G', " + NOW + ", 1)",
            "INSERT INTO app.policy (organization_id, id, name, draft_changed_at, draft_changed_by_name, created_at,"
                    + " revision) VALUES (?, gen_random_uuid(), 'P', " + NOW + ", 'X', " + NOW + ", 1)",
            "INSERT INTO app.enrollment_token (organization_id, id, token_hash, state, created_at, created_by,"
                    + " created_by_name, expires_at) VALUES (?, gen_random_uuid(), '" + HASH + "', 'open', " + NOW
                    + ", gen_random_uuid(), 'U', " + NOW + " + interval '24 hours')",
            "INSERT INTO app.user_account (organization_id, id, email, name, role, state, password_hash, created_at,"
                    + " revision) VALUES (?, gen_random_uuid(), 'u@example.org', 'U', 'owner', 'active',"
                    + " chr(36) || 'argon2id' || chr(36) || 'v=19', " + NOW + ", 1)",
            "INSERT INTO app.user_session (organization_id, id, user_id, token_hash, started_at, last_activity_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), '" + HASH + "', " + NOW + ", " + NOW + ")",
            "INSERT INTO app.user_known_browser (organization_id, id, user_id, value_hash, started_at, expires_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), '" + HASH + "', " + NOW + ", " + NOW
                    + " + interval '1 day')",
            "INSERT INTO audit.organization_record (organization_id, position, id, stored_at, actor_kind, action,"
                    + " result, details, previous_value, chain_value) VALUES (?, 1, gen_random_uuid(), " + NOW
                    + ", 'system', 'a.b', 'success', '{}', '" + HASH + "', '" + HASH + "')",
            "INSERT INTO app.organization_audit_window (organization_id, window_start, first_at, last_at)"
                    + " VALUES (?, " + WINDOW + ", " + WINDOW + ", " + WINDOW + ")",
            "INSERT INTO app.organization_audit_window_account (organization_id, window_start, account_id)"
                    + " VALUES (?, " + WINDOW + ", gen_random_uuid())",
            // Device and policy tables (0013 to 0015, 0018): rows that point to another row fail on their keys too,
            // but the row rule refuses first, in both contexts.
            "INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                    + " revision) VALUES (?, gen_random_uuid(), 'D', 'linux', 'pending', 'corporate', " + NOW
                    + ", false, 1)",
            "INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, started_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), '" + HASH + "', " + NOW + ")",
            "INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ", 'enrolled', 'S')",
            "INSERT INTO app.device_group_member (organization_id, group_id, device_id, added_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ")",
            // Inventory (0031, FR-INV-001).
            "INSERT INTO app.device_inventory (organization_id, device_id, collected_at, received_at, confirmed_at,"
                    + " unknown) VALUES (?, gen_random_uuid(), " + NOW + ", " + NOW + ", " + NOW + ", '{}')",
            // Installed software (0035, FR-INV-001 AC-07.2).
            "INSERT INTO app.device_software (organization_id, device_id, name, version)"
                    + " VALUES (?, gen_random_uuid(), 'P', '1')",
            // Trusted rules keys (0066, map 7.17).
            "INSERT INTO app.device_rules_key (organization_id, device_id, key_ids, reported_at)"
                    + " VALUES (?, gen_random_uuid(), '0123456789abcdef', " + NOW + ")",
            // Typed device tasks (0039, map section 11).
            "INSERT INTO app.device_task (organization_id, id, device_id, kind, state, created_at, created_by,"
                    + " created_by_name, expires_at) VALUES (?, gen_random_uuid(), gen_random_uuid(), 'lock', 'waiting', "
                    + NOW + ", gen_random_uuid(), 'U', " + NOW + " + interval '15 minutes')",
            // Unwanted software list (0037, APP-01).
            // Alerts (0040, map section 12).
            "INSERT INTO app.device_alert (organization_id, id, device_id, kind, level, opened_at, seen_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 'disk_low', 'warning', " + NOW + ", " + NOW
                    + ")",
            "INSERT INTO app.alert_setting (organization_id, disabled_kinds, changed_at, revision)"
                    + " VALUES (?, '{}', " + NOW + ", 1)",
            "INSERT INTO app.user_alert_preference (organization_id, user_id, muted_kinds)"
                    + " VALUES (?, gen_random_uuid(), '{}')",
            // API tokens (0051, map 19.1).
            "INSERT INTO app.api_token (organization_id, id, name, prefix, token_hash, permissions, created_by,"
                    + " created_by_name, created_at, expires_at) VALUES (?, gen_random_uuid(), 'T', 'cg_abcdef',"
                    + " md5(random()::text) || md5(random()::text), '{device.read}', gen_random_uuid(), 'U', " + NOW
                    + ", " + NOW + " + interval '1 day')",
            // Webhooks and SIEM export (0052, map 19.4, 19.7).
            "INSERT INTO app.webhook_endpoint (organization_id, id, name, url, events, enabled, secret_version,"
                    + " created_at, created_by_name, changed_at, revision) VALUES (?, gen_random_uuid(), 'W',"
                    + " 'https://example.org/h', '{alert.opened}', true, 1, " + NOW + ", 'U', " + NOW + ", 1)",
            "INSERT INTO app.webhook_delivery (organization_id, id, endpoint_id, event_key, event_type, payload,"
                    + " created_at, state, next_attempt_at) VALUES (?, gen_random_uuid(), gen_random_uuid(), 'k',"
                    + " 'test', '{}', " + NOW + ", 'queued', " + NOW + ")",
            "INSERT INTO app.integration_cursor (organization_id, audit_position, alert_since) VALUES (?, 0, " + NOW
                    + ")",
            "INSERT INTO app.siem_setting (organization_id, enabled, host, port, changed_at, revision, audit_position,"
                    + " alert_since) VALUES (?, true, 'siem.example.org', 6514, " + NOW + ", 1, 0, " + NOW + ")",
            // E-mail of alerts (0046, map 12.7).
            "INSERT INTO app.email_setting (organization_id, enabled, host, port, security, from_address, changed_at,"
                    + " revision) VALUES (?, false, 'smtp.example.org', 587, 'starttls', 'a@example.org', " + NOW
                    + ", 1)",
            "INSERT INTO app.email_message (organization_id, id, reason, recipient, subject, body, created_at, state,"
                    + " next_attempt_at) VALUES (?, gen_random_uuid(), 'test', 'u@example.org', 'S', 'B', " + NOW
                    + ", 'queued', " + NOW + ")",
            // Report schedules and runs (0041, map section 15).
            "INSERT INTO app.report_schedule (organization_id, id, report_id, frequency, period_days, next_run_at,"
                    + " created_at, created_by, created_by_name) VALUES (?, gen_random_uuid(), 'devices', 'daily', 1, "
                    + NOW + ", " + NOW + ", gen_random_uuid(), 'U')",
            "INSERT INTO app.report_run (organization_id, id, report_id, generated_at, content, rows_count)"
                    + " VALUES (?, gen_random_uuid(), 'devices', " + NOW + ", 'x', 0)",
            // Subscription and licensing (0049, map section 17).
            "INSERT INTO app.subscription (organization_id, plan_id, plan_name, trial, device_limit, starts_at,"
                    + " ends_at, changed_at, revision) VALUES (?, NULL, 'Trial', true, 10, " + NOW + ", " + NOW
                    + " + interval '30 days', " + NOW + ", 1)",
            "INSERT INTO app.activation_code (organization_id, id, code_hash, plan_id, plan_name, device_limit,"
                    + " period_days, state, created_at, created_by_name, expires_at) VALUES (?, gen_random_uuid(), '"
                    + HASH + "', gen_random_uuid(), 'P', 10, 30, 'open', " + NOW + ", 'O', " + NOW
                    + " + interval '30 days')",
            "INSERT INTO app.invoice (organization_id, id, number, issued_at, plan_id, plan_name, device_limit,"
                    + " period_days, periods, amount_uzs, state, issued_by_name, revision) VALUES (?,"
                    + " gen_random_uuid(), 'CG-20261226-ABC123', " + NOW + ", gen_random_uuid(), 'P', 10, 30, 1, 0,"
                    + " 'issued', 'O', 1)",
            "INSERT INTO app.subscription_event (organization_id, id, occurred_at, kind, actor_name)"
                    + " VALUES (?, gen_random_uuid(), " + NOW + ", 'trial_started', 'O')",
            // Dashboard (0042, map section 14).
            "INSERT INTO app.organization_daily_statistic (organization_id, day, devices, active, online,"
                    + " seen_last_day, open_critical, open_warning, devices_unwanted, rules_current, rules_total,"
                    + " recorded_at) VALUES (?, current_date, 0, 0, 0, 0, 0, 0, 0, 0, 0, " + NOW + ")",
            "INSERT INTO app.user_dashboard (organization_id, user_id, widgets, changed_at, revision)"
                    + " VALUES (?, gen_random_uuid(), '{}', " + NOW + ", 1)",
            "INSERT INTO app.unwanted_software (organization_id, id, pattern, created_at, created_by_name)"
                    + " VALUES (?, gen_random_uuid(), 'PP', " + NOW + ", 'S')",
            // Security incidents (0047, map 13.15).
            "INSERT INTO app.security_incident (organization_id, id, title, severity, state, opened_at, opened_by,"
                    + " opened_by_name, changed_at, changed_by_name, revision) VALUES (?, gen_random_uuid(), 'I',"
                    + " 'low', 'open', " + NOW + ", gen_random_uuid(), 'U', " + NOW + ", 'U', 1)",
            "INSERT INTO app.security_incident_note (organization_id, id, incident_id, written_at, author_id,"
                    + " author_name, text) VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW
                    + ", gen_random_uuid(), 'U', 'N')",
            // Metrics (0036, map section 10).
            "INSERT INTO app.device_metric (organization_id, device_id, received_at, period_seconds)"
                    + " VALUES (?, gen_random_uuid(), " + NOW + ", 300)",
            "INSERT INTO app.device_metric_hour (organization_id, device_id, hour_start, samples)"
                    + " VALUES (?, gen_random_uuid(), date_trunc('hour', " + NOW + "), 1)",
            // Branches and rooms (0021, classroom track C-1).
            "INSERT INTO app.branch (organization_id, id, name, created_at, revision)"
                    + " VALUES (?, gen_random_uuid(), 'B', " + NOW + ", 1)",
            "INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 'R', " + NOW + ", 1)",
            "INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ")",
            // Room enrollment codes (0032, classroom track C-7).
            "INSERT INTO app.room_enrollment_code (organization_id, id, room_id, code_hash, state, max_uses, created_at,"
                    + " created_by, created_by_name, expires_at) VALUES (?, gen_random_uuid(), gen_random_uuid(), '"
                    + HASH + "', 'open', 50, " + NOW + ", gen_random_uuid(), 'U', " + NOW + " + interval '7 days')",
            "INSERT INTO app.room_enrollment_code_use (organization_id, device_id, code_id, used_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ")",
            // Website rules (0022, classroom track C-2).
            "INSERT INTO app.site_rule_set (organization_id, id, name, draft_mode, draft_domains, draft_pages,"
                    + " draft_changed_at, draft_changed_by_name, created_at, revision) VALUES (?, gen_random_uuid(),"
                    + " 'S', 'block', '{}', '{}', " + NOW + ", 'X', " + NOW + ", 1)",
            "INSERT INTO app.site_rule_version (organization_id, rule_set_id, version, mode, domains, pages,"
                    + " published_at, published_by, published_by_name) VALUES (?, gen_random_uuid(), 1, 'block',"
                    + " '{a.example}', '{}', " + NOW + ", gen_random_uuid(), 'X')",
            "INSERT INTO app.room_site_rules (organization_id, room_id, rule_set_id, assigned_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ")",
            // Lesson timetables (0026, classroom track C-3).
            "INSERT INTO app.timetable_setting (organization_id, time_zone, changed_at, changed_by_name, revision)"
                    + " VALUES (?, 'Asia/Tashkent', " + NOW + ", 'X', 1)",
            "INSERT INTO app.room_timetable (organization_id, room_id, changed_at, changed_by_name, revision)"
                    + " VALUES (?, gen_random_uuid(), " + NOW + ", 'X', 1)",
            "INSERT INTO app.room_lesson (organization_id, id, room_id, weekday, starts_at, ends_at, rule_set_id)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 1, '08:30', '09:15', gen_random_uuid())",
            // Identity completion (0027, D-181 to D-184).
            "INSERT INTO app.user_second_factor (organization_id, user_id, secret_ciphertext, key_id, created_at)"
                    + " VALUES (?, gen_random_uuid(), 'AAAAAAAAAAAAAAAAAAAAAAAA', '0123456789abcdef', " + NOW + ")",
            "INSERT INTO app.user_recovery_code (organization_id, id, user_id, code_hash, created_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), chr(36) || 'argon2id' || chr(36), " + NOW + ")",
            "INSERT INTO app.user_notice (organization_id, id, user_id, kind, details, created_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 'unusual_sign_in', '{}', " + NOW + ")",
            // Access recovery by the Platform Operator (0062, D-247).
            "INSERT INTO app.access_recovery (organization_id, id, user_id, lost, code_hash, contact, contact_note,"
                    + " started_by, started_at, wait_hours, wait_from, checked_at) VALUES (?, gen_random_uuid(),"
                    + " gen_random_uuid(), 'password', 'h', 'phone', 'called', gen_random_uuid(), " + NOW + ", 24, "
                    + NOW + ", " + NOW + ")",
            // Waiting second reset (0061, FR-IAM-009/4).
            "INSERT INTO app.pending_reset (organization_id, id, user_id, kind, requested_by, requested_at,"
                    + " effective_at) VALUES (?, gen_random_uuid(), gen_random_uuid(), 'factor', gen_random_uuid(), "
                    + NOW + ", " + NOW + " + interval '24 hours')",
            // E-mail verification (0058, D-243).
            "INSERT INTO app.email_verification (organization_id, user_id, code_hash, sent_at, expires_at)"
                    + " VALUES (?, gen_random_uuid(), '" + "a".repeat(64) + "', " + NOW + ", " + NOW
                    + " + interval '15 minutes')",
            "INSERT INTO app.user_sign_in_network (organization_id, user_id, network, last_seen_at)"
                    + " VALUES (?, gen_random_uuid(), '192.0.2.0/24', " + NOW + ")",
            "INSERT INTO app.policy_version (organization_id, policy_id, version, published_at, published_by,"
                    + " published_by_name, firewall) VALUES (?, gen_random_uuid(), 1, " + NOW
                    + ", gen_random_uuid(), 'X', true)",
            "INSERT INTO app.policy_assignment (organization_id, policy_id, group_id, assigned_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ")",
            "INSERT INTO app.password_reset (organization_id, id, user_id, started_by, token_hash, reason,"
                    + " started_at, expires_at, state) VALUES (?, gen_random_uuid(), gen_random_uuid(),"
                    + " gen_random_uuid(), '" + HASH + "', 'R', " + NOW + ", " + NOW + " + interval '1 hour', 'open')",
            // Access scopes and custom roles (0028, D-188).
            "INSERT INTO app.custom_role (organization_id, id, name, permissions, created_at, revision)"
                    + " VALUES (?, gen_random_uuid(), 'C', '{device.read}', " + NOW + ", 1)",
            "INSERT INTO app.user_scope (organization_id, id, user_id, branch_id) VALUES (?, gen_random_uuid(),"
                    + " gen_random_uuid(), gen_random_uuid())",
            "INSERT INTO app.invitation_scope (organization_id, id, invitation_id, room_id) VALUES (?,"
                    + " gen_random_uuid(), gen_random_uuid(), gen_random_uuid())",
            // Organization structure (0029): buildings, floors and departments.
            "INSERT INTO app.building (organization_id, id, branch_id, name, created_at, revision)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 'B', " + NOW + ", 1)",
            "INSERT INTO app.floor (organization_id, id, building_id, name, level, created_at, revision)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 'F', 1, " + NOW + ", 1)",
            "INSERT INTO app.department (organization_id, id, name, created_at, revision)"
                    + " VALUES (?, gen_random_uuid(), 'D', " + NOW + ", 1)",
            "INSERT INTO app.department_member (organization_id, user_id, department_id)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid())",
            "INSERT INTO app.department_room (organization_id, room_id, department_id)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid())",
            // Website rules on every level (0033).
            "INSERT INTO app.organization_site_rules (organization_id, rule_set_id, assigned_at)"
                    + " VALUES (?, gen_random_uuid(), " + NOW + ")",
            "INSERT INTO app.branch_site_rules (organization_id, branch_id, rule_set_id, assigned_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ")",
            "INSERT INTO app.group_site_rules (organization_id, group_id, rule_set_id, priority, assigned_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 1, " + NOW + ")",
            "INSERT INTO app.device_site_rules (organization_id, device_id, rule_set_id, assigned_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), " + NOW + ")",
            // Policy results (0057, D-240).
            "INSERT INTO app.device_setting_result (organization_id, device_id, setting, result, rules_checksum,"
                    + " reported_at, received_at) VALUES (?, gen_random_uuid(), 'firewall', 'applied', '"
                    + "a".repeat(64) + "', " + NOW + ", " + NOW + ")",
            // DNS filter switch and block counts (0068, D-261, D-262).
            "INSERT INTO app.web_filter_setting (organization_id, dns_filter, changed_at, changed_by_name, revision)"
                    + " VALUES (?, true, " + NOW + ", 'X', 1)",
            "INSERT INTO app.web_block_count (organization_id, device_id, rule_set_id, day, count, received_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), current_date, 1, " + NOW + ")",
            // Map 10.9 (0077, D-271): disk and battery health.
            "INSERT INTO app.device_health (organization_id, device_id, read_at, battery_charge)"
                    + " VALUES (?, gen_random_uuid(), " + NOW + ", 50)",
            "INSERT INTO app.device_disk_health (organization_id, device_id, position, name, status)"
                    + " VALUES (?, gen_random_uuid(), 0, 'disk 0', 'ok')",
            // Map 23 part 2 (0083, D-281): a busy program, an update and an error count.
            "INSERT INTO app.device_program_sample (organization_id, device_id, received_at, name, cpu, memory_bytes)"
                    + " VALUES (?, gen_random_uuid(), " + NOW + ", 'app.exe', 1, 1)",
            "INSERT INTO app.device_update (organization_id, device_id, name, installed_at)"
                    + " VALUES (?, gen_random_uuid(), 'KB1', " + NOW + ")",
            "INSERT INTO app.device_error_count (organization_id, device_id, received_at, span_start, source, event_id,"
                    + " count) VALUES (?, gen_random_uuid(), " + NOW + ", " + NOW + ", 'disk', 7, 1)",
            // Map 9.7 (0071, D-258): a software package with one part.
            "INSERT INTO app.software_package (organization_id, id, name, version, file_type, silent, size, state,"
                    + " created_at, created_by_name) VALUES (?, gen_random_uuid(), 'P', '1', 'exe', 'quiet', 1,"
                    + " 'uploading', " + NOW + ", 'U')",
            "INSERT INTO app.software_package_part (organization_id, package_id, part, data)"
                    + " VALUES (?, gen_random_uuid(), 0, '\\x4d'::bytea)",
            // Map 11.7 (0076, D-270): a screen session.
            "INSERT INTO app.screen_session (organization_id, id, device_id, requested_by, requested_by_name, state,"
                    + " created_at) VALUES (?, gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), 'U',"
                    + " 'requested', " + NOW + ")",
            // Smart Bell (0080, D-275).
            "INSERT INTO app.bell_setting (organization_id, enabled, at_start, at_end, warning_minutes, sound,"
                    + " changed_at, changed_by_name, revision) VALUES (?, true, true, true, 0, 'chime', " + NOW
                    + ", 'X', 1)",
            "INSERT INTO app.bell_device (organization_id, device_id, added_at) VALUES (?, gen_random_uuid(), " + NOW
                    + ")",
            // Room-device API (0081, D-277).
            "INSERT INTO app.room_sensor (organization_id, id, room_id, name, kind, prefix, token_hash, created_at,"
                    + " created_by_name) VALUES (?, gen_random_uuid(), gen_random_uuid(), 'S', 'environment',"
                    + " 'cgr_abcdef', encode(sha256(gen_random_uuid()::text::bytea), 'hex'), " + NOW + ", 'X')",
            "INSERT INTO app.room_condition (organization_id, room_id, co2) VALUES (?, gen_random_uuid(), 500)",
            "INSERT INTO app.room_count_day (organization_id, room_id, day, entries, exits)"
                    + " VALUES (?, gen_random_uuid(), current_date, 1, 1)",
            "INSERT INTO app.room_event (organization_id, id, room_id, sensor_id, kind, occurred_at, received_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), 'fall', " + NOW + ", "
                    + NOW + ")",
            // Room alerts (0084, map 22.3, 22.5, D-283).
            "INSERT INTO app.room_alert_setting (organization_id, co2_warning, co2_critical, temperature_min,"
                    + " temperature_max, humidity_min, humidity_max, changed_at, changed_by_name, revision)"
                    + " VALUES (?, 1000, 1500, 18, 26, 30, 60, " + NOW + ", 'X', 1)",
            "INSERT INTO app.room_alert (organization_id, id, room_id, kind, level, opened_at, seen_at)"
                    + " VALUES (?, gen_random_uuid(), gen_random_uuid(), 'co2_high', 'warning', " + NOW + ", " + NOW + ")",
            // Disk health history (0085, map 23.2).
            "INSERT INTO app.device_disk_day (organization_id, device_id, day, name, status)"
                    + " VALUES (?, gen_random_uuid(), current_date, 'disk 0', 'ok')");

    /** Platform tables: closed in an organization context (§3). */
    private static final List<String> PLATFORM_TABLES = List.of("app.operator_account", "app.operator_session",
            "app.operator_known_browser", "app.operator_setup_link", "app.sign_in_failure", "app.job",
            "app.platform_chain", "app.platform_audit_window", "app.telemetry_hour", "app.sign_in_serial",
            "audit.platform_record", "app.operator_second_factor", "app.operator_recovery_code",
            "app.sign_in_challenge", "app.inquiry", "app.service_setting", "app.organization_feature_off",
            "app.subscription_plan", "app.payment_transaction",
            // Map 6.10, 6.11 (0065): agent releases of the Platform Operator.
            "app.agent_update_key", "app.agent_release", "app.agent_release_part", "app.agent_release_device",
            // Map 6.4 (0067): the Windows installer of the server.
            "app.agent_installer", "app.agent_installer_part",
            // Map 8.6 (0072): site category lists, built from open lists (no customer data).
            "app.site_category_upload", "app.site_category_upload_part", "app.site_category_list",
            "app.site_category_list_part");

    /** Tables outside both lists, with their written reason. */
    private static final List<String> EXCEPTIONS = List.of(
            "app.databasechangelog", "app.databasechangeloglock", // Liquibase, migration account only
            "app.structure_version", // one row, read by every program
            "app.context_check"); // probe of part 3 for both contexts, tested by its own tests

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    @Test
    void noCustomerRecordWithoutItsOrganizationContext() {
        for (String insert : CUSTOMER_INSERTS) {
            assertThatThrownBy(() -> storage.inPlatform(Access.READ_WRITE,
                    s -> s.update(insert, new OrganizationId(ORG)))).as("platform: " + insert)
                    .isInstanceOf(StorageException.NotPermitted.class);
            OrganizationId other = new OrganizationId(UUID.randomUUID());
            assertThatThrownBy(() -> storage.inOrganization(other, Access.READ_WRITE,
                    s -> s.update(insert, new OrganizationId(ORG)))).as("foreign: " + insert)
                    .isInstanceOf(StorageException.class);
        }
        assertThat(database.admin("classguard", "SELECT (SELECT count(*) FROM app.organization)"
                + " + (SELECT count(*) FROM app.invitation) + (SELECT count(*) FROM app.organization_chain)"
                + " + (SELECT count(*) FROM app.device_group) + (SELECT count(*) FROM app.policy)"
                + " + (SELECT count(*) FROM app.enrollment_token)"
                + " + (SELECT count(*) FROM audit.organization_record) + (SELECT count(*) FROM app.user_account)"
                + " + (SELECT count(*) FROM app.user_session) + (SELECT count(*) FROM app.user_known_browser)"
                + " + (SELECT count(*) FROM app.organization_audit_window)"
                + " + (SELECT count(*) FROM app.organization_audit_window_account)"
                + " + (SELECT count(*) FROM app.device) + (SELECT count(*) FROM app.device_credential)"
                + " + (SELECT count(*) FROM app.device_event) + (SELECT count(*) FROM app.device_group_member)"
                + " + (SELECT count(*) FROM app.device_inventory) + (SELECT count(*) FROM app.device_software)"
                + " + (SELECT count(*) FROM app.unwanted_software) + (SELECT count(*) FROM app.device_task)"
                + " + (SELECT count(*) FROM app.security_incident) + (SELECT count(*) FROM app.security_incident_note)"
                + " + (SELECT count(*) FROM app.device_alert) + (SELECT count(*) FROM app.alert_setting)"
                + " + (SELECT count(*) FROM app.user_alert_preference)"
                + " + (SELECT count(*) FROM app.email_setting) + (SELECT count(*) FROM app.email_message)"
                + " + (SELECT count(*) FROM app.api_token)"
                + " + (SELECT count(*) FROM app.webhook_endpoint) + (SELECT count(*) FROM app.webhook_delivery)"
                + " + (SELECT count(*) FROM app.integration_cursor) + (SELECT count(*) FROM app.siem_setting)"
                + " + (SELECT count(*) FROM app.report_schedule) + (SELECT count(*) FROM app.report_run)"
                + " + (SELECT count(*) FROM app.subscription) + (SELECT count(*) FROM app.activation_code)"
                + " + (SELECT count(*) FROM app.invoice) + (SELECT count(*) FROM app.subscription_event)"
                + " + (SELECT count(*) FROM app.organization_daily_statistic) + (SELECT count(*) FROM app.user_dashboard)"
                + " + (SELECT count(*) FROM app.device_metric) + (SELECT count(*) FROM app.device_metric_hour)"
                + " + (SELECT count(*) FROM app.policy_version) + (SELECT count(*) FROM app.policy_assignment)"
                + " + (SELECT count(*) FROM app.password_reset) + (SELECT count(*) FROM app.branch)"
                + " + (SELECT count(*) FROM app.room) + (SELECT count(*) FROM app.room_device)"
                + " + (SELECT count(*) FROM app.room_enrollment_code)"
                + " + (SELECT count(*) FROM app.room_enrollment_code_use)"
                + " + (SELECT count(*) FROM app.site_rule_set) + (SELECT count(*) FROM app.site_rule_version)"
                + " + (SELECT count(*) FROM app.room_site_rules) + (SELECT count(*) FROM app.timetable_setting)"
                + " + (SELECT count(*) FROM app.room_timetable) + (SELECT count(*) FROM app.room_lesson)"
                + " + (SELECT count(*) FROM app.custom_role) + (SELECT count(*) FROM app.user_scope)"
                + " + (SELECT count(*) FROM app.invitation_scope) + (SELECT count(*) FROM app.building)"
                + " + (SELECT count(*) FROM app.floor) + (SELECT count(*) FROM app.department)"
                + " + (SELECT count(*) FROM app.department_member) + (SELECT count(*) FROM app.department_room)"
                + " + (SELECT count(*) FROM app.organization_site_rules) + (SELECT count(*) FROM app.branch_site_rules)"
                + " + (SELECT count(*) FROM app.group_site_rules) + (SELECT count(*) FROM app.device_site_rules)"
                + " + (SELECT count(*) FROM app.device_setting_result)"
                + " + (SELECT count(*) FROM app.web_filter_setting) + (SELECT count(*) FROM app.web_block_count)"
                + " + (SELECT count(*) FROM app.device_health) + (SELECT count(*) FROM app.device_disk_health)"
                + " + (SELECT count(*) FROM app.device_program_sample) + (SELECT count(*) FROM app.device_update)"
                + " + (SELECT count(*) FROM app.device_error_count)"
                + " + (SELECT count(*) FROM app.bell_setting) + (SELECT count(*) FROM app.bell_device)"
                + " + (SELECT count(*) FROM app.room_sensor) + (SELECT count(*) FROM app.room_condition)"
                + " + (SELECT count(*) FROM app.room_count_day) + (SELECT count(*) FROM app.room_event)"
                + " + (SELECT count(*) FROM app.room_alert_setting) + (SELECT count(*) FROM app.room_alert)"
                + " + (SELECT count(*) FROM app.device_disk_day);"))
                .isEqualTo("0");
    }

    @Test
    void noCustomerRecordWithoutAnOrganizationValue() {
        assertThatThrownBy(() -> storage.inOrganization(new OrganizationId(ORG), Access.READ_WRITE,
                s -> s.update(CUSTOMER_INSERTS.get(2).replace("VALUES (?", "VALUES (CAST(? AS uuid)"),
                        (Object) null))).isInstanceOf(StorageException.class);
    }

    /** §3: the platform context opens only platform tables, never customer rows; operators' tables are closed in an organization context. */
    @Test
    void operatorAndPlatformTablesAreClosedInAnOrganizationContext() {
        for (String table : PLATFORM_TABLES) {
            java.util.List<?> rows = storage.inOrganization(new OrganizationId(ORG), Access.READ_ONLY,
                    s -> s.query("SELECT 1 AS one FROM " + table));
            assertThat(rows).as(table).isEmpty();
        }
        assertThatThrownBy(() -> storage.inOrganization(new OrganizationId(ORG), Access.READ_WRITE,
                s -> s.update("INSERT INTO app.operator_session (id, operator_id, token_hash, started_at,"
                        + " last_activity_at) VALUES (gen_random_uuid(), gen_random_uuid(), '" + HASH + "', now(),"
                        + " now())"))).isInstanceOf(StorageException.NotPermitted.class);
        assertThatThrownBy(() -> storage.inOrganization(new OrganizationId(ORG), Access.READ_WRITE,
                s -> s.update("INSERT INTO app.sign_in_failure (id, key_hash, network, occurred_at, kind)"
                        + " VALUES (gen_random_uuid(), '" + HASH + "', '192.0.2.1', now(), 'password')")))
                .isInstanceOf(StorageException.NotPermitted.class);
    }

    /**
     * Readiness plan §5: a new table without a test fails the build. Every table is a customer table (one insert
     * above), a platform table, or a written exception.
     */
    @Test
    void everyTableIsInOneListOfThisTest() {
        java.util.Set<String> listed = new java.util.TreeSet<>(PLATFORM_TABLES);
        listed.addAll(EXCEPTIONS);
        CUSTOMER_INSERTS.forEach(insert -> listed.add(insert.split(" ")[2]));
        assertThat(database.admin("classguard", """
                SELECT string_agg(n.nspname || '.' || c.relname, ',' ORDER BY n.nspname || '.' || c.relname)
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p') AND NOT c.relispartition;""")
                .split(",")).containsExactlyElementsOf(listed);
    }

    /** §3.4: every table has forced row rules or a written exception; there is no exception yet. */
    @Test
    void everyTableHasForcedRowRules() {
        assertThat(database.admin("classguard", """
                SELECT coalesce(string_agg(n.nspname || '.' || c.relname, ',' ORDER BY c.relname), 'none')
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p')
                   AND NOT (c.relrowsecurity AND c.relforcerowsecurity)
                   AND c.relname NOT IN ('databasechangelog', 'databasechangeloglock', 'structure_version');"""))
                .isEqualTo("none");
    }
}
