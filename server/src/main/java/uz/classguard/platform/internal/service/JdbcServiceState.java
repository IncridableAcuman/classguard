package uz.classguard.platform.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.Storage;

/**
 * {@link ServiceState} from {@code app.service_setting} and {@code app.organization_feature_off} (change file 0050),
 * read in the platform context and kept for {@link #KEEP} so a request costs no query. If the database cannot be read,
 * the last known state stays (at the start: no maintenance, every feature on), and the failure is logged.
 */
@Component
public class JdbcServiceState implements ServiceState {

    static final Duration KEEP = Duration.ofSeconds(5);
    private static final Logger LOG = LoggerFactory.getLogger(JdbcServiceState.class);

    private record Copy<T>(T value, Instant readAt) {
    }

    private final Storage storage;
    private final Clock clock;
    private volatile Copy<Optional<Maintenance>> maintenance;
    private volatile Copy<Settings> settings;
    private final Map<OrganizationId, Copy<Set<String>>> features = new ConcurrentHashMap<>();

    @Autowired
    JdbcServiceState(Storage storage) {
        this(storage, Clock.systemUTC());
    }

    public JdbcServiceState(Storage storage, Clock clock) {
        this.storage = storage;
        this.clock = clock;
    }

    @Override
    public Optional<Maintenance> maintenance() {
        Copy<Optional<Maintenance>> copy = maintenance;
        Instant now = clock.instant();
        if (copy != null && copy.readAt().plus(KEEP).isAfter(now)) {
            return copy.value();
        }
        try {
            Optional<Maintenance> read = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                    "SELECT maintenance, maintenance_message, maintenance_since FROM app.service_setting")
                    .filter(r -> Boolean.TRUE.equals(r.getBoolean("maintenance")))
                    .map(r -> new Maintenance(r.getString("maintenance_message"), r.getInstant("maintenance_since"))));
            maintenance = new Copy<>(read, now);
            return read;
        } catch (RuntimeException e) {
            LOG.warn("service state not readable: {}", e.getClass().getSimpleName());
            return copy == null ? Optional.empty() : copy.value();
        }
    }

    @Override
    public Set<String> disabledFeatures(OrganizationId organization) {
        Instant now = clock.instant();
        Copy<Set<String>> copy = features.get(organization);
        if (copy != null && copy.readAt().plus(KEEP).isAfter(now)) {
            return copy.value();
        }
        try {
            Set<String> read = storage.inPlatform(Access.READ_ONLY, s -> s.query(
                    "SELECT feature FROM app.organization_feature_off WHERE organization_id = ?", organization)
                    .stream().map(r -> r.getString("feature")).collect(Collectors.toUnmodifiableSet()));
            if (features.size() > 10_000) {
                features.clear();
            }
            features.put(organization, new Copy<>(read, now));
            return read;
        } catch (RuntimeException e) {
            LOG.warn("features not readable: {}", e.getClass().getSimpleName());
            return copy == null ? Set.of() : copy.value();
        }
    }

    @Override
    public Settings settings() {
        Copy<Settings> copy = settings;
        Instant now = clock.instant();
        if (copy != null && copy.readAt().plus(KEEP).isAfter(now)) {
            return copy.value();
        }
        try {
            Settings read = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne("SELECT support_name, support_email,"
                    + " support_phone, support_link, announcement_message, announcement_level, announcement_until,"
                    + " default_language, revision, changed_at, changed_by_name FROM app.service_setting")
                    .map(r -> new Settings(
                            new Support(r.getString("support_name"), r.getString("support_email"),
                                    r.getString("support_phone"), r.getString("support_link")),
                            Optional.ofNullable(r.getString("announcement_message")).map(m -> new Announcement(m,
                                    r.getString("announcement_level"), r.getInstant("announcement_until"))),
                            r.getString("default_language"), r.getLong("revision"), r.getInstant("changed_at"),
                            r.getString("changed_by_name")))
                    .orElse(Settings.DEFAULT));
            settings = new Copy<>(read, now);
            return read;
        } catch (RuntimeException e) {
            LOG.warn("service settings not readable: {}", e.getClass().getSimpleName());
            return copy == null ? Settings.DEFAULT : copy.value();
        }
    }

    @Override
    public void refresh() {
        settings = null;
        maintenance = null;
        features.clear();
    }
}
