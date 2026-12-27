package uz.classguard.platform.api;

import java.time.Instant;
import java.util.UUID;

/**
 * The organization's own e-mail (map 12.7, D-225) for other modules: scheduled reports send their CSV with it (map
 * 15.8, D-235). Implemented by the module that keeps the e-mail settings and the queue; delivery, retries and the
 * history are the same as for alert e-mails.
 */
public interface OrganizationMail {

    /** Whether the organization in the session's context has e-mail set up and turned on. */
    boolean available(StorageSession session);

    /**
     * Queues one e-mail in the caller's transaction (organization context) with the CSV of the stored report run
     * {@code reportRunId} attached when it is sent.
     */
    void queueReport(StorageSession session, OrganizationId organization, String recipient, String subject,
            String body, UUID reportRunId, Instant now);

    /** No e-mail: nothing is ever available or queued (tests, code without the e-mail module). */
    OrganizationMail NONE = new OrganizationMail() {
        @Override
        public boolean available(StorageSession session) {
            return false;
        }

        @Override
        public void queueReport(StorageSession session, OrganizationId organization, String recipient,
                String subject, String body, UUID reportRunId, Instant now) {
            throw new IllegalStateException("e-mail: not available");
        }
    };
}
