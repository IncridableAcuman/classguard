package uz.classguard.audit.api;

/** Who did an audited action (FR-AUD-001). */
public enum ActorKind {
    OPERATOR, USER, DEVICE, SYSTEM;

    String code() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
