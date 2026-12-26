package uz.classguard.device.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.api.Storage;

/** Technical metrics and health of devices (map section 10, D-205 to D-208). */
@Configuration(proxyBeanMethods = false)
class MonitoringConfiguration {

    @Bean
    DeviceMetrics deviceMetrics(Storage storage, uz.classguard.device.api.AgentIdentity identity) {
        return new DeviceMetrics(storage, identity);
    }

    /** Device numbers for the dashboard (map section 14). */
    @Bean
    uz.classguard.device.api.FleetStatistics fleetStatistics() {
        return new DeviceFleetStatistics();
    }
}
