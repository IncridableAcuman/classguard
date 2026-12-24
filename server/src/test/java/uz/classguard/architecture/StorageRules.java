package uz.classguard.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.lang.ArchRule;
import java.util.List;

/**
 * Rules of M1 part 3 (P3-12, R3-1 to R3-3, K-13, K-23): database access only through B-STORE; API packages
 * expose no implementation types; no migration tool, test container or Docker client in the server.
 */
final class StorageRules {

    static final String[] DATABASE_TYPES = {"java.sql..", "javax.sql..", "com.zaxxer.hikari..", "org.postgresql..",
        "org.springframework.jdbc..", "org.springframework.transaction..", "org.springframework.dao.."};

    private StorageRules() {
    }

    static List<ArchRule> rulesFor(String base) {
        return List.of(
                noClasses().that().resideInAPackage(base + "..")
                        .and().resideOutsideOfPackage(base + ".platform.internal.storage..")
                        .should().dependOnClassesThat().resideInAnyPackage(DATABASE_TYPES)
                        .allowEmptyShould(true)
                        .because("only the storage package of platform uses JDBC, the pool, the driver and"
                                + " Spring's transactions (B-STORE, P3-12)"),
                noClasses().that().resideInAPackage(base + ".*.api..")
                        .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "java.sql..",
                                "javax.sql..", "com.zaxxer.hikari..", "org.postgresql..", base + "..internal..")
                        .allowEmptyShould(true)
                        .because("API packages expose only own and JDK types (D-108, R3-3)"),
                noClasses().that().resideInAPackage(base + "..")
                        .should().dependOnClassesThat().resideInAnyPackage("org.testcontainers..",
                                "com.github.dockerjava..", "liquibase..", "org.flywaydb..")
                        .allowEmptyShould(true)
                        .because("the server uses no Docker, no test container and no migration tool (P3-15, K-13)"),
                noClasses().that().resideInAnyPackage(base + ".identity..", base + ".organization..",
                                base + ".audit..")
                        .should().dependOnClassesThat().resideInAPackage(base + ".platform.internal..")
                        .allowEmptyShould(true)
                        .because("business modules use only platform.api (D-108)"));
    }
}
