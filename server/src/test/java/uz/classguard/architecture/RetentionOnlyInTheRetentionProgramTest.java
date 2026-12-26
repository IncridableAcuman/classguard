package uz.classguard.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Deletion of expired data runs only in the separate retention program with its own account (DATABASE_ARCHITECTURE §3,
 * FR-ORG-005): "the server never runs it". The deletion classes live in {@code ..internal.retention} packages of their
 * modules; no other class of the server may use them, and they are never Spring components, so the running server can
 * neither call nor start them. The database enforces the same: the application account has no DELETE right on the
 * tables they clean ({@code At107RightsListTest}).
 */
class RetentionOnlyInTheRetentionProgramTest {

    private static final JavaClasses SERVER = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    @Test
    void theRetentionClassesExistInTheServerClasses() {
        assertThat(SERVER.contain("uz.classguard.enrollment.internal.retention.EnrollmentTokenRetention")).isTrue();
        assertThat(SERVER.contain("uz.classguard.identity.internal.retention.SignInFailureRetention")).isTrue();
        assertThat(SERVER.contain("uz.classguard.audit.internal.retention.AuditRetention")).isTrue();
        assertThat(SERVER.contain("uz.classguard.retention.RetentionProgram")).isFalse();
    }

    @Test
    void noServerClassOutsideRetentionUsesARetentionClass() {
        noClasses().that().resideOutsideOfPackage("..internal.retention..")
                .should().dependOnClassesThat().resideInAPackage("..internal.retention..")
                .because("only the retention program deletes expired data (DATABASE_ARCHITECTURE §3, FR-ORG-005)")
                .check(SERVER);
    }

    @Test
    void retentionClassesAreNeverSpringBeans() {
        classes().that().resideInAPackage("..internal.retention..")
                .should().notBeAnnotatedWith("org.springframework.stereotype.Component")
                .andShould().notBeAnnotatedWith("org.springframework.stereotype.Service")
                .andShould().notBeAnnotatedWith("org.springframework.context.annotation.Configuration")
                .andShould().notBeMetaAnnotatedWith("org.springframework.stereotype.Component")
                .because("the running server must not be able to start a retention run")
                .check(SERVER);
    }
}
