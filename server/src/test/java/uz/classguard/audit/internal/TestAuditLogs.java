package uz.classguard.audit.internal;

import uz.classguard.audit.api.AuditLog;

/** The real audit log for tests of other modules, which cannot see the inner class. */
public final class TestAuditLogs {

    private TestAuditLogs() {
    }

    public static AuditLog real() {
        return new JdbcAuditLog();
    }
}
