package uz.classguard.identity.internal.notice;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.OrganizationMail;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.ServerText;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/**
 * E-mail of security notices (D-244, map 1.17). A notice of a security kind is written as pending
 * ({@link SecurityNotices#add}); the job {@code security_notice_mail} (every minute, one server at a time through the
 * lock in {@code app.job}) queues one e-mail per pending notice to the address of its user through the organization's
 * own e-mail, in the organization's language, and marks it queued. While the organization's e-mail is off or not set
 * up, pending notices are marked skipped: they are never e-mailed later. Notices of suspended accounts are skipped;
 * a suspended organization is passed over until it is active again.
 * The e-mail holds the sentence of the notice and nothing secret: no code, token or link. Delivery and retries are
 * those of the organization's e-mail.
 */
public final class SecurityNoticeMail implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(SecurityNoticeMail.class);
    static final String JOB = "security_notice_mail";
    static final Duration EVERY = Duration.ofMinutes(1);
    static final Duration LOCK = Duration.ofMinutes(5);
    static final int BATCH = 200;

    private final Storage storage;
    private final OrganizationMail mail;
    private final String instance = "server-" + UUID.randomUUID();
    private final ScheduledExecutorService runner;

    /** The job on its own thread every minute. */
    public static SecurityNoticeMail started(Storage storage, OrganizationMail mail) {
        SecurityNoticeMail job = new SecurityNoticeMail(storage, mail, true);
        job.runner.scheduleWithFixedDelay(job::runSafely, EVERY.toSeconds(), EVERY.toSeconds(), TimeUnit.SECONDS);
        return job;
    }

    /** The job only when {@link #runJob()} is called (tests). */
    public SecurityNoticeMail(Storage storage, OrganizationMail mail) {
        this(storage, mail, false);
    }

    private SecurityNoticeMail(Storage storage, OrganizationMail mail, boolean ownThread) {
        this.storage = storage;
        this.mail = mail == null ? OrganizationMail.NONE : mail;
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-security-mail");
            thread.setDaemon(true);
            return thread;
        }) : null;
    }

    @Override
    public void close() {
        if (runner != null) {
            runner.shutdownNow();
        }
    }

    private void runSafely() {
        try {
            runJob();
        } catch (RuntimeException e) {
            LOG.warn("security notice e-mail failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Runs the job once if it is due and not locked by another server; returns whether it ran. */
    public boolean runJob() {
        boolean claimed = storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until ="
                + " now() + ?::interval, locked_by = ?, last_started_at = now() WHERE name = ? AND next_start_at <="
                + " now() AND (locked_until IS NULL OR locked_until < now())", LOCK.toSeconds() + " seconds",
                instance, JOB) == 1);
        if (!claimed) {
            return false;
        }
        boolean failed = false;
        UUID after = null;
        while (true) {
            UUID from = after;
            List<Row> page = storage.inPlatform(Access.READ_ONLY,
                    s -> s.query("SELECT organization_id, state FROM lookup.organization_list(?, ?)", from, 200));
            for (Row r : page) {
                if (!"active".equals(r.getString("state"))) {
                    continue;
                }
                OrganizationId organization = new OrganizationId(r.getUuid("organization_id"));
                try {
                    send(organization);
                } catch (RuntimeException e) {
                    failed = true;
                    LOG.warn("security notice e-mail of an organization failed: {}", e.getClass().getSimpleName());
                }
            }
            if (page.size() < 200) {
                break;
            }
            after = page.get(page.size() - 1).getUuid("organization_id");
        }
        String result = failed ? "failed" : "success";
        storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until = NULL, locked_by = NULL,"
                + " last_finished_at = now(), last_result = ?, next_start_at = now() + ?::interval WHERE name = ?"
                + " AND locked_by = ?", result, EVERY.toSeconds() + " seconds", JOB, instance));
        return true;
    }

    /** Queues or skips the pending notices of one organization; answers how many e-mails were queued. */
    public int send(OrganizationId organization) {
        return storage.inOrganization(organization, Access.READ_WRITE, s -> {
            if (!mail.available(s)) {
                s.update("UPDATE app.user_notice SET email_state = 'skipped' WHERE email_state = 'pending'");
                return 0;
            }
            String language = ServerText.language(s, organization);
            List<Row> pending = s.query("SELECT n.id, n.kind, n.details::text AS details, n.created_at, u.email,"
                    + " u.state FROM app.user_notice n JOIN app.user_account u ON u.id = n.user_id"
                    + " WHERE n.email_state = 'pending' ORDER BY n.created_at, n.id LIMIT " + BATCH);
            List<UUID> queued = new ArrayList<>();
            List<UUID> skipped = new ArrayList<>();
            for (Row n : pending) {
                if (!"active".equals(n.getString("state"))) {
                    skipped.add(n.getUuid("id"));
                    continue;
                }
                Map<String, Object> details = SecurityNotices.parse(n.getString("details"));
                String sentence = sentence(language, n.getString("kind"), details);
                String body = sentence + "\n\n" + ServerText.of(language, "If this was not you, sign in to the"
                        + " ClassGuard console and change your password, or tell an owner of your organization.")
                        + "\n\n" + ServerText.of(language, "You get this e-mail because ClassGuard sends the security"
                        + " notices of your account to your address. The same notice is in the console (the bell at"
                        + " the top).") + "\n";
                mail.queueMessage(s, organization, "security_notice", n.getString("email"),
                        ServerText.of(language, "ClassGuard: security notice"), body, n.getInstant("created_at"));
                queued.add(n.getUuid("id"));
            }
            mark(s, queued, "queued");
            mark(s, skipped, "skipped");
            return queued.size();
        });
    }

    private static void mark(StorageSession s, List<UUID> ids, String state) {
        for (UUID id : ids) {
            s.update("UPDATE app.user_notice SET email_state = ? WHERE id = ?", state, id);
        }
    }

    /** The sentence of a notice, as the console writes it (NoticeBell). */
    static String sentence(String language, String kind, Map<String, Object> details) {
        String email = text(details.get("email"));
        String browser = text(details.get("browser"));
        String network = text(details.get("network"));
        String by = text(details.get("by"));
        Map<String, Object> values = Map.of("email", email == null ? "" : email,
                "browser", browser == null ? "" : browser, "network", network == null ? "?" : network,
                "by", by == null ? "" : by);
        return switch (kind) {
            case SecurityNotices.UNUSUAL_SIGN_IN -> {
                if (email != null && browser != null) {
                    yield ServerText.of(language, "Unusual sign-in of {email} from a new browser ({browser}) and a new"
                            + " network ({network}).", values);
                }
                if (email != null) {
                    yield ServerText.of(language, "Unusual sign-in of {email} from a new browser and a new network"
                            + " ({network}).", values);
                }
                yield ServerText.of(language, "Unusual sign-in from a new browser and a new network ({network}).",
                        values);
            }
            case SecurityNotices.PASSWORD_CHANGED -> "password_reset".equals(by)
                    ? ServerText.of(language, "Your password was reset.")
                    : ServerText.of(language, "Your password was changed.");
            case SecurityNotices.FACTOR_RESET -> by != null && !by.isEmpty()
                    ? ServerText.of(language, "Your second factor was reset by {by}. You set up a new one at"
                            + " sign-in.", values)
                    : ServerText.of(language, "Your second factor was reset. You set up a new one at sign-in.");
            case SecurityNotices.RECOVERY_CODE_USED -> {
                String left = text(details.get("recovery_codes_left"));
                yield left == null ? ServerText.of(language, "A recovery code was used to sign in.")
                        : ServerText.of(language, "A recovery code was used to sign in. {count} codes are left.",
                                Map.of("count", parseCount(left)));
            }
            case SecurityNotices.SESSIONS_ENDED -> by != null && !by.isEmpty()
                    ? ServerText.of(language, "All your sessions were ended by {by}.", values)
                    : ServerText.of(language, "All your sessions were ended.");
            case SecurityNotices.RESET_WAITING -> {
                Map<String, Object> v = Map.of("email", email == null ? "" : email, "by", by == null ? "" : by,
                        "time", text(details.get("effective_at")) == null ? "?" : text(details.get("effective_at")));
                yield "factor".equals(text(details.get("kind")))
                        ? ServerText.of(language, "{by} reset the second factor of {email} soon after its password. The"
                                + " reset takes effect at {time} (UTC) unless the user or an owner stops it in the"
                                + " console.", v)
                        : ServerText.of(language, "{by} reset the password of {email} soon after its second factor."
                                + " The reset takes effect at {time} (UTC) unless the user or an owner stops it in the"
                                + " console.", v);
            }
            case SecurityNotices.RESET_STOPPED -> ServerText.of(language, "{by} stopped the waiting reset of {email}.",
                    Map.of("email", email == null ? "" : email, "by", by == null ? "" : by));
            case SecurityNotices.ACCESS_RECOVERY_STARTED -> ServerText.of(language, "The Platform Operator started an"
                    + " access recovery for the owner {email} (lost: {lost}). Reason: {reason}. Contact used: {contact}."
                    + " It can be completed from {time} (UTC); any owner can stop it in the console.", Map.of(
                            "email", email == null ? "" : email, "lost", or(details.get("lost")),
                            "reason", or(details.get("reason")), "contact", or(details.get("contact")),
                            "time", or(details.get("earliest_completion"))));
            case SecurityNotices.ACCESS_RECOVERY_STOPPED -> ServerText.of(language,
                    "{by} stopped the access recovery of {email}.",
                    Map.of("email", email == null ? "" : email, "by", by == null ? "" : by));
            case SecurityNotices.ACCESS_RECOVERY_COMPLETED -> ServerText.of(language,
                    "The access recovery of {email} was completed (lost: {lost}).",
                    Map.of("email", email == null ? "" : email, "lost", or(details.get("lost"))));
            default -> ServerText.of(language, "There is a new security notice in the ClassGuard console.");
        };
    }

    private static String or(Object value) {
        return value == null ? "?" : value.toString();
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static Object parseCount(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return value;
        }
    }
}
