package uz.classguard.platform.api;

import java.time.Instant;
import java.util.List;

/**
 * The server's own TLS certificates (map 13.14, D-255): the console name and, when configured, the agent name. The
 * server checks their files every minute and loads a changed pair while running, without a restart; a pair that fails
 * the checks is refused and the earlier one keeps serving.
 */
public interface TlsCertificates {

    /**
     * One TLS name. {@code refused} is a code ({@code key_file_unsafe}, {@code unreadable}, {@code not_pem},
     * {@code key_mismatch}, {@code expired}, {@code not_yet_valid}, {@code name_mismatch}, {@code load_failed}) of the
     * newest refused change, or null when the files in place are the ones served.
     */
    record Status(String name, Instant validUntil, Instant loadedAt, String refused, Instant refusedAt) {
    }

    List<Status> status();

    /** Checks the files now instead of waiting for the next minute (tests and the operator). */
    void checkNow();

    /** No TLS files to watch (tests without the server's configuration). */
    TlsCertificates NONE = new TlsCertificates() {
        @Override
        public List<Status> status() {
            return List.of();
        }

        @Override
        public void checkNow() {
        }
    };
}
