package uz.classguard.audit.internal;

import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.OrganizationMail;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.ServiceState;
import uz.classguard.platform.api.Storage;

/** Reports (map section 15): the audit reports, and the catalog that collects every module's reports. */
@Configuration(proxyBeanMethods = false)
class ReportsConfiguration {

    @Bean
    ReportSource userActivityReport(Storage storage, AuditReading reading) {
        return new AuditReports.UserActivity(storage, reading);
    }

    @Bean
    ReportSource securityReport(Storage storage, AuditReading reading) {
        return new AuditReports.Security(storage, reading);
    }

    @Bean(destroyMethod = "close")
    Reports reports(Storage storage, AuditLog audit, AuditStorageState storageState, List<ReportSource> sources,
            org.springframework.beans.factory.ObjectProvider<OrganizationMail> mail, ServiceState services) {
        return Reports.started(storage, audit, storageState, sources, mail.getIfAvailable(() -> OrganizationMail.NONE),
                services, Clock.systemUTC());
    }
}
