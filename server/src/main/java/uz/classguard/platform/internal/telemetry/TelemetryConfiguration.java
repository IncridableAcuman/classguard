package uz.classguard.platform.internal.telemetry;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.api.Storage;

/** The telemetry of refused requests (NFR-OBS-004, D-135). */
@Configuration(proxyBeanMethods = false)
class TelemetryConfiguration {

    @Bean(destroyMethod = "close")
    HourlyRefusals hourlyRefusals(Storage storage) {
        return HourlyRefusals.started(storage, Clock.systemUTC());
    }
}
