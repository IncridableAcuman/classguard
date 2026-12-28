package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.identity.internal.session.Permissions;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.RecentVerification;
import uz.classguard.platform.api.RouteRule;
import uz.classguard.platform.api.RouteRules;

/**
 * FR-IAM-007 and AT-011/AT-012 without a database:
 * <ul>
 * <li>every route of a controller has exactly one permission entry, and every entry has a route (criterion 2);</li>
 * <li>every entry equals the row of SRS §6 written out below (Auth, Permission, "V");</li>
 * <li>every role is tried against every route, and the result follows SRS §5 (criterion 1); the Platform Operator
 * never reaches a route of an organization's data (criterion 3);</li>
 * <li>the order of the checks: 401 before 403, permission before verification.</li>
 * </ul>
 */
class RouteRulesTest {

    /** SRS §6 rows of the routes that exist: "OPEN", "SESSION", or the permission, with "+V" for a verified route. */
    private static final Map<String, String> SRS_ROUTES = new TreeMap<>(Map.ofEntries(
            Map.entry("GET /health", "OPEN"),
            Map.entry("GET /metrics", "OPEN"),
            Map.entry("PUT /room-devices/v1/readings", "OPEN"),
            // Console files (ADR-003, ConsoleFiles): static pages and built assets, no data.
            Map.entry("GET /", "OPEN"),
            Map.entry("GET /sign-in", "OPEN"),
            Map.entry("GET /devices", "OPEN"),
            Map.entry("GET /devices/{id}", "OPEN"),
            Map.entry("GET /groups", "OPEN"),
            Map.entry("GET /groups/{id}", "OPEN"),
            Map.entry("GET /rooms", "OPEN"),
            Map.entry("GET /rooms/{id}", "OPEN"),
            Map.entry("GET /site-rules", "OPEN"),
            Map.entry("GET /site-rules/{id}", "OPEN"),
            Map.entry("GET /site-rule-levels", "OPEN"),
            Map.entry("GET /site-rule-compliance", "OPEN"),
            Map.entry("GET /policies", "OPEN"),
            Map.entry("GET /policies/{id}", "OPEN"),
            Map.entry("GET /enrollment-tokens", "OPEN"),
            Map.entry("GET /structure", "OPEN"),
            Map.entry("GET /departments", "OPEN"),
            Map.entry("GET /departments/{id}", "OPEN"),
            Map.entry("GET /organization", "OPEN"),
            Map.entry("GET /organizations", "OPEN"),
            Map.entry("GET /backup", "OPEN"),
            Map.entry("GET /subscription", "OPEN"),
            Map.entry("GET /subscriptions", "OPEN"),
            Map.entry("GET /subscriptions/{id}", "OPEN"),
            // Map section 17, subscription and licensing (D-218 to D-221).
            Map.entry("GET /api/v1/subscription", "SESSION"),
            Map.entry("GET /api/v1/subscription/history", "organization.manage+W"),
            Map.entry("POST /api/v1/subscription/activation", "organization.manage+W"),
            // Map 17.7 online payment (D-245): the owner's link; the provider's calls check their own signature.
            Map.entry("GET /api/v1/subscription/payment-providers", "organization.manage+W"),
            Map.entry("GET /api/v1/subscription/quote", "organization.manage+W"),
            Map.entry("POST /api/v1/subscription/invoices", "organization.manage+W"),
            Map.entry("POST /api/v1/subscription/invoices/{id}/cancellation", "organization.manage+W"),
            Map.entry("GET /api/v1/subscription/invoices/{id}/payment-link", "organization.manage+W"),
            Map.entry("POST /payment/payme", "OPEN"),
            Map.entry("POST /payment/click/prepare", "OPEN"),
            Map.entry("POST /payment/click/complete", "OPEN"),
            Map.entry("GET /api/v1/subscription-plans", "org.manage"),
            Map.entry("POST /api/v1/subscription-plans", "org.manage+V"),
            Map.entry("PUT /api/v1/subscription-plans/{id}", "org.manage+V"),
            Map.entry("GET /api/v1/subscriptions", "org.manage"),
            Map.entry("GET /api/v1/organizations/{id}/subscription", "org.manage"),
            Map.entry("POST /api/v1/organizations/{id}/subscription", "org.manage+V"),
            Map.entry("POST /api/v1/organizations/{id}/activation-codes", "org.manage+V"),
            Map.entry("DELETE /api/v1/organizations/{id}/activation-codes/{codeId}", "org.manage"),
            Map.entry("POST /api/v1/organizations/{id}/invoices", "org.manage"),
            Map.entry("POST /api/v1/organizations/{id}/invoices/{invoiceId}/payment", "org.manage+V"),
            Map.entry("POST /api/v1/organizations/{id}/invoices/{invoiceId}/cancellation", "org.manage"),
            Map.entry("GET /inquiries", "OPEN"),
            Map.entry("GET /integrations", "OPEN"),
            Map.entry("GET /audit", "OPEN"),
            Map.entry("GET /roles", "OPEN"),
            Map.entry("GET /users", "OPEN"),
            Map.entry("GET /directory", "OPEN"),
            Map.entry("GET /profile", "OPEN"),
            Map.entry("GET /assets/{name}", "OPEN"),
            Map.entry("GET /welcome", "OPEN"),
            Map.entry("GET /welcome/", "OPEN"),
            Map.entry("GET /welcome/{name}", "OPEN"),
            Map.entry("GET /welcome/assets/{name}", "OPEN"),
            Map.entry("POST /api/v1/session", "OPEN"),
            Map.entry("POST /api/v1/operator-session", "OPEN"),
            Map.entry("GET /api/v1/me", "SESSION"),
            Map.entry("DELETE /api/v1/session", "SESSION"),
            Map.entry("POST /api/v1/organizations", "org.manage+V"),
            Map.entry("GET /api/v1/organizations", "org.manage"),
            Map.entry("PATCH /api/v1/organizations/{id}", "org.manage+V"),
            // Landing page contact form: open to send; the Platform Operator reads and handles.
            Map.entry("POST /api/v1/inquiries", "OPEN"),
            Map.entry("GET /api/v1/inquiries", "org.manage"),
            Map.entry("PATCH /api/v1/inquiries/{id}", "org.manage"),
            Map.entry("GET /api/v1/users", "user.manage"),
            // Map 4.12 (register §1.35): the employee directory for every console session.
            Map.entry("GET /api/v1/directory", "SESSION"),
            // D-194: work details, the own ones for every session, others' with user.manage.
            Map.entry("GET /api/v1/me/details", "SESSION"),
            Map.entry("PUT /api/v1/me/details", "SESSION"),
            Map.entry("GET /api/v1/users/{id}/details", "user.manage"),
            Map.entry("PUT /api/v1/users/{id}/details", "user.manage"),
            Map.entry("GET /api/v1/roles", "user.manage"),
            Map.entry("POST /api/v1/roles", "user.manage+V+W"),
            Map.entry("PATCH /api/v1/roles/{id}", "user.manage+V+W"),
            Map.entry("DELETE /api/v1/roles/{id}", "user.manage+V+W"),
            Map.entry("PATCH /api/v1/users/{id}", "user.manage+V"),
            Map.entry("POST /api/v1/users", "user.manage+V"),
            Map.entry("GET /api/v1/audit-events", "audit.read+W"),
            // Device map 13.7 and 13.9: security events and the audit export.
            Map.entry("GET /api/v1/audit-export", "data.export+W"),
            Map.entry("GET /api/v1/security-events", "audit.read+W"),
            // Map section 18: operations view, jobs, maintenance mode, features, service state.
            Map.entry("GET /api/v1/operations", "service.view"),
            Map.entry("GET /api/v1/operations/settings", "service.view"),
            Map.entry("PUT /api/v1/operations/settings", "org.manage"),
            Map.entry("GET /api/v1/public-settings", "OPEN"),
            Map.entry("GET /api/v1/operations/log", "service.view"),
            Map.entry("POST /api/v1/operations/jobs/{name}/run", "org.manage"),
            Map.entry("POST /api/v1/operations/jobs/{name}/pause", "org.manage"),
            Map.entry("POST /api/v1/operations/jobs/{name}/resume", "org.manage"),
            Map.entry("PUT /api/v1/operations/maintenance", "org.manage"),
            Map.entry("GET /api/v1/organizations/{id}/features", "org.manage"),
            Map.entry("PUT /api/v1/organizations/{id}/features/{feature}", "org.manage"),
            Map.entry("GET /api/v1/service-state", "SESSION"),
            // Device map 13.15: security incidents.
            Map.entry("GET /api/v1/security-incidents", "audit.read+W"),
            Map.entry("POST /api/v1/security-incidents", "audit.read+W"),
            Map.entry("GET /api/v1/security-incidents/{id}", "audit.read+W"),
            Map.entry("PATCH /api/v1/security-incidents/{id}", "audit.read+W"),
            Map.entry("POST /api/v1/security-incidents/{id}/notes", "audit.read+W"),
            // FR-AUD-002: chain value for the owner, last check for the operator.
            Map.entry("GET /api/v1/audit-chain", "organization.manage+W"),
            Map.entry("GET /api/v1/platform/audit-check", "service.view"),
            // Map section 16 (D-216): the state of the backup for the Platform Operator.
            Map.entry("GET /api/v1/platform/backup", "service.view"),
            Map.entry("POST /api/v1/users/{id}/password-reset", "user.manage+V"),
            Map.entry("PUT /api/v1/me/password", "SESSION+V"),
            Map.entry("PUT /api/v1/me/initial-password", "SESSION"),
            // D-181: the second factor.
            Map.entry("POST /api/v1/session/factor/registration", "OPEN"),
            Map.entry("POST /api/v1/session/factor", "OPEN"),
            Map.entry("POST /api/v1/session/verify", "SESSION"),
            Map.entry("GET /api/v1/me/factor", "SESSION"),
            Map.entry("POST /api/v1/me/factor/recovery-codes", "SESSION+V"),
            Map.entry("POST /api/v1/users/{id}/factor-reset", "user.manage+V"),
            // D-182: security notices.
            // FR-IAM-009/4: a waiting second reset, for the user concerned or user.manage.
            Map.entry("GET /api/v1/users/{id}/pending-reset", "SESSION"),
            Map.entry("DELETE /api/v1/users/{id}/pending-reset", "SESSION"),
            Map.entry("GET /api/v1/me/email-verification", "SESSION"),
            Map.entry("POST /api/v1/me/email-verification", "SESSION"),
            Map.entry("POST /api/v1/me/email-verification/confirm", "SESSION"),
            Map.entry("GET /api/v1/me/notices", "SESSION"),
            // Map section 14 (D-209 to D-212): the dashboard; each section checks its own permission.
            Map.entry("GET /api/v1/dashboard", "SESSION"),
            Map.entry("GET /api/v1/dashboard/history", "SESSION"),
            Map.entry("GET /api/v1/dashboard/export", "SESSION"),
            Map.entry("GET /api/v1/me/dashboard-widgets", "SESSION"),
            Map.entry("PUT /api/v1/me/dashboard-widgets", "SESSION"),
            Map.entry("GET /dashboard", "OPEN"),
            Map.entry("POST /api/v1/me/notices/read", "SESSION"),
            // D-184: own sessions, own sign-in history, forced sign-out.
            Map.entry("GET /api/v1/me/sessions", "SESSION"),
            Map.entry("DELETE /api/v1/me/sessions", "SESSION"),
            Map.entry("DELETE /api/v1/me/sessions/{id}", "SESSION"),
            Map.entry("GET /api/v1/me/sign-ins", "SESSION"),
            Map.entry("DELETE /api/v1/users/{id}/sessions", "user.manage"),
            Map.entry("GET /api/v1/devices", "device.read"),
            Map.entry("GET /api/v1/device-export", "data.export"),
            Map.entry("GET /api/v1/devices/{id}", "device.read"),
            Map.entry("GET /api/v1/device-tags", "device.read"),
            Map.entry("GET /api/v1/devices/{id}/events", "device.read"),
            Map.entry("GET /api/v1/devices/{id}/inventory", "device.read"),
            Map.entry("GET /api/v1/devices/{id}/software", "device.read"),
            Map.entry("GET /api/v1/devices/{id}/setting-results", "device.read"),
            Map.entry("GET /api/v1/alerts", "device.read"),
            Map.entry("POST /api/v1/alerts/{id}/acknowledge", "device.manage"),
            Map.entry("GET /api/v1/alert-settings", "device.read"),
            Map.entry("PUT /api/v1/alert-settings", "policy.manage+W"),
            Map.entry("GET /api/v1/me/alert-preferences", "device.read"),
            Map.entry("PUT /api/v1/me/alert-preferences", "device.read"),
            // Map 12.7 (D-225): the organization's SMTP server, a test e-mail, the e-mail history.
            Map.entry("GET /api/v1/email-settings", "policy.manage+W"),
            Map.entry("PUT /api/v1/email-settings", "policy.manage+W"),
            Map.entry("POST /api/v1/email-settings/test", "policy.manage+W"),
            Map.entry("GET /api/v1/email-messages", "policy.manage+W"),
            // Map 19.1 to 19.3 (D-227): API tokens and the API description.
            Map.entry("GET /api/v1/api-tokens", "user.manage+W"),
            Map.entry("POST /api/v1/api-tokens", "user.manage+V+W"),
            Map.entry("DELETE /api/v1/api-tokens/{id}", "user.manage+V+W"),
            Map.entry("GET /api/v1/api-description", "SESSION"),
            // Map 19.4 and 19.7 (D-228, D-229): webhooks and the SIEM export.
            Map.entry("GET /api/v1/webhooks", "user.manage+W"),
            Map.entry("POST /api/v1/webhooks", "user.manage+V+W"),
            Map.entry("PATCH /api/v1/webhooks/{id}", "user.manage+V+W"),
            Map.entry("DELETE /api/v1/webhooks/{id}", "user.manage+V+W"),
            Map.entry("POST /api/v1/webhooks/{id}/secret", "user.manage+V+W"),
            Map.entry("POST /api/v1/webhooks/{id}/test", "user.manage+W"),
            Map.entry("GET /api/v1/webhooks/{id}/deliveries", "user.manage+W"),
            Map.entry("GET /api/v1/siem-settings", "user.manage+W"),
            Map.entry("PUT /api/v1/siem-settings", "user.manage+V+W"),
            Map.entry("POST /api/v1/siem-settings/test", "user.manage+W"),
            // Map section 15: reports; each report's permission is checked by the service.
            Map.entry("GET /api/v1/reports", "SESSION"),
            Map.entry("GET /api/v1/reports/{id}", "SESSION"),
            Map.entry("GET /api/v1/reports/{id}/export", "data.export"),
            Map.entry("GET /api/v1/report-schedules", "SESSION"),
            Map.entry("POST /api/v1/report-schedules", "SESSION"),
            Map.entry("DELETE /api/v1/report-schedules/{id}", "SESSION"),
            // D-237: recipients of a scheduled report by e-mail.
            Map.entry("PATCH /api/v1/report-schedules/{id}", "data.export"),
            Map.entry("GET /api/v1/report-recipients", "data.export"),
            Map.entry("GET /api/v1/report-runs", "SESSION"),
            Map.entry("GET /api/v1/report-runs/{id}/content", "data.export"),
            Map.entry("GET /api/v1/unwanted-software", "device.read"),
            Map.entry("GET /api/v1/unwanted-software/findings", "device.read"),
            Map.entry("POST /api/v1/unwanted-software", "policy.manage+W"),
            Map.entry("DELETE /api/v1/unwanted-software/{id}", "policy.manage+W"),
            Map.entry("PATCH /api/v1/devices/{id}", "device.manage"),
            Map.entry("POST /api/v1/devices/{id}/revoke", "device.manage+V"),
            Map.entry("POST /api/v1/devices/{id}/retire", "device.manage+V"),
            Map.entry("GET /api/v1/devices/{id}/removal-code", "device.manage"),
            Map.entry("POST /api/v1/devices/{id}/removal-code", "device.manage+V"),
            Map.entry("DELETE /api/v1/devices/{id}/removal-code", "device.manage"),
            Map.entry("GET /api/v1/groups", "device.read+W"),
            Map.entry("POST /api/v1/groups", "group.manage+W"),
            Map.entry("PATCH /api/v1/groups/{id}", "group.manage+W"),
            Map.entry("DELETE /api/v1/groups/{id}", "group.manage+W"),
            Map.entry("POST /api/v1/groups/{id}/members", "group.manage+W"),
            // Classroom track C-1 (D-165, docs/product/CLASSROOM_TRACK.md).
            Map.entry("GET /api/v1/branches", "device.read"),
            Map.entry("POST /api/v1/branches", "group.manage+W"),
            Map.entry("PATCH /api/v1/branches/{id}", "group.manage"),
            Map.entry("DELETE /api/v1/branches/{id}", "group.manage+W"),
            Map.entry("POST /api/v1/branches/{id}/rooms", "group.manage"),
            Map.entry("GET /api/v1/rooms/{id}", "device.read"),
            Map.entry("PATCH /api/v1/rooms/{id}", "group.manage"),
            Map.entry("DELETE /api/v1/rooms/{id}", "group.manage"),
            Map.entry("POST /api/v1/rooms/{id}/devices", "group.manage"),
            Map.entry("GET /api/v1/organization", "SESSION"),
            Map.entry("PATCH /api/v1/organization", "organization.manage+W"),
            // FR-IAM-006 (D-247): the recovery contact and access recovery by the Platform Operator.
            Map.entry("GET /api/v1/organization/recovery-contact", "organization.manage+W"),
            Map.entry("PUT /api/v1/organization/recovery-contact", "organization.manage+V+W"),
            Map.entry("GET /api/v1/organizations/{id}/access-recovery", "org.manage"),
            Map.entry("POST /api/v1/organizations/{id}/access-recovery", "org.manage+V"),
            Map.entry("GET /api/v1/access-recoveries", "organization.manage+W"),
            // Map 7.17 (D-249): key change of the rules signing key.
            Map.entry("GET /api/v1/platform/rules-key", "service.view"),
            Map.entry("DELETE /api/v1/access-recoveries/{id}", "organization.manage+W"),
            Map.entry("POST /api/v1/branches/{id}/buildings", "group.manage"),
            Map.entry("PATCH /api/v1/buildings/{id}", "group.manage"),
            Map.entry("DELETE /api/v1/buildings/{id}", "group.manage"),
            Map.entry("POST /api/v1/buildings/{id}/floors", "group.manage"),
            Map.entry("PATCH /api/v1/floors/{id}", "group.manage"),
            Map.entry("DELETE /api/v1/floors/{id}", "group.manage"),
            Map.entry("PUT /api/v1/rooms/{id}/place", "group.manage"),
            Map.entry("GET /api/v1/departments", "device.read+W"),
            Map.entry("POST /api/v1/departments", "group.manage+W"),
            Map.entry("GET /api/v1/departments/{id}", "device.read+W"),
            Map.entry("PATCH /api/v1/departments/{id}", "group.manage+W"),
            Map.entry("DELETE /api/v1/departments/{id}", "group.manage+W"),
            Map.entry("POST /api/v1/departments/{id}/rooms", "group.manage+W"),
            Map.entry("POST /api/v1/departments/{id}/members", "user.manage+W"),
            // Classroom track C-2 (D-165): website rules.
            Map.entry("GET /api/v1/site-rules", "policy.read"),
            Map.entry("GET /api/v1/site-rule-templates", "policy.read"),
            Map.entry("GET /api/v1/site-rules/{id}", "policy.read"),
            Map.entry("POST /api/v1/site-rules", "policy.manage+W"),
            Map.entry("PATCH /api/v1/site-rules/{id}", "policy.manage+W"),
            Map.entry("DELETE /api/v1/site-rules/{id}", "policy.manage+W"),
            Map.entry("POST /api/v1/site-rules/{id}/versions", "policy.manage+V+W"),
            Map.entry("PUT /api/v1/site-rules/{id}/rooms", "policy.manage"),
            // Map section 7 (D-196 to D-199): rule sets on the other levels and the compliance view.
            Map.entry("GET /api/v1/site-rule-levels", "policy.read"),
            Map.entry("PUT /api/v1/site-rule-levels/organization", "policy.manage+W"),
            Map.entry("PUT /api/v1/branches/{id}/site-rules", "policy.manage"),
            Map.entry("PUT /api/v1/groups/{id}/site-rules", "policy.manage+W"),
            Map.entry("PUT /api/v1/devices/{id}/site-rules", "policy.manage"),
            Map.entry("GET /api/v1/site-rule-compliance", "policy.read"),
            // Classroom track C-3 (D-168): lesson timetables.
            Map.entry("GET /api/v1/rooms/{id}/timetable", "policy.read"),
            Map.entry("PUT /api/v1/rooms/{id}/timetable", "policy.manage"),
            Map.entry("GET /api/v1/timetable-settings", "policy.read"),
            Map.entry("PUT /api/v1/timetable-settings", "policy.manage+W"),
            Map.entry("GET /api/v1/policies", "policy.read+W"),
            Map.entry("GET /api/v1/policies/{id}", "policy.read+W"),
            Map.entry("GET /api/v1/policies/{id}/results", "policy.read+W"),
            Map.entry("POST /api/v1/policies", "policy.manage+W"),
            Map.entry("PATCH /api/v1/policies/{id}", "policy.manage+W"),
            Map.entry("DELETE /api/v1/policies/{id}", "policy.manage+W"),
            Map.entry("POST /api/v1/policies/{id}/versions", "policy.manage+V+W"),
            // SRS: "Session, V (not for preview)": the controller checks V for a real change (PolicyControllerTest).
            Map.entry("PUT /api/v1/policies/{id}/assignments", "policy.manage+W"),
            // M4-0 (D-155): token management only; no agent route (D-110).
            Map.entry("POST /api/v1/enrollment-tokens", "device.enroll+W"),
            Map.entry("GET /api/v1/enrollment-tokens", "device.enroll+W"),
            Map.entry("DELETE /api/v1/enrollment-tokens/{id}", "device.enroll+W"),
            // C-7 (D-176): room enrollment codes, limited to the rooms of the scope by the service.
            Map.entry("GET /api/v1/rooms/{id}/enrollment-codes", "device.enroll"),
            Map.entry("POST /api/v1/rooms/{id}/enrollment-codes", "device.enroll"),
            Map.entry("DELETE /api/v1/room-enrollment-codes/{id}", "device.enroll"),
            // SRS §6.3 agent API: a device key in the TLS connection, then the enrollment token with that key
            // (D-110 option A, D-158, ADR-009: the route checks the kind of sign-in).
            Map.entry("POST /agent/v1/enroll", "DEVICE_KEY"),
            // C-5a (D-157): the heartbeat; the device is known only from the TLS key, checked on every request.
            Map.entry("POST /agent/v1/heartbeat", "DEVICE_KEY"),
            // FR-AGENT-004: credential renewal.
            Map.entry("POST /agent/v1/credential", "DEVICE_KEY"),
            Map.entry("POST /agent/v1/credential/confirm", "DEVICE_KEY"),
            Map.entry("PUT /agent/v1/inventory", "DEVICE_KEY"),
            // Map section 11 (D-200, D-201): typed device tasks, fetched and answered by the agent of the device key.
            Map.entry("GET /agent/v1/tasks", "DEVICE_KEY"),
            Map.entry("POST /agent/v1/tasks/{id}/result", "DEVICE_KEY"),
            Map.entry("POST /agent/v1/policy-results", "DEVICE_KEY"),
            Map.entry("GET /api/v1/devices/{id}/tasks", "device.read"),
            Map.entry("POST /api/v1/devices/{id}/tasks", "device.manage+V"),
            Map.entry("POST /api/v1/devices/{id}/inventory-request", "device.manage"),
            Map.entry("POST /api/v1/rooms/{id}/tasks", "device.manage+V"),
            Map.entry("POST /api/v1/device-tasks/{id}/cancel", "device.manage"),
            // Map 9.7 to 9.12 (D-258): software packages and deployments; the agent downloads a package of its task.
            Map.entry("GET /api/v1/software-packages", "device.read"),
            Map.entry("POST /api/v1/software-packages", "device.manage+V"),
            Map.entry("PUT /api/v1/software-packages/{id}/parts/{part}", "device.manage"),
            Map.entry("POST /api/v1/software-packages/{id}/completion", "device.manage"),
            Map.entry("DELETE /api/v1/software-packages/{id}", "device.manage"),
            Map.entry("POST /api/v1/software-deployments", "device.manage+V"),
            Map.entry("GET /api/v1/software-deployments", "device.read"),
            Map.entry("GET /api/v1/software-deployments/{batch}", "device.read"),
            Map.entry("GET /agent/v1/software/{id}/file", "DEVICE_KEY"),
            // Map 11.7 and 11.8 (D-270): screen sessions with consent; only the viewer who asked sees a session.
            Map.entry("POST /api/v1/devices/{id}/screen-sessions", "device.manage+V"),
            Map.entry("GET /api/v1/devices/{id}/screen-sessions", "device.read"),
            Map.entry("GET /api/v1/screen-sessions/{id}", "device.manage"),
            Map.entry("GET /api/v1/screen-sessions/{id}/frame", "device.manage"),
            Map.entry("POST /api/v1/screen-sessions/{id}/end", "device.manage"),
            Map.entry("POST /agent/v1/screen-sessions/{id}/start", "DEVICE_KEY"),
            Map.entry("POST /agent/v1/screen-sessions/{id}/answer", "DEVICE_KEY"),
            Map.entry("PUT /agent/v1/screen-sessions/{id}/frame", "DEVICE_KEY"),
            Map.entry("POST /agent/v1/screen-sessions/{id}/end", "DEVICE_KEY"),
            // Map 11.9 (D-272): control with consent; inputs only from the viewer who asked.
            Map.entry("POST /api/v1/screen-sessions/{id}/input", "device.manage"),
            Map.entry("GET /agent/v1/screen-sessions/{id}/input", "DEVICE_KEY"),
            // D-278: AI IT operations, part 1; a fix needs device.manage and a fresh verification.
            Map.entry("GET /api/v1/insights", "device.read"),
            Map.entry("GET /api/v1/insights/rooms/{id}/causes", "device.read"),
            Map.entry("GET /api/v1/insights/devices/{id}/causes", "device.read"),
            Map.entry("GET /api/v1/insights/capacity", "device.read"),
            Map.entry("POST /api/v1/insights/ask", "device.read"),
            Map.entry("POST /api/v1/insights/fixes", "device.manage+V"),
            Map.entry("PUT /agent/v1/metrics", "DEVICE_KEY"),
            // Map 8.13 to 8.15 (D-261, D-262): DNS filter switch, block counts from the agent, their statistics.
            Map.entry("PUT /agent/v1/web-blocks", "DEVICE_KEY"),
            Map.entry("GET /api/v1/web-filter-settings", "policy.read"),
            Map.entry("PUT /api/v1/web-filter-settings", "policy.manage+W"),
            Map.entry("GET /api/v1/bell-settings", "policy.read"),
            Map.entry("PUT /api/v1/bell-settings", "policy.manage+W"),
            Map.entry("GET /api/v1/room-sensors", "device.read"),
            Map.entry("POST /api/v1/room-sensors", "device.manage"),
            Map.entry("DELETE /api/v1/room-sensors/{id}", "device.manage"),
            Map.entry("GET /api/v1/room-conditions", "device.read"),
            Map.entry("PUT /api/v1/room-conditions/{roomId}/capacity", "device.manage"),
            Map.entry("GET /api/v1/room-alerts", "device.read"),
            Map.entry("GET /api/v1/room-counts", "device.read"),
            Map.entry("GET /api/v1/room-alert-limits", "device.read"),
            Map.entry("PUT /api/v1/room-alert-limits", "device.manage+W"),
            Map.entry("GET /api/v1/web-blocks", "policy.read"),
            // Map section 10 (D-205 to D-208): metrics of a device and the monitoring view.
            Map.entry("GET /api/v1/devices/{id}/metrics", "device.read"),
            Map.entry("GET /api/v1/devices/{id}/disk-history", "device.read"),
            Map.entry("GET /api/v1/monitoring", "device.read"),
            Map.entry("GET /monitoring", "OPEN"),
            // C-4: the signed effective rules of the device of the TLS key, and their preview in the console.
            Map.entry("GET /agent/v1/rules", "DEVICE_KEY"),
            // Map 8.6 (D-263): site category lists for the agent's DNS filter; the catalog; the operator's uploads.
            Map.entry("GET /agent/v1/site-categories/{id}", "DEVICE_KEY"),
            Map.entry("GET /api/v1/site-categories", "policy.read"),
            Map.entry("GET /api/v1/site-category-lists", "release.manage"),
            Map.entry("POST /api/v1/site-category-uploads", "release.manage"),
            Map.entry("PUT /api/v1/site-category-uploads/{id}/parts/{part}", "release.manage"),
            Map.entry("POST /api/v1/site-category-uploads/{id}/completion", "release.manage"),
            Map.entry("DELETE /api/v1/site-category-lists/{category}", "release.manage"),
            // Map 6.10 (FR-AGENT-008): the agent update, for the device of the TLS key.
            Map.entry("GET /agent/v1/updates/{id}", "DEVICE_KEY"),
            Map.entry("GET /agent/v1/updates/{id}/package", "DEVICE_KEY"),
            Map.entry("POST /agent/v1/updates/{id}/result", "DEVICE_KEY"),
            // Map 6.10, 6.11 (FR-AGENT-009): agent releases of the Platform Operator.
            Map.entry("GET /api/v1/agent-releases", "release.manage"),
            Map.entry("GET /api/v1/agent-releases/{id}", "release.manage"),
            Map.entry("PUT /api/v1/agent-update-keys/{keyId}", "release.manage+V"),
            Map.entry("POST /api/v1/agent-releases", "release.manage"),
            Map.entry("PUT /api/v1/agent-releases/{id}/parts/{part}", "release.manage"),
            Map.entry("POST /api/v1/agent-releases/{id}/completion", "release.manage"),
            Map.entry("DELETE /api/v1/agent-releases/{id}", "release.manage"),
            Map.entry("POST /api/v1/agent-releases/{id}/stage", "release.manage+V"),
            Map.entry("POST /api/v1/agent-releases/{id}/stop", "release.manage"),
            Map.entry("POST /api/v1/agent-releases/{id}/repeat", "release.manage+V"),
            // Map 6.4 (D-177): the Windows installer, uploaded by the operator, downloaded by those who enroll.
            Map.entry("GET /api/v1/agent-installers", "release.manage"),
            Map.entry("POST /api/v1/agent-installers", "release.manage"),
            Map.entry("PUT /api/v1/agent-installers/{id}/parts/{part}", "release.manage"),
            Map.entry("POST /api/v1/agent-installers/{id}/completion", "release.manage"),
            Map.entry("DELETE /api/v1/agent-installers/{id}", "release.manage"),
            Map.entry("GET /api/v1/agent-installer", "device.enroll"),
            Map.entry("GET /api/v1/agent-installer/file", "device.enroll"),
            Map.entry("GET /api/v1/public/agent-installer", "OPEN"),
            Map.entry("GET /api/v1/public/agent-installer/file", "OPEN"),
            Map.entry("GET /api/v1/devices/{id}/effective-rules", "policy.read"),
            // C-6: the live status of a room's computers (the console polls it).
            Map.entry("GET /api/v1/rooms/{id}/live", "device.read")));

    private static final RecentVerification NEVER = p -> false;
    private static final RecentVerification ALWAYS = p -> true;

    @Test
    void everyControllerRouteHasExactlyOneEntryAndEveryEntryARoute() throws Exception {
        Set<String> routes = controllerRoutes();
        Set<String> entries = new TreeSet<>();
        for (RouteRule rule : allRules()) {
            entries.add(rule.method() + " " + rule.pattern());
        }
        assertThat(routes).as("routes of the controllers").isNotEmpty();
        assertThat(entries).as("permission entries").containsExactlyInAnyOrderElementsOf(routes);
    }

    @Test
    void everyEntryEqualsItsRowInTheSrs() throws Exception {
        Map<String, String> actual = new TreeMap<>();
        for (RouteRule rule : allRules()) {
            String access = switch (rule.access()) {
                case OPEN -> "OPEN";
                case SESSION -> "SESSION";
                case PERMISSION -> rule.permission();
                case ENROLLMENT -> "DEVICE_KEY";
            };
            actual.put(rule.method() + " " + rule.pattern(), access + (rule.verification() ? "+V" : "")
                    + (rule.organizationWide() ? "+W" : ""));
            if (rule.permission() != null) {
                assertThat(Permissions.ALL).as("permission of %s", rule.pattern()).contains(rule.permission());
            }
        }
        assertThat(actual).isEqualTo(SRS_ROUTES);
    }

    /** Every role against every route (AT-011, permission part): allowed exactly when SRS §5 gives the permission. */
    @Test
    void everyRoleAgainstEveryRoute() throws Exception {
        Map<String, Set<String>> roles = Map.of("platform_operator", Permissions.PLATFORM_OPERATOR,
                "owner", Permissions.of("owner"), "it_administrator", Permissions.of("it_administrator"),
                "read_only", Permissions.of("read_only"));
        for (RouteRule rule : allRules()) {
            for (Map.Entry<String, Set<String>> role : roles.entrySet()) {
                ConsolePrincipal principal = principal(role.getValue(), "platform_operator".equals(role.getKey()));
                RouteAccess.Decision decision = RouteAccess.decide(rule, principal, ALWAYS);
                if (rule.access() == RouteRule.Access.ENROLLMENT) {
                    // A console session never opens an agent route (ADR-009).
                    assertThat(decision).as("%s on %s", role.getKey(), rule.pattern())
                            .isEqualTo(RouteAccess.Decision.CREDENTIAL_REFUSED);
                    continue;
                }
                boolean expected = rule.access() != RouteRule.Access.PERMISSION
                        || role.getValue().contains(rule.permission());
                assertThat(decision == RouteAccess.Decision.ALLOW)
                        .as("%s on %s %s", role.getKey(), rule.method(), rule.pattern()).isEqualTo(expected);
                if (!expected) {
                    assertThat(decision).isEqualTo(RouteAccess.Decision.PERMISSION_MISSING);
                }
                if ("platform_operator".equals(role.getKey()) && rule.permission() != null
                        && !Permissions.PLATFORM_OPERATOR.contains(rule.permission())) {
                    assertThat(decision).as("FR-IAM-007/3").isEqualTo(RouteAccess.Decision.PERMISSION_MISSING);
                }
            }
        }
    }

    @Test
    void orderOfTheChecks() {
        RouteRule verified = RouteRule.verified("POST", "/x", "org.manage");
        RouteRule plain = RouteRule.permission("GET", "/x", "org.manage");
        RouteRule session = RouteRule.session("GET", "/me");
        RouteRule open = RouteRule.open("POST", "/in");
        ConsolePrincipal operator = principal(Permissions.PLATFORM_OPERATOR, true);
        ConsolePrincipal owner = principal(Permissions.of("owner"), false);

        assertThat(RouteAccess.decide(open, null, NEVER)).isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(session, null, NEVER)).isEqualTo(RouteAccess.Decision.SESSION_ENDED);
        assertThat(RouteAccess.decide(verified, null, NEVER)).isEqualTo(RouteAccess.Decision.SESSION_ENDED);
        assertThat(RouteAccess.decide(session, owner, NEVER)).isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(plain, owner, ALWAYS)).isEqualTo(RouteAccess.Decision.PERMISSION_MISSING);
        // Without the permission, a missing verification is not even looked at.
        assertThat(RouteAccess.decide(verified, owner, NEVER)).isEqualTo(RouteAccess.Decision.PERMISSION_MISSING);
        assertThat(RouteAccess.decide(verified, operator, NEVER))
                .isEqualTo(RouteAccess.Decision.VERIFICATION_REQUIRED);
        assertThat(RouteAccess.decide(verified, operator, ALWAYS)).isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(plain, operator, NEVER)).isEqualTo(RouteAccess.Decision.ALLOW);
    }

    /** ADR-009, D-158: the kind of sign-in is checked on every route, also after a resumed TLS session. */
    @Test
    void agentRoutesOnlyOnTheAgentNameWithoutSessionAndConsoleRoutesNeverThere() {
        RouteRule agent = RouteRule.enrollment("POST", "/agent/v1/enroll");
        RouteRule open = RouteRule.open("POST", "/api/v1/session");
        RouteRule session = RouteRule.session("GET", "/api/v1/me");
        ConsolePrincipal owner = principal(Permissions.of("owner"), false);

        // On the agent name, with or without a key: the service checks the key and records a missing one (D-160).
        assertThat(RouteAccess.decide(agent, null, true, true, NEVER)).isEqualTo(RouteAccess.Decision.ALLOW);
        assertThat(RouteAccess.decide(agent, null, false, true, NEVER)).isEqualTo(RouteAccess.Decision.ALLOW);
        // Never on the console name (also an encoded path that got past the name filter), never with a session.
        assertThat(RouteAccess.decide(agent, null, false, false, NEVER))
                .isEqualTo(RouteAccess.Decision.CREDENTIAL_REFUSED);
        assertThat(RouteAccess.decide(agent, owner, true, true, ALWAYS))
                .isEqualTo(RouteAccess.Decision.CREDENTIAL_REFUSED);
        // Console routes never with a device key or on the agent name.
        assertThat(RouteAccess.decide(open, null, true, false, NEVER)).isEqualTo(RouteAccess.Decision.SESSION_ENDED);
        assertThat(RouteAccess.decide(open, null, false, true, NEVER)).isEqualTo(RouteAccess.Decision.SESSION_ENDED);
        assertThat(RouteAccess.decide(session, owner, true, false, ALWAYS))
                .isEqualTo(RouteAccess.Decision.SESSION_ENDED);
        assertThat(RouteAccess.decide(session, owner, false, false, ALWAYS)).isEqualTo(RouteAccess.Decision.ALLOW);
    }

    @Test
    void onlyAgentPatternsAreAgentRoutes() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> RouteRule.enrollment("POST", "/api/v1/enroll"))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> RouteRule.open("POST", "/agent/v1/enroll"))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> new RouteRule("POST", "/agent/v1/x", RouteRule.Access.ENROLLMENT, null, true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void twoEntriesForOneRouteStopTheStart() {
        RouteRules a = () -> List.of(RouteRule.open("GET", "/health"));
        RouteRules b = () -> List.of(RouteRule.session("GET", "/health"));
        assertThatThrownBy(() -> RouteAccess.collect(List.of(a, b))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void malformedEntriesAreRefused() {
        assertThatThrownBy(() -> new RouteRule("GET", "/x", RouteRule.Access.PERMISSION, null, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RouteRule("GET", "/x", RouteRule.Access.SESSION, "org.manage", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RouteRule("GET", "/x", RouteRule.Access.OPEN, null, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RouteRule.open("TRACE", "/x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RouteRule.open("GET", "x")).isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * D-186: a user whose scope is limited to branches or rooms, even holding every organization permission, is
     * refused exactly on the routes for the whole organization (403 scope_insufficient); the same user with the whole
     * organization is allowed there.
     */
    @Test
    void aLimitedScopeIsRefusedExactlyOnRoutesForTheWholeOrganization() throws Exception {
        ConsolePrincipal limited = new ConsolePrincipal(new OrganizationId(UUID.randomUUID()), UUID.randomUUID(),
                "Name", UUID.randomUUID(), Permissions.of("owner"), Instant.parse("2026-12-25T10:30:00Z"), null,
                uz.classguard.platform.api.AccessScope.limited(Set.of(UUID.randomUUID()), Set.of()));
        ConsolePrincipal whole = principal(Permissions.of("owner"), false);
        int refused = 0;
        for (RouteRule rule : allRules()) {
            if (rule.access() != RouteRule.Access.PERMISSION || !Permissions.of("owner").contains(rule.permission())) {
                continue;
            }
            RouteAccess.Decision expected = rule.organizationWide() ? RouteAccess.Decision.SCOPE_INSUFFICIENT
                    : RouteAccess.Decision.ALLOW;
            assertThat(RouteAccess.decide(rule, limited, ALWAYS)).as("%s %s", rule.method(), rule.pattern())
                    .isEqualTo(expected);
            assertThat(RouteAccess.decide(rule, whole, ALWAYS)).isEqualTo(RouteAccess.Decision.ALLOW);
            refused += rule.organizationWide() ? 1 : 0;
        }
        assertThat(refused).isGreaterThan(20);
        assertThatThrownBy(() -> RouteRule.session("GET", "/x").wholeOrganization())
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ConsolePrincipal principal(Set<String> permissions, boolean operator) {
        return new ConsolePrincipal(operator ? null : new OrganizationId(UUID.randomUUID()), UUID.randomUUID(),
                "Name", UUID.randomUUID(), permissions, Instant.parse("2026-12-25T10:30:00Z"), null);
    }

    /** The entries of every module of the production code, found by scanning like Spring would. */
    static List<RouteRule> allRules() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(RouteRules.class));
        List<RouteRule> rules = new ArrayList<>();
        List<RouteRules> modules = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("uz.classguard")) {
            Class<?> type = Class.forName(definition.getBeanClassName());
            if (!production(type)) {
                continue;
            }
            Constructor<?> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            modules.add((RouteRules) constructor.newInstance());
        }
        rules.addAll(RouteAccess.collect(modules));
        return rules;
    }

    /** Method and path of every handler method of every controller of the production code. */
    static Set<String> controllerRoutes() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        Set<String> routes = new TreeSet<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("uz.classguard")) {
            Class<?> type = Class.forName(definition.getBeanClassName());
            if (!production(type)) {
                continue;
            }
            RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
            String prefix = base == null || base.path().length == 0 ? "" : base.path()[0];
            for (Method method : type.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) {
                    continue;
                }
                assertThat(mapping.method()).as("one HTTP method per handler: %s", method).hasSize(1);
                assertThat(mapping.path()).as("one path per handler: %s", method).hasSize(1);
                routes.add(mapping.method()[0].name() + " " + prefix + mapping.path()[0]);
            }
        }
        return routes;
    }

    private static boolean production(Class<?> type) {
        return !type.getProtectionDomain().getCodeSource().getLocation().getPath().contains("/test/");
    }
}
