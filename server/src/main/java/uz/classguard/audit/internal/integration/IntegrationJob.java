package uz.classguard.audit.internal.integration;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;

/**
 * The job {@code integration_dispatch} (D-228, D-229): every minute, for each active organization, queues and sends
 * webhook deliveries and sends the SIEM export. One server claims it at a time; a paused job is not claimed.
 */
public final class IntegrationJob implements AutoCloseable {

    static final String JOB = "integration_dispatch";
    static final Duration EVERY = Duration.ofMinutes(1);
    static final Duration LOCK = Duration.ofMinutes(10);
    private static final Logger LOG = LoggerFactory.getLogger(IntegrationJob.class);

    private final Storage storage;
    private final Webhooks webhooks;
    private final SiemExport siem;
    private final String instance = "server-" + UUID.randomUUID();
    private final ScheduledExecutorService runner;

    IntegrationJob(Storage storage, Webhooks webhooks, SiemExport siem, boolean ownThread) {
        this.storage = storage;
        this.webhooks = webhooks;
        this.siem = siem;
        this.runner = ownThread ? Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "classguard-integrations");
            thread.setDaemon(true);
            return thread;
        }) : null;
        if (runner != null) {
            runner.scheduleWithFixedDelay(this::runSafely, EVERY.toSeconds(), EVERY.toSeconds(), TimeUnit.SECONDS);
        }
    }

    private void runSafely() {
        try {
            runJob();
        } catch (RuntimeException e) {
            LOG.warn("integration dispatch failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Runs the job once if it is due, not paused and not locked by another server; returns whether it ran. */
    public boolean runJob() {
        boolean claimed = storage.inPlatform(Access.READ_WRITE, s -> s.update("UPDATE app.job SET locked_until ="
                + " now() + ?::interval, locked_by = ?, last_started_at = now() WHERE name = ? AND next_start_at <="
                + " now() AND paused_at IS NULL AND (locked_until IS NULL OR locked_until < now())",
                LOCK.toSeconds() + " seconds", instance, JOB) == 1);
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
                failed |= !dispatch(new OrganizationId(r.getUuid("organization_id")));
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

    /** Webhooks and SIEM of one organization; a failing part does not stop the other. Returns false on a failure. */
    boolean dispatch(OrganizationId organization) {
        boolean ok = true;
        try {
            webhooks.queue(organization);
            webhooks.send(organization);
        } catch (RuntimeException e) {
            ok = false;
            LOG.warn("webhooks of an organization failed: {}", e.getClass().getSimpleName());
        }
        try {
            siem.send(organization);
        } catch (RuntimeException e) {
            ok = false;
            LOG.warn("siem export of an organization failed: {}", e.getClass().getSimpleName());
        }
        return ok;
    }

    @Override
    public void close() {
        if (runner != null) {
            runner.shutdownNow();
        }
    }
}
