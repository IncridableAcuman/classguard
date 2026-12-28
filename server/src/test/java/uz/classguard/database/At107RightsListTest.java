package uz.classguard.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.support.TestDatabase;

/**
 * AT-107, M1 part 7 share (FR-ORG-004/1, /4; DATABASE_ARCHITECTURE §3, §3.4): the real database after the change log
 * is compared with the written list of tables, owners, row rules, rights of every product account (also column
 * rights and TRUNCATE), functions, views and role memberships. Everything not in the list fails the build.
 * The list grows with every change file; the exception for partition maintenance is written here (§3.1).
 */
class At107RightsListTest {

    private static TestDatabase database;

    @BeforeAll
    static void start() {
        database = TestDatabase.dedicated("localhost");
    }

    @AfterAll
    static void stop() {
        database.close();
    }

    private static TreeSet<String> lines(String sql) {
        String out = database.admin("classguard", sql);
        return out.isBlank() ? new TreeSet<>() : new TreeSet<>(Arrays.asList(out.split("\n")));
    }

    private static final String ORG = "classguard_migration force=true";
    private static final String AUDIT = "classguard_partition_owner force=true";

    @Test
    void tablesOwnersAndRowRulesMatchTheList() {
        assertThat(lines("""
                SELECT n.nspname || '.' || c.relname || ' ' || pg_get_userbyid(c.relowner)
                       || CASE WHEN c.relforcerowsecurity AND c.relrowsecurity THEN ' force=true' ELSE '' END
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p') AND NOT c.relispartition;"""))
                .containsExactlyElementsOf(new TreeSet<>(List.of(
                        "app.branch " + ORG,
                        "app.building " + ORG,
                        "app.floor " + ORG,
                        "app.department " + ORG,
                        "app.department_member " + ORG,
                        "app.department_room " + ORG,
                        "app.context_check " + ORG,
                        "app.custom_role " + ORG,
                        "app.invitation_scope " + ORG,
                        "app.user_scope " + ORG,
                        "app.databasechangelog classguard_migration",
                        "app.databasechangeloglock classguard_migration",
                        "app.device " + ORG,
                        "app.device_credential " + ORG,
                        "app.device_event " + ORG,
                        "app.device_inventory " + ORG,
                        "app.device_setting_result " + ORG,
                        "app.device_software " + ORG,
                        "app.device_task " + ORG,
                        "app.software_package " + ORG,
                        "app.software_package_part " + ORG,
                        "app.screen_session " + ORG,
                        "app.device_rules_key " + ORG,
                        "app.unwanted_software " + ORG,
                        "app.security_incident " + ORG,
                        "app.security_incident_note " + ORG,
                        "app.device_alert " + ORG,
                        "app.alert_setting " + ORG,
                        "app.user_alert_preference " + ORG,
                        "app.email_setting " + ORG,
                        "app.api_token " + ORG,
                        "app.webhook_endpoint " + ORG,
                        "app.webhook_delivery " + ORG,
                        "app.integration_cursor " + ORG,
                        "app.siem_setting " + ORG,
                        "app.email_message " + ORG,
                        "app.email_verification " + ORG,
                        "app.pending_reset " + ORG,
                        "app.access_recovery " + ORG,
                        "app.report_schedule " + ORG,
                        "app.report_run " + ORG,
                        "app.organization_daily_statistic " + ORG,
                        "app.user_dashboard " + ORG,
                        "app.device_metric " + ORG,
                        // Map 10.9 (0077, D-271): disk and battery health.
                        "app.device_health " + ORG,
                        "app.device_disk_health " + ORG,
                        // Map 23 part 2 (0083, D-281): programs, updates, error counts.
                        "app.device_program_sample " + ORG,
                        "app.device_update " + ORG,
                        "app.device_error_count " + ORG,
                        // Smart Bell (0080, D-275).
                        "app.bell_setting " + ORG,
                        "app.bell_device " + ORG,
                        // Room-device API (0081, D-277).
                        "app.room_sensor " + ORG,
                        "app.room_condition " + ORG,
                        "app.room_count_day " + ORG,
                        "app.room_event " + ORG,
                        // Room alerts (0084, D-283).
                        "app.room_alert_setting " + ORG,
                        "app.room_alert " + ORG,
                        // Disk health history (0085, map 23.2).
                        "app.device_disk_day " + ORG,
                        "app.device_metric_hour " + ORG,
                        "app.device_group " + ORG,
                        "app.device_group_member " + ORG,
                        "app.room " + ORG,
                        "app.room_device " + ORG,
                        "app.room_lesson " + ORG,
                        "app.room_site_rules " + ORG,
                        "app.organization_site_rules " + ORG,
                        "app.branch_site_rules " + ORG,
                        "app.group_site_rules " + ORG,
                        "app.device_site_rules " + ORG,
                        "app.room_timetable " + ORG,
                        "app.site_rule_set " + ORG,
                        "app.site_rule_version " + ORG,
                        "app.timetable_setting " + ORG,
                        // Map 8.13, 8.14 (change file 0068, D-261, D-262): DNS filter switch and block counts.
                        "app.web_filter_setting " + ORG,
                        "app.web_block_count " + ORG,
                        "app.invitation " + ORG,
                        "app.enrollment_token " + ORG,
                        "app.room_enrollment_code " + ORG,
                        "app.room_enrollment_code_use " + ORG,
                        "app.policy " + ORG,
                        "app.policy_assignment " + ORG,
                        "app.policy_version " + ORG,
                        "app.password_reset " + ORG,
                        "app.job " + ORG,
                        "app.service_setting " + ORG,
                        "app.organization_feature_off " + ORG,
                        "app.inquiry " + ORG,
                        "app.subscription_plan " + ORG,
                        "app.subscription " + ORG,
                        "app.activation_code " + ORG,
                        "app.invoice " + ORG,
                        "app.payment_transaction " + ORG,
                        "app.agent_update_key " + ORG,
                        "app.agent_release " + ORG,
                        "app.agent_release_part " + ORG,
                        "app.agent_release_device " + ORG,
                        "app.agent_installer " + ORG,
                        // Map 8.6 (change file 0072, D-263): site category uploads and lists (platform).
                        "app.site_category_upload " + ORG,
                        "app.site_category_upload_part " + ORG,
                        "app.site_category_list " + ORG,
                        "app.site_category_list_part " + ORG,
                        "app.agent_installer_part " + ORG,
                        "app.subscription_event " + ORG,
                        "app.operator_account " + ORG,
                        "app.operator_known_browser " + ORG,
                        "app.operator_recovery_code " + ORG,
                        "app.operator_second_factor " + ORG,
                        "app.operator_session " + ORG,
                        "app.operator_setup_link " + ORG,
                        "app.organization " + ORG,
                        "app.organization_audit_window " + ORG,
                        "app.organization_audit_window_account " + ORG,
                        "app.organization_chain " + ORG,
                        "app.platform_audit_window " + ORG,
                        "app.platform_chain " + ORG,
                        "app.sign_in_failure " + ORG,
                        "app.sign_in_challenge " + ORG,
                        "app.sign_in_serial classguard_migration force=true",
                        "app.structure_version classguard_migration",
                        "app.telemetry_hour classguard_migration force=true",
                        "app.user_account " + ORG,
                        "app.user_known_browser " + ORG,
                        "app.user_notice " + ORG,
                        "app.user_recovery_code " + ORG,
                        "app.user_second_factor " + ORG,
                        "app.user_session " + ORG,
                        "app.user_sign_in_network " + ORG,
                        "audit.organization_record " + AUDIT,
                        "audit.platform_record " + AUDIT)));
    }

    /** Table rights of every account except the owners, also TRUNCATE, REFERENCES and TRIGGER. */
    @Test
    void tableRightsMatchTheList() {
        assertThat(lines("""
                SELECT n.nspname || '.' || c.relname || ' ' || r.rolname || ' '
                       || string_agg(p.privilege, ',' ORDER BY p.privilege)
                  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                 CROSS JOIN pg_roles r
                 CROSS JOIN (VALUES ('SELECT'), ('INSERT'), ('UPDATE'), ('DELETE'), ('TRUNCATE'), ('REFERENCES'),
                                    ('TRIGGER'), ('MAINTAIN')) AS p(privilege)
                 WHERE n.nspname IN ('app', 'audit') AND c.relkind IN ('r', 'p') AND NOT c.relispartition
                   AND (r.rolname LIKE 'classguard%' OR r.rolname = 'public') AND r.oid <> c.relowner
                   AND has_table_privilege(r.oid, c.oid, p.privilege)
                 GROUP BY n.nspname, c.relname, r.rolname;"""))
                .containsExactlyElementsOf(new TreeSet<>(List.of(
                        "app.context_check classguard_app DELETE,INSERT,SELECT",
                        "app.custom_role classguard_app DELETE,INSERT,SELECT",
                        "app.invitation_scope classguard_app INSERT,SELECT",
                        "app.user_scope classguard_app DELETE,INSERT,SELECT",
                        "app.device classguard_app INSERT,SELECT",
                        "app.device_credential classguard_app INSERT,SELECT",
                        "app.device_event classguard_app INSERT,SELECT",
                        "app.device_inventory classguard_app INSERT,SELECT",
                        // Policy results (0057, D-240).
                        "app.device_setting_result classguard_app DELETE,INSERT,SELECT",
                        "app.device_software classguard_app DELETE,INSERT,SELECT",
                        // Map section 11 (change file 0039, D-200): typed device tasks.
                        "app.device_task classguard_app INSERT,SELECT",
                        // Map 9.7 to 9.12 (0071, D-258): software packages.
                        "app.software_package classguard_app DELETE,INSERT,SELECT",
                        "app.software_package_part classguard_app DELETE,INSERT,SELECT",
                        // Map 11.7 and 11.8 (0076, D-270): screen sessions with consent.
                        "app.screen_session classguard_app INSERT,SELECT",
                        "app.device_rules_key classguard_app INSERT,SELECT",
                        "app.unwanted_software classguard_app DELETE,INSERT,SELECT",
                        // Device map 13.15 (change file 0047): incidents and notes, notes are only added.
                        "app.security_incident classguard_app INSERT,SELECT",
                        "app.security_incident_note classguard_app INSERT,SELECT",
                        "app.device_alert classguard_app DELETE,INSERT,SELECT",
                        "app.alert_setting classguard_app INSERT,SELECT",
                        "app.user_alert_preference classguard_app INSERT,SELECT",
                        // Map 12.7 (0046, D-225): the SMTP server of an organization and its e-mails.
                        "app.email_setting classguard_app INSERT,SELECT",
                        // Map 19.1 (0051, D-227): API tokens of an organization.
                        "app.api_token classguard_app DELETE,INSERT,SELECT",
                        // Map 19.4 and 19.7 (0052, D-228, D-229): webhooks and the SIEM export.
                        "app.webhook_endpoint classguard_app DELETE,INSERT,SELECT",
                        "app.webhook_delivery classguard_app DELETE,INSERT,SELECT",
                        "app.integration_cursor classguard_app INSERT,SELECT",
                        "app.siem_setting classguard_app INSERT,SELECT",
                        "app.email_message classguard_app DELETE,INSERT,SELECT",
                        "app.email_verification classguard_app DELETE,INSERT,SELECT",
                        "app.pending_reset classguard_app INSERT,SELECT",
                        "app.access_recovery classguard_app INSERT,SELECT",
                        // Map section 15 (0041): report schedules and their stored runs.
                        "app.report_schedule classguard_app DELETE,INSERT,SELECT",
                        "app.report_run classguard_app DELETE,INSERT,SELECT",
                        // Map section 14 (0042, D-209 to D-212): daily history (365 days) and chosen widgets.
                        "app.organization_daily_statistic classguard_app DELETE,INSERT,SELECT",
                        "app.user_dashboard classguard_app INSERT,SELECT",
                        // Map section 10 (change file 0036, D-205 to D-208): metrics, kept 7 days and 90 days.
                        "app.device_metric classguard_app DELETE,INSERT,SELECT",
                        "app.device_health classguard_app DELETE,INSERT,SELECT",
                        "app.device_disk_health classguard_app DELETE,INSERT,SELECT",
                        "app.device_program_sample classguard_app DELETE,INSERT,SELECT",
                        "app.device_update classguard_app DELETE,INSERT,SELECT",
                        "app.device_error_count classguard_app DELETE,INSERT,SELECT",
                        "app.bell_setting classguard_app INSERT,SELECT",
                        "app.bell_device classguard_app DELETE,INSERT,SELECT",
                        "app.room_sensor classguard_app INSERT,SELECT",
                        "app.room_condition classguard_app INSERT,SELECT",
                        "app.room_count_day classguard_app DELETE,INSERT,SELECT",
                        "app.room_event classguard_app DELETE,INSERT,SELECT",
                        "app.room_alert_setting classguard_app INSERT,SELECT",
                        "app.room_alert classguard_app DELETE,INSERT,SELECT",
                        "app.device_disk_day classguard_app DELETE,INSERT,SELECT",
                        "app.device_metric_hour classguard_app DELETE,INSERT,SELECT",
                        "app.device_group classguard_app DELETE,INSERT,SELECT",
                        "app.branch classguard_app DELETE,INSERT,SELECT",
                        // Map section 3 (change file 0029): buildings, floors, departments.
                        "app.building classguard_app DELETE,INSERT,SELECT",
                        "app.floor classguard_app DELETE,INSERT,SELECT",
                        "app.department classguard_app DELETE,INSERT,SELECT",
                        "app.department_member classguard_app DELETE,INSERT,SELECT",
                        "app.department_room classguard_app DELETE,INSERT,SELECT",
                        "app.room classguard_app DELETE,INSERT,SELECT",
                        "app.room_device classguard_app DELETE,INSERT,SELECT",
                        "app.room_lesson classguard_app DELETE,INSERT,SELECT",
                        "app.room_site_rules classguard_app DELETE,INSERT,SELECT",
                        // Map section 7 (change file 0033, D-196 to D-199): rule sets on the other levels.
                        "app.organization_site_rules classguard_app DELETE,INSERT,SELECT",
                        "app.branch_site_rules classguard_app DELETE,INSERT,SELECT",
                        "app.group_site_rules classguard_app DELETE,INSERT,SELECT",
                        "app.device_site_rules classguard_app DELETE,INSERT,SELECT",
                        "app.room_timetable classguard_app INSERT,SELECT",
                        "app.site_rule_set classguard_app INSERT,SELECT",
                        "app.site_rule_version classguard_app INSERT,SELECT",
                        "app.timetable_setting classguard_app INSERT,SELECT",
                        "app.web_filter_setting classguard_app INSERT,SELECT",
                        "app.web_block_count classguard_app DELETE,INSERT,SELECT",
                        "app.device_group_member classguard_app DELETE,INSERT,SELECT",
                        "app.invitation classguard_app INSERT,SELECT",
                        // Identity completion (change file 0027, D-181 to D-184).
                        "app.operator_recovery_code classguard_app DELETE,INSERT,SELECT",
                        "app.operator_second_factor classguard_app DELETE,INSERT,SELECT",
                        "app.sign_in_challenge classguard_app DELETE,INSERT,SELECT",
                        "app.user_notice classguard_app DELETE,INSERT,SELECT",
                        "app.user_recovery_code classguard_app DELETE,INSERT,SELECT",
                        "app.user_second_factor classguard_app DELETE,INSERT,SELECT",
                        "app.user_sign_in_network classguard_app DELETE,INSERT,SELECT",
                        "app.enrollment_token classguard_app INSERT,SELECT",
                        // C-7 (change file 0032, D-176): room enrollment codes and their uses.
                        "app.room_enrollment_code classguard_app INSERT,SELECT",
                        "app.room_enrollment_code_use classguard_app INSERT,SELECT",
                        "app.enrollment_token classguard_retention DELETE",
                        "app.policy classguard_app INSERT,SELECT",
                        "app.policy_assignment classguard_app DELETE,INSERT,SELECT",
                        "app.policy_version classguard_app INSERT,SELECT",
                        "app.password_reset classguard_app INSERT,SELECT",
                        "app.job classguard_app SELECT",
                        // Map section 18 (change file 0050, D-223, D-224).
                        "app.service_setting classguard_app SELECT",
                        "app.organization_feature_off classguard_app DELETE,INSERT,SELECT",
                        "app.inquiry classguard_app INSERT,SELECT",
                        "app.subscription_plan classguard_app INSERT,SELECT",
                        "app.subscription classguard_app INSERT,SELECT",
                        "app.activation_code classguard_app INSERT,SELECT",
                        "app.invoice classguard_app INSERT,SELECT",
                        "app.payment_transaction classguard_app INSERT,SELECT",
                        // Map 6.10, 6.11 (change file 0065): agent releases; platform tables.
                        "app.agent_update_key classguard_app INSERT,SELECT",
                        "app.agent_release classguard_app DELETE,INSERT,SELECT",
                        "app.agent_release_part classguard_app DELETE,INSERT,SELECT",
                        "app.agent_release_device classguard_app INSERT,SELECT",
                        // Map 6.4 (change file 0067): the Windows installer; platform tables.
                        "app.agent_installer classguard_app DELETE,INSERT,SELECT",
                        "app.site_category_upload classguard_app DELETE,INSERT,SELECT",
                        "app.site_category_upload_part classguard_app DELETE,INSERT,SELECT",
                        "app.site_category_list classguard_app DELETE,INSERT,SELECT",
                        "app.site_category_list_part classguard_app DELETE,INSERT,SELECT",
                        "app.agent_installer_part classguard_app DELETE,INSERT,SELECT",
                        "app.subscription_event classguard_app INSERT,SELECT",
                        "app.operator_account classguard_app SELECT",
                        "app.operator_known_browser classguard_app DELETE,INSERT,SELECT",
                        "app.operator_session classguard_app DELETE,INSERT,SELECT",
                        "app.operator_setup_link classguard_app SELECT",
                        "app.organization classguard_app INSERT,SELECT",
                        "app.organization_audit_window classguard_app INSERT,SELECT",
                        "app.organization_audit_window_account classguard_app INSERT,SELECT",
                        "app.organization_chain classguard_app INSERT,SELECT",
                        "app.organization_chain classguard_retention SELECT",
                        "app.platform_audit_window classguard_app INSERT,SELECT",
                        "app.platform_chain classguard_app SELECT",
                        "app.platform_chain classguard_retention SELECT",
                        "app.sign_in_failure classguard_app INSERT,SELECT",
                        "app.sign_in_serial classguard_app SELECT",
                        "app.sign_in_failure classguard_retention DELETE,SELECT",
                        "app.structure_version classguard_app SELECT",
                        "app.telemetry_hour classguard_app DELETE,INSERT,SELECT",
                        "app.structure_version classguard_retention SELECT",
                        "app.user_account classguard_app INSERT,SELECT",
                        "app.user_known_browser classguard_app DELETE,INSERT,SELECT",
                        "app.user_session classguard_app DELETE,INSERT,SELECT",
                        "audit.organization_record classguard_app INSERT,SELECT",
                        "audit.organization_record classguard_retention DELETE,INSERT,SELECT",
                        "audit.platform_record classguard_app INSERT,SELECT",
                        "audit.platform_record classguard_retention DELETE,INSERT,SELECT",
                        // D-246 (change file 0060): the operator setup command.
                        "app.operator_account classguard_operator_setup INSERT,SELECT",
                        "app.operator_known_browser classguard_operator_setup SELECT",
                        "app.operator_recovery_code classguard_operator_setup DELETE,SELECT",
                        "app.operator_second_factor classguard_operator_setup DELETE,SELECT",
                        "app.operator_session classguard_operator_setup SELECT",
                        "app.platform_chain classguard_operator_setup SELECT",
                        "app.structure_version classguard_operator_setup SELECT",
                        "audit.platform_record classguard_operator_setup INSERT,SELECT")));
    }

    /** UPDATE only on the listed columns: the sign-in name, identities and hashes can never be changed. */
    @Test
    void columnRightsMatchTheList() {
        assertThat(lines("""
                SELECT table_schema || '.' || table_name || ' ' || grantee || ' ' || privilege_type || ' '
                       || string_agg(column_name, ',' ORDER BY column_name)
                  FROM information_schema.column_privileges
                 WHERE table_schema IN ('app', 'audit') AND grantee LIKE 'classguard%'
                   AND grantee <> 'classguard_migration' AND grantee <> 'classguard_partition_owner'
                   AND privilege_type = 'UPDATE'
                 GROUP BY table_schema, table_name, grantee, privilege_type;"""))
                .containsExactlyElementsOf(new TreeSet<>(List.of(
                        // C-5a (change file 0023): the heartbeat writes the last contact, the activation and the
                        // account signed in now; the credential's first use. C-6 (0030): the applied rules.
                        // FR-DEV-003 (0038): the heartbeat counter, start identifier and the copy mark.
                        "app.device classguard_app UPDATE activated_at,agent_version,applied_rules_at,"
                                + "applied_rules_checksum,heartbeat_counter,heartbeat_start_id,last_seen_at,os_version,"
                                + "ownership,removal_code_created_at,removal_code_created_by,removal_code_expires_at,"
                                + "removal_code_hash,removal_confirmed,retired_at,retirement_requested_at,revision,revoked_at,"
                                + "session_account,session_account_admin,state,suspected_copy,tags",
                        "app.device_credential classguard_app UPDATE end_reason,ended_at,first_used_at",
                        // FR-INV-001 (0031): the latest inventory of a device.
                        "app.device_metric_hour classguard_app UPDATE cpu_count,cpu_max,cpu_sum,disk_total_bytes,"
                                + "disk_used_max,memory_count,memory_total_bytes,memory_used_max,memory_used_sum,"
                                + "net_received_bytes,net_sent_bytes,samples",
                        "app.device_inventory classguard_app UPDATE addresses,architecture,collected_at,confirmed_at,"
                                + "disk_bytes,disk_encryption,disk_free_bytes,firewall,host_name,manufacturer,"
                                + "memory_bytes,model,networks,processor,processor_cores,protection_at,protection_unknown,"
                                + "received_at,screen_lock,serial_number,software_count,system_build,"
                                + "system_name,system_version,unknown,updates_checked_at,updates_missing",
                        "app.device_setting_result classguard_app UPDATE policy_id,policy_version,reason,"
                                + "received_at,reported_at,result,rules_checksum",
                        // Identity completion (0027): second factor, step, notices, networks.
                        "app.operator_recovery_code classguard_app UPDATE used_at",
                        "app.operator_second_factor classguard_app UPDATE confirmed_at,created_at,key_id,"
                                + "last_used_step,secret_ciphertext",
                        "app.sign_in_challenge classguard_app UPDATE ended_at,failures,step",
                        "app.user_notice classguard_app UPDATE email_state,read_at",
                        "app.user_recovery_code classguard_app UPDATE used_at",
                        "app.user_second_factor classguard_app UPDATE confirmed_at,created_at,key_id,"
                                + "last_used_step,secret_ciphertext",
                        "app.user_sign_in_network classguard_app UPDATE last_seen_at",
                        "app.device_group classguard_app UPDATE name,revision",
                        "app.branch classguard_app UPDATE name,revision",
                        "app.building classguard_app UPDATE name,revision",
                        "app.floor classguard_app UPDATE level,name,revision",
                        "app.department classguard_app UPDATE description,name,revision",
                        "app.department_member classguard_app UPDATE department_id",
                        "app.department_room classguard_app UPDATE department_id",
                        "app.device_task classguard_app UPDATE delivered_at,finished_at,output,result_message,state",
                        "app.software_package classguard_app UPDATE archived_at,ready_at,sha256,state",
                        "app.software_package_part classguard_app UPDATE data",
                        "app.screen_session classguard_app UPDATE answered_at,end_reason,ended_at,inputs,state",
                        "app.bell_setting classguard_app UPDATE at_end,at_start,changed_at,changed_by_name,enabled,"
                                + "revision,sound,warning_minutes",
                        "app.room_sensor classguard_app UPDATE last_seen_at,revoked_at,revoked_by_name",
                        "app.room_condition classguard_app UPDATE capacity,co2,co2_at,humidity,humidity_at,light,"
                                + "light_at,people,people_at,temperature,temperature_at",
                        "app.room_count_day classguard_app UPDATE entries,exits",
                        "app.room_alert_setting classguard_app UPDATE changed_at,changed_by_name,co2_critical,"
                                + "co2_warning,humidity_max,humidity_min,revision,temperature_max,temperature_min",
                        "app.room_alert classguard_app UPDATE closed_at,level,seen_at",
                        "app.device_disk_day classguard_app UPDATE power_on_hours,status,temperature_c,wear_percent",
                        "app.device_rules_key classguard_app UPDATE key_ids,reported_at",
                        // Map section 12 (0040): alerts, organization kinds, muted kinds of a user.
                        "app.device_alert classguard_app UPDATE acknowledged_at,acknowledged_by_name,closed_at,"
                                + "escalated_at,level,seen_at",
                        "app.alert_setting classguard_app UPDATE changed_at,disabled_kinds,escalate_after_minutes,"
                                + "revision",
                        "app.user_alert_preference classguard_app UPDATE email,muted_kinds",
                        // Map 12.7 and 12.10 (0046, D-225, D-226).
                        "app.email_setting classguard_app UPDATE changed_at,enabled,from_address,host,"
                                + "password_key_id,password_sealed,port,revision,security,username",
                        "app.email_message classguard_app UPDATE attempts,failure,finished_at,next_attempt_at,state",
                        "app.email_verification classguard_app UPDATE failures",
                        "app.pending_reset classguard_app UPDATE finished_at,finished_by_name,password_hash,state",
                        "app.access_recovery classguard_app UPDATE checked_at,code_hash,finished_at,finished_by_name,"
                                + "ready_at,state,wait_from",
                        "app.api_token classguard_app UPDATE last_used_at,revoked_at,revoked_by_name",
                        "app.webhook_endpoint classguard_app UPDATE changed_at,enabled,events,failures_in_row,"
                                + "last_failure,last_failure_at,last_success_at,name,revision,secret_version,url",
                        "app.webhook_delivery classguard_app UPDATE attempts,failure,finished_at,next_attempt_at,"
                                + "response_status,state",
                        "app.integration_cursor classguard_app UPDATE alert_since,audit_position",
                        "app.siem_setting classguard_app UPDATE alert_since,audit_position,ca_certificate,changed_at,"
                                + "enabled,host,last_failure,last_failure_at,last_sent_at,port,revision,sent_total",
                        "app.report_schedule classguard_app UPDATE next_run_at,recipients",
                        "app.organization_daily_statistic classguard_app UPDATE active,devices,devices_unwanted,"
                                + "online,open_critical,open_warning,recorded_at,rules_current,rules_total,"
                                + "seen_last_day",
                        "app.user_dashboard classguard_app UPDATE changed_at,revision,widgets",
                        "app.security_incident classguard_app UPDATE changed_at,changed_by_name,closed_at,revision,"
                                + "severity,state",
                        "app.room classguard_app UPDATE building_id,floor_id,name,revision",
                        "app.room_device classguard_app UPDATE added_at,room_id",
                        "app.room_site_rules classguard_app UPDATE assigned_at,rule_set_id",
                        "app.organization_site_rules classguard_app UPDATE assigned_at,rule_set_id",
                        "app.branch_site_rules classguard_app UPDATE assigned_at,rule_set_id",
                        "app.group_site_rules classguard_app UPDATE assigned_at,priority,rule_set_id",
                        "app.device_site_rules classguard_app UPDATE assigned_at,rule_set_id",
                        "app.room_timetable classguard_app UPDATE changed_at,changed_by_name,revision",
                        "app.site_rule_set classguard_app UPDATE archived_at,current_version,draft_app_mode,draft_apps,draft_categories,draft_changed_at,draft_changed_by_name,draft_domains,draft_mode,draft_pages,name,revision",
                        "app.timetable_setting classguard_app UPDATE changed_at,changed_by_name,revision,time_zone",
                        "app.web_filter_setting classguard_app UPDATE changed_at,changed_by_name,dns_filter,revision",
                        "app.web_block_count classguard_app UPDATE count,received_at",
                        "app.invitation classguard_app UPDATE revision,state",
                        "app.enrollment_token classguard_app UPDATE cancelled_at,cancelled_by_name,device_id,state,used_at",
                        "app.room_enrollment_code classguard_app UPDATE cancelled_at,cancelled_by_name,last_used_at,"
                                + "state,use_count",
                        "app.policy classguard_app UPDATE archived_at,current_version,draft_changed_at,"
                                + "draft_changed_by_name,draft_firewall,draft_screen_lock_minutes,name,revision",
                        "app.password_reset classguard_app UPDATE ended_at,state",
                        "app.inquiry classguard_app UPDATE changed_at,changed_by_name,revision,state",
                        "app.subscription_plan classguard_app UPDATE archived,changed_at,changed_by_name,device_limit,"
                                + "name,period_days,price_uzs,revision",
                        "app.subscription classguard_app UPDATE changed_at,device_limit,ends_at,plan_id,plan_name,"
                                + "revision,starts_at,trial",
                        "app.activation_code classguard_app UPDATE finished_at,finished_by_name,state",
                        "app.invoice classguard_app UPDATE finished_at,finished_by_name,paid_at,payment_method,"
                                + "payment_reference,revision,state",
                        "app.payment_transaction classguard_app UPDATE cancelled_at,performed_at,reason,state",
                        "app.agent_update_key classguard_app UPDATE changed_at,changed_by_name,public_key",
                        "app.agent_release classguard_app UPDATE changed_at,changed_by_name,notes,repeated,revision,"
                                + "stage,stage_started_at,state,stop_reason,stopped_at",
                        "app.agent_release_part classguard_app UPDATE data",
                        "app.agent_release_device classguard_app UPDATE answered_at,reason,result",
                        "app.agent_installer classguard_app UPDATE ready_at,sha256,state",
                        "app.agent_installer_part classguard_app UPDATE data",
                        "app.site_category_upload_part classguard_app UPDATE data",
                        "app.site_category_list_part classguard_app UPDATE data",
                        "app.job classguard_app UPDATE last_finished_at,last_result,last_started_at,locked_by,"
                                + "locked_until,next_start_at,paused_at,paused_by_name",
                        "app.service_setting classguard_app UPDATE announcement_level,announcement_message,"
                                + "announcement_until,changed_at,changed_by_name,default_language,maintenance,"
                                + "maintenance_message,maintenance_since,revision,support_email,support_link,"
                                + "support_name,support_phone",
                        "app.operator_account classguard_app UPDATE completed_at,name,password_change_required,"
                                + "password_hash,revision,state",
                        "app.operator_account classguard_operator_setup UPDATE password_hash,revision",
                        "app.operator_known_browser classguard_operator_setup UPDATE end_reason,ended_at",
                        "app.operator_session classguard_operator_setup UPDATE end_reason,ended_at",
                        "app.platform_chain classguard_operator_setup UPDATE last_position,last_value",
                        "app.operator_known_browser classguard_app UPDATE end_reason,ended_at",
                        "app.operator_session classguard_app UPDATE end_reason,ended_at,last_activity_at,"
                                + "last_verified_at",
                        "app.operator_setup_link classguard_app UPDATE state",
                        "app.organization classguard_app UPDATE display_name,kind,language,recovery_contact,"
                                + "recovery_contact_changed_at,revision,state",
                        "app.organization_audit_window classguard_app UPDATE blocked,combined_start,enrollment_refused,last_at,no_wait,over_limit,overflow,summarized",
                        "app.organization_chain classguard_app UPDATE last_position,last_value",
                        "app.platform_audit_window classguard_app UPDATE blocked,combined_start,enrollment_refused,last_at,no_wait,over_limit,overflow,summarized",
                        "app.platform_chain classguard_app UPDATE last_position,last_value",
                        "app.platform_chain classguard_retention UPDATE last_position,last_value",
                        "app.organization_chain classguard_retention UPDATE last_position,last_value",
                        "app.sign_in_failure classguard_app UPDATE state",
                        "app.sign_in_serial classguard_app UPDATE singleton",
                        "app.telemetry_hour classguard_app UPDATE count",
                        "app.user_account classguard_app UPDATE custom_role_id,disabled_at,email_verified_at,factor_reset_at,job_title,name,password_change_required,password_hash,password_reset_at,revision,role,scope,state,work_phone",
                        "app.custom_role classguard_app UPDATE name,permissions,revision",
                        "app.user_known_browser classguard_app UPDATE end_reason,ended_at",
                        "app.user_session classguard_app UPDATE end_reason,ended_at,last_activity_at,"
                                + "last_verified_at")));
    }

    /**
     * SELECT only on some columns (without the table right): the retention account reads only what decides the end
     * of an enrollment token, never its hash, label or creator (change file 0017).
     */
    @Test
    void columnOnlyReadRightsMatchTheList() {
        assertThat(lines("""
                SELECT table_schema || '.' || table_name || ' ' || grantee || ' SELECT '
                       || string_agg(column_name::text, ',' ORDER BY column_name)
                  FROM information_schema.column_privileges
                 WHERE table_schema IN ('app', 'audit') AND grantee LIKE 'classguard%'
                   AND grantee NOT IN ('classguard_migration', 'classguard_partition_owner', 'classguard_lookup_owner')
                   AND privilege_type = 'SELECT'
                   AND NOT has_table_privilege(grantee, (table_schema || '.' || table_name)::regclass, 'SELECT')
                 GROUP BY table_schema, table_name, grantee;"""))
                .containsExactly("app.enrollment_token classguard_retention SELECT cancelled_at,expires_at,id,"
                        + "organization_id,state,used_at");
    }

    /** Functions and views of the product schemas, with owner, rights and security mode. */
    @Test
    void functionsAndViewsMatchTheList() {
        assertThat(lines("""
                SELECT 'function ' || p.oid::regprocedure::text || ' owner=' || pg_get_userbyid(p.proowner)
                       || ' definer=' || p.prosecdef || ' execute='
                       || coalesce((SELECT string_agg(r.rolname, ',' ORDER BY r.rolname) FROM pg_roles r
                                     WHERE r.oid <> p.proowner AND r.rolname LIKE 'classguard%'
                                       AND has_function_privilege(r.oid, p.oid, 'EXECUTE')), '-')
                       || ' public=' || has_function_privilege('public', p.oid, 'EXECUTE')
                  FROM pg_proc p WHERE p.pronamespace IN ('app'::regnamespace, 'audit'::regnamespace, 'lookup'::regnamespace)
                UNION ALL
                SELECT 'view ' || schemaname || '.' || viewname FROM pg_views WHERE schemaname IN ('app', 'audit', 'lookup')
                UNION ALL
                SELECT 'lookup column ' || table_name || '.' || column_name FROM information_schema.column_privileges
                 WHERE grantee = 'classguard_lookup_owner' AND privilege_type = 'SELECT';"""))
                .containsExactlyElementsOf(new TreeSet<>(List.of(
                        "function audit.create_parts(integer) owner=classguard_partition_owner definer=true"
                                + " execute=classguard_partition_maintenance public=false",
                        "function lookup.sign_in_account(text,text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "function lookup.user_session(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "function lookup.user_known_browser(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "function lookup.organization_list(uuid,integer) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "function lookup.organization_ids(uuid,integer) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_retention public=false",
                        "function lookup.invitation(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column invitation.organization_id", "lookup column invitation.id",
                        "lookup column invitation.token_hash", "lookup column invitation.state",
                        "lookup column invitation.expires_at",
                        // M4-1 (change file 0018): token by hash; no lookup of credentials across organizations.
                        "function lookup.enrollment_token(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column enrollment_token.organization_id", "lookup column enrollment_token.id",
                        "lookup column enrollment_token.token_hash",
                        // Map 19.1 (change file 0051, D-227): an active API token by hash.
                        "function lookup.api_token(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column api_token.organization_id", "lookup column api_token.id",
                        "lookup column api_token.token_hash", "lookup column api_token.revoked_at",
                        "lookup column api_token.expires_at",
                        // Room-device API (change file 0081, D-277): an active room sensor key by hash.
                        "function lookup.room_sensor(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column room_sensor.organization_id", "lookup column room_sensor.id",
                        "lookup column room_sensor.token_hash", "lookup column room_sensor.revoked_at",
                        // C-7 (change file 0032): room code by hash.
                        "function lookup.room_enrollment_code(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column room_enrollment_code.organization_id", "lookup column room_enrollment_code.id",
                        "lookup column room_enrollment_code.code_hash",
                        // C-5a (change file 0023): the organization and device of a not ended credential by the
                        // fingerprint of the key proven in TLS (DATABASE_ARCHITECTURE §3.4).
                        "function lookup.device_credential(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column device_credential.organization_id", "lookup column device_credential.device_id",
                        "lookup column device_credential.fingerprint", "lookup column device_credential.ended_at",
                        // Change file 0063 (FR-DEV-003/4, map 5.19): the device of a renewed credential, so a replaced
                        // key can mark its device as a suspected copy before it is refused.
                        "function lookup.replaced_device_credential(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column device_credential.end_reason",
                        // Change file 0028: rooms a limited user reaches (named rooms and the rooms of named
                        // branches); security_invoker, so it runs with the caller's rights and row rules.
                        "view app.user_room_scope",
                        // Change file 0050 (D-222): keeps a paused job at infinity; run only as a trigger.
                        "function app.job_keep_paused() owner=classguard_migration definer=false execute=-"
                                + " public=false",
                        "function lookup.password_reset(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column password_reset.organization_id", "lookup column password_reset.id",
                        "lookup column password_reset.token_hash", "lookup column password_reset.state",
                        "lookup column password_reset.expires_at",
                        // Map 17.7 (change file 0059, D-245): an invoice's organization by its number, for the
                        // payment provider's calls.
                        "function lookup.invoice(text) owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column invoice.organization_id", "lookup column invoice.id",
                        "lookup column invoice.number", "lookup column invoice.state", "lookup column invoice.amount_uzs",
                        // Map 6.11 (change file 0065): agent versions in use as counts, for the Platform Operator.
                        "function lookup.agent_versions() owner=classguard_lookup_owner definer=true"
                                + " execute=classguard_app public=false",
                        "lookup column device.state", "lookup column device.agent_version",
                        // Written exception (§3.4): the function owner may bypass row rules, only these columns.
                        "lookup column organization.id", "lookup column organization.display_name",
                        "lookup column organization.sign_in_name",
                        "lookup column organization.state", "lookup column user_account.email",
                        "lookup column user_account.id", "lookup column user_account.organization_id",
                        "lookup column user_account.password_hash", "lookup column user_account.state",
                        "lookup column user_session.ended_at", "lookup column user_session.id",
                        "lookup column user_session.last_activity_at", "lookup column user_session.last_verified_at",
                        "lookup column user_session.organization_id", "lookup column user_session.started_at",
                        "lookup column user_session.token_hash", "lookup column user_session.user_id",
                        "lookup column user_known_browser.organization_id", "lookup column user_known_browser.id",
                        "lookup column user_known_browser.user_id", "lookup column user_known_browser.value_hash",
                        "lookup column user_known_browser.expires_at",
                        "lookup column user_known_browser.ended_at")));
    }

    @Test
    void schemasRolesAndMembershipsMatchTheList() {
        assertThat(lines("""
                SELECT 'schema ' || nspname || ' owner=' || pg_get_userbyid(nspowner) || ' usage='
                       || coalesce((SELECT string_agg(r.rolname, ',' ORDER BY r.rolname) FROM pg_roles r
                                     WHERE r.oid <> n.nspowner AND (r.rolname LIKE 'classguard%' OR r.rolname = 'public')
                                       AND has_schema_privilege(r.oid, n.oid, 'USAGE')), '-')
                       || ' create='
                       || coalesce((SELECT string_agg(r.rolname, ',' ORDER BY r.rolname) FROM pg_roles r
                                     WHERE r.oid <> n.nspowner AND (r.rolname LIKE 'classguard%' OR r.rolname = 'public')
                                       AND has_schema_privilege(r.oid, n.oid, 'CREATE')), '-')
                  FROM pg_namespace n WHERE nspname IN ('app', 'audit', 'lookup', 'public')
                UNION ALL
                SELECT 'role ' || rolname || ' login=' || rolcanlogin || ' super=' || rolsuper || ' bypassrls='
                       || rolbypassrls || ' createrole=' || rolcreaterole || ' createdb=' || rolcreatedb
                  FROM pg_roles WHERE rolname LIKE 'classguard%'
                UNION ALL
                SELECT 'member ' || pg_get_userbyid(member) || '>' || pg_get_userbyid(roleid) || ' inherit='
                       || inherit_option || ' set=' || set_option || ' admin=' || admin_option
                  FROM pg_auth_members
                 WHERE pg_get_userbyid(member) LIKE 'classguard%' OR pg_get_userbyid(roleid) LIKE 'classguard%';"""))
                .containsExactlyElementsOf(new TreeSet<>(List.of(
                        "member classguard_migration>classguard_lookup_owner inherit=false set=true admin=false",
                        "member classguard_migration>classguard_partition_owner inherit=false set=true admin=false",
                        "role classguard_app login=true super=false bypassrls=false createrole=false createdb=false",
                        // Map section 16 (D-213): replication only, no right on any object.
                        "role classguard_backup login=true super=false bypassrls=false createrole=false createdb=false",
                        "role classguard_lookup_owner login=false super=false bypassrls=true createrole=false createdb=false",
                        "role classguard_migration login=true super=false bypassrls=false createrole=false"
                                + " createdb=false",
                        // D-246: the operator setup command.
                        "role classguard_operator_setup login=true super=false bypassrls=false createrole=false"
                                + " createdb=false",
                        "role classguard_partition_maintenance login=true super=false bypassrls=false"
                                + " createrole=false createdb=false",
                        "role classguard_partition_owner login=false super=false bypassrls=false createrole=false"
                                + " createdb=false",
                        "role classguard_retention login=true super=false bypassrls=false createrole=false"
                                + " createdb=false",
                        "schema app owner=classguard_migration usage=classguard_app,classguard_lookup_owner,"
                                + "classguard_operator_setup,classguard_retention create=-",
                        "schema audit owner=classguard_partition_owner usage=classguard_app,classguard_operator_setup,"
                                + "classguard_partition_maintenance,classguard_retention create=-",
                        "schema lookup owner=classguard_migration usage=classguard_app,classguard_lookup_owner,classguard_retention"
                                + " create=classguard_lookup_owner",
                        "schema public owner=pg_database_owner usage=- create=-")));
    }
}
