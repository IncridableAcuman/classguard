package uz.classguard.platform.internal.web;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import uz.classguard.platform.api.RequestLimits;

/**
 * {@link RequestLimits} in memory: per limit 24 hourly counters in a ring; a counter of an hour that has passed is
 * cleared before it is used again.
 */
@Component
class InMemoryRequestLimits implements RequestLimits {

    private static final int HOURS = 24;

    private final Clock clock;
    private final Map<Limit, long[]> counts = new EnumMap<>(Limit.class);
    private final Map<Limit, long[]> hourOf = new EnumMap<>(Limit.class);

    @Autowired
    InMemoryRequestLimits() {
        this(Clock.systemUTC());
    }

    InMemoryRequestLimits(Clock clock) {
        this.clock = clock;
        for (Limit l : Limit.values()) {
            counts.put(l, new long[HOURS]);
            long[] hours = new long[HOURS];
            java.util.Arrays.fill(hours, -1);
            hourOf.put(l, hours);
        }
    }

    @Override
    public synchronized void refused(Limit limit) {
        if (limit == null) {
            return;
        }
        long hour = hour();
        int slot = (int) (hour % HOURS);
        long[] c = counts.get(limit);
        long[] h = hourOf.get(limit);
        if (h[slot] != hour) {
            h[slot] = hour;
            c[slot] = 0;
        }
        c[slot]++;
    }

    @Override
    public synchronized List<Status> status() {
        long now = hour();
        List<Status> out = new ArrayList<>();
        for (Limit l : Limit.values()) {
            long[] c = counts.get(l);
            long[] h = hourOf.get(l);
            long thisHour = 0;
            long lastDay = 0;
            for (int i = 0; i < HOURS; i++) {
                long age = now - h[i];
                if (h[i] < 0 || age < 0 || age >= HOURS) {
                    continue;
                }
                lastDay += c[i];
                if (age == 0) {
                    thisHour += c[i];
                }
            }
            out.add(new Status(l, thisHour, lastDay));
        }
        return out;
    }

    private long hour() {
        return clock.millis() / Duration.ofHours(1).toMillis();
    }
}
