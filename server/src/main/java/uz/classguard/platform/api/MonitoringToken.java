package uz.classguard.platform.api;

/**
 * The token of the monitoring system (map 19.8, D-230) for {@code GET /metrics}, read once at the start from the
 * secret file {@code classguard.monitoring.token-file} (at least 32 characters). Only its SHA-256 is kept; a presented
 * value is compared in constant time. Without the setting the metrics route does not exist.
 */
public interface MonitoringToken {

    boolean configured();

    /** Whether the presented value is the token; always false when none is configured. */
    boolean matches(String presented);

    /** No monitoring token: {@code GET /metrics} answers 404. */
    MonitoringToken NONE = new MonitoringToken() {
        @Override
        public boolean configured() {
            return false;
        }

        @Override
        public boolean matches(String presented) {
            return false;
        }
    };
}
