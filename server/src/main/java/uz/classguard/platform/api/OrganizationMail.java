package uz.classguard.platform.api;

import java.time.Instant;
import java.util.UUID;

/**
 * The organization's own e-mail (map 12.7, D-225) for other modules: scheduled reports send their CSV with it (map
 * 15.8, D-237); security notices (D-240) and e-mail verification codes (D-241) are sent with it. Implemented by the
 * module that keeps the e-mail settings and the queue; delivery, retries and the history are the same as for alert
 * e-mails.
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

    /**
     * Queues one plain e-mail in the caller's transaction (organization context). {@code reason} is
     * {@code security_notice} (D-240) or {@code email_verification} (D-241); the subject is cut to 200 and the body to
     * 8000 characters.
     */
    void queueMessage(StorageSession session, OrganizationId organization, String reason, String recipient,
            String subject, String body, Instant now);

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

        @Override
        public void queueMessage(StorageSession session, OrganizationId organization, String reason, String recipient,
                String subject, String body, Instant now) {
            throw new IllegalStateException("e-mail: not available");
        }
    };
}
