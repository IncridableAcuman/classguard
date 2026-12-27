package uz.classguard.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Operator accounts are made only by the operator setup command (D-246, FR-IAM-008/2: no network route). The classes
 * live in {@code identity.internal.setup}; no other class of the server uses them and they are never Spring
 * components, so the running server can neither call nor offer them. The database enforces the same: the application
 * account has no INSERT right on {@code app.operator_account} ({@code At107RightsListTest}).
 */
class OperatorSetupOnlyInTheCommandTest {

    private static final JavaClasses SERVER = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    @Test
    void theSetupClassIsInTheServerClassesButTheCommandIsNot() {
        assertThat(SERVER.contain("uz.classguard.identity.internal.setup.OperatorSetup")).isTrue();
        assertThat(SERVER.contain("uz.classguard.operatorsetup.OperatorSetupProgram")).isFalse();
    }

    @Test
    void noServerClassOutsideSetupUsesASetupClass() {
        noClasses().that().resideOutsideOfPackage("uz.classguard.identity.internal.setup..")
                .should().dependOnClassesThat().resideInAPackage("uz.classguard.identity.internal.setup..")
                .because("only the operator setup command makes operator accounts (D-246)")
                .check(SERVER);
    }

    @Test
    void setupClassesAreNeverSpringBeans() {
        classes().that().resideInAPackage("uz.classguard.identity.internal.setup..")
                .should().notBeAnnotatedWith("org.springframework.stereotype.Component")
                .andShould().notBeAnnotatedWith("org.springframework.stereotype.Service")
                .andShould().notBeAnnotatedWith("org.springframework.context.annotation.Configuration")
                .andShould().notBeMetaAnnotatedWith("org.springframework.stereotype.Component")
                .because("the running server must not be able to make an operator account (D-246)")
                .check(SERVER);
    }
}
