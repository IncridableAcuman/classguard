package uz.classguard.audit.internal;

import uz.classguard.audit.api.AuditLog;

/**
 * The audit log for the separate programs of the same build (retention, D-94 pattern), which have no Spring context.
 * No module of the server uses this class: modules get the log as a bean.
 */
public final class AuditLogs {

    private AuditLogs() {
    }

    public static AuditLog jdbc() {
        return new JdbcAuditLog();
    }
}
