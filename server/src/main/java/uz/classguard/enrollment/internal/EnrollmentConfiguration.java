package uz.classguard.enrollment.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.device.api.RoomReach;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.SlidingWindowLimit;
import uz.classguard.platform.api.Storage;

@Configuration(proxyBeanMethods = false)
class EnrollmentConfiguration {

    /** At most 100,000 networks are held by the enrollment limit (D-159); beyond that new ones are refused. */
    static final int MAX_NETWORKS = 100_000;

    @Bean
    EnrollmentTokens enrollmentTokens(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new EnrollmentTokens(storage, audit, storageState, Clock.systemUTC());
    }

    /** Address-limited attempts, written once a second; closed (and the rest written) when the server stops. */
    @Bean(destroyMethod = "close")
    LimitedAttempts limitedEnrollmentAttempts(Storage storage, AuditLog audit) {
        return LimitedAttempts.started(storage, audit);
    }

    @Bean
    RoomEnrollmentCodes roomEnrollmentCodes(Storage storage, AuditLog audit, AuditStorageState storageState,
            RoomReach rooms) {
        return new RoomEnrollmentCodes(storage, audit, storageState, rooms, Clock.systemUTC());
    }

    @Bean
    EnrollmentRedemption enrollmentRedemption(Storage storage, AuditLog audit, AuditStorageState storageState,
            DeviceRegistration devices, RoomReach rooms, LimitedAttempts limitedEnrollmentAttempts) {
        return new EnrollmentRedemption(storage, audit, storageState, devices, rooms, new SlidingWindowLimit(
                EnrollmentRedemption.FAILURES, EnrollmentRedemption.FAILURE_WINDOW, MAX_NETWORKS, Clock.systemUTC()),
                Clock.systemUTC(), limitedEnrollmentAttempts);
    }
}
