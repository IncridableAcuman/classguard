package uz.classguard.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Part 4 (D-94, C-14 a): the migration program is its own source set. It uses only the JDK, Liquibase and two
 * classes of the server that have no dependency beyond the JDK (secret file rules, expected structure version).
 * The server never uses the migration program.
 */
class MigrationArchitectureTest {

    private static final String MIGRATION_OUTPUT = "/classes/java/migration/";

    /** Classes of the separate insecure-test build (SECURITY_ARCHITECTURE §2.2); never part of the normal program. */
    static final String INSECURE_TEST_OUTPUT = "/classes/java/insecureTest/";

    /** Classes of the retention program (own source set and jar). */
    static final String RETENTION_OUTPUT = "/classes/java/retention/";

    /** Classes of the part maintenance program (own source set and jar, part 10). */
    static final String PARTITION_OUTPUT = "/classes/java/partition/";

    /** Classes of the operator setup command (own source set and jar, D-246). */
    static final String OPERATOR_SETUP_OUTPUT = "/classes/java/operatorSetup/";

    /** Classes of the migration command of the insecure-test build. */
    static final String INSECURE_TEST_MIGRATE_OUTPUT = "/classes/java/insecureTestMigrate/";

    /**
     * Import option for the server rules: everything except the classes of the migration program and of the
     * insecure-test build.
     */
    static final ImportOption SERVER_ONLY = location -> !location.contains(MIGRATION_OUTPUT)
            && !location.contains(INSECURE_TEST_OUTPUT) && !location.contains(RETENTION_OUTPUT)
            && !location.contains(INSECURE_TEST_MIGRATE_OUTPUT) && !location.contains(PARTITION_OUTPUT)
            && !location.contains(OPERATOR_SETUP_OUTPUT);


    private static final JavaClasses MIGRATION = new ClassFileImporter()
            .withImportOption(location -> location.contains(MIGRATION_OUTPUT))
            .importPackages("uz.classguard");

    private static final JavaClasses SERVER = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(SERVER_ONLY)
            .importPackages("uz.classguard");

    @Test
    void migrationClassesAreFoundInTheirOwnSourceSet() {
        assertThat(MIGRATION.contain("uz.classguard.migration.MigrationProgram")).isTrue();
        assertThat(SERVER.contain("uz.classguard.migration.MigrationProgram")).isFalse();
    }

    @Test
    void migrationProgramUsesOnlyTheJdkLiquibaseAndTheTwoSharedClasses() {
        classes().that().resideInAPackage("uz.classguard.migration..")
                .should().onlyDependOnClassesThat(com.tngtech.archunit.base.DescribedPredicate.describe(
                        "JDK, Liquibase, the migration program, the secret file rules or the structure version",
                        target -> target.getPackageName().startsWith("java")
                                || target.getPackageName().startsWith("liquibase")
                                || target.getPackageName().startsWith("uz.classguard.migration")
                                || target.getPackageName().equals("uz.classguard.platform.internal.secret")
                                || target.getName().equals("uz.classguard.platform.internal.storage.StructureVersion")
                                || target.getName().equals("uz.classguard.platform.internal.storage.TestMark")
                                || target.isPrimitive() || target.isArray()))
                .because("the migration program has no Spring, no web server and no test library (D-94)")
                .check(MIGRATION);
    }

    @Test
    void serverNeverUsesTheMigrationProgramOrLiquibase() {
        noClasses().that().resideInAPackage("uz.classguard..")
                .should().dependOnClassesThat().resideInAnyPackage("uz.classguard.migration..", "liquibase..")
                .because("the server never migrates (D-94, K-13)")
                .check(SERVER);
    }

    @Test
    void sharedClassesUseOnlyTheJdk() {
        classes().that().resideInAPackage("uz.classguard.platform.internal.secret..")
                .or().haveFullyQualifiedName("uz.classguard.platform.internal.storage.StructureVersion")
                .or().haveFullyQualifiedName("uz.classguard.platform.internal.storage.TestMark")
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..",
                        "uz.classguard.platform.internal.secret..", "uz.classguard.platform.internal.storage..")
                .because("the migration program packages them without Spring (build.gradle.kts sharedWithMigration)")
                .check(SERVER);
    }
}
