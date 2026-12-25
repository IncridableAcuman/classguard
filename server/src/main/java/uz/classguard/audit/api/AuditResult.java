package uz.classguard.audit.api;

/** Result of an audited action (FR-AUD-001). */
public enum AuditResult {
    SUCCESS, REFUSED, FAILED;

    String code() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
