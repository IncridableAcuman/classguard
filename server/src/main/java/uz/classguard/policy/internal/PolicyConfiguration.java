package uz.classguard.policy.internal;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.GroupReach;
import uz.classguard.platform.api.AuditStorageState;
import uz.classguard.platform.api.Storage;

@Configuration(proxyBeanMethods = false)
class PolicyConfiguration {

    /** Results of a policy on its devices (FR-POL-004, D-240). */
    @Bean
    PolicyResults policyResults(Storage storage) {
        return new PolicyResults(storage);
    }

    @Bean
    Policies policies(Storage storage, AuditLog audit, AuditStorageState storageState, GroupReach groups) {
        return new Policies(storage, audit, storageState, groups, Clock.systemUTC());
    }

    /** Signed effective rules of the devices (classroom track C-4). */
    @Bean
    EffectiveRules effectiveRules(Storage storage, uz.classguard.device.api.RoomReach rooms, GroupReach groups,
            uz.classguard.device.api.AgentIdentity agents, uz.classguard.platform.api.RulesSigningKey key,
            SiteCategories categories) {
        return new EffectiveRules(storage, rooms, groups, agents, key, Clock.systemUTC(), categories::cached);
    }

    /** Site categories from open lists (map 8.6, D-263); the lists are read every minute for the signed rules. */
    @Bean(destroyMethod = "close")
    SiteCategories siteCategories(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.AgentIdentity agents) {
        SiteCategories categories = new SiteCategories(storage, audit, storageState, agents, Clock.systemUTC());
        categories.refreshEvery(java.time.Duration.ofMinutes(1));
        return categories;
    }

    /** Website rule sets of the organization, branches, groups and devices (map section 7, D-196 to D-199). */
    @Bean
    RuleLevels ruleLevels(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.RoomReach rooms, GroupReach groups) {
        return new RuleLevels(storage, audit, storageState, rooms, groups, Clock.systemUTC());
    }

    /** Lesson timetables (classroom track C-3, D-168). */
    @Bean
    Timetables timetables(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.RoomReach rooms) {
        return new Timetables(storage, audit, storageState, rooms, Clock.systemUTC());
    }

    /** Website rules (classroom track C-2, D-165). */
    @Bean
    SiteRules siteRules(Storage storage, AuditLog audit, AuditStorageState storageState,
            uz.classguard.device.api.RoomReach rooms) {
        return new SiteRules(storage, audit, storageState, rooms, Clock.systemUTC());
    }

    /** DNS filtering and its block counts (map 8.13 to 8.15, D-261, D-262). */
    @Bean
    WebBlocks webBlocks(Storage storage, uz.classguard.device.api.AgentIdentity agents, AuditLog audit,
            AuditStorageState storageState) {
        return new WebBlocks(storage, agents, audit, storageState, Clock.systemUTC());
    }

    /** Smart Bell of the AI Smart Classroom (D-275). */
    @Bean
    SmartBell smartBell(Storage storage, AuditLog audit, AuditStorageState storageState) {
        return new SmartBell(storage, audit, storageState, Clock.systemUTC());
    }

    /** The policy side of the group routes (FR-DEV-007): device defines the interface, policy implements it. */
    @Bean
    uz.classguard.device.api.GroupPolicies groupPolicies(AuditLog audit) {
        return new PolicyGroupLinks(audit);
    }

    /** Reports of the policy module (map 15.5, 15.7). */
    @Bean
    uz.classguard.platform.api.ReportSource complianceReport(EffectiveRules effective) {
        return new PolicyReports.Compliance(effective);
    }

    @Bean
    uz.classguard.platform.api.ReportSource webFilteringReport(SiteRules rules, EffectiveRules effective,
            WebBlocks blocks) {
        return new PolicyReports.WebFiltering(rules, effective, blocks);
    }
}
