package uz.classguard.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** AT-086 (module part, local): the production code keeps every module rule (NFR-MAINT-003). */
class ArchitectureTest {

    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            // The migration program is a separate program of the build (D-94), checked by MigrationArchitectureTest.
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    @TestFactory
    List<DynamicTest> productionCodeKeepsEveryModuleRule() {
        return ModuleRules.rulesFor("uz.classguard").stream()
                .map(rule -> DynamicTest.dynamicTest(rule.getDescription(), () -> rule.check(PRODUCTION)))
                .toList();
    }

    /**
     * Empty packages have no class files (a package-info with only a comment is not compiled), so their
     * existence is checked in the source tree. Rules on empty modules pass without classes.
     */
    @Test
    void theModulePackagesOfM1Exist() {
        for (String module : List.of("platform", "identity", "organization", "audit")) {
            for (String part : List.of("api", "internal")) {
                assertThat(Path.of("src/main/java/uz/classguard", module, part, "package-info.java"))
                        .as("package uz.classguard.%s.%s", module, part).isRegularFile();
            }
        }
    }

    /** device (M3 console, D-108) and policy (D-150) are built; enrollment waits for D-110, the others for later parts. */
    @Test
    void modulesOutsideM1AreNotCreated() {
        for (String module : List.of("enrollment", "notification", "tasks", "releases")) {
            assertThat(PRODUCTION.containPackage("uz.classguard." + module)).as(module).isFalse();
        }
    }

    static boolean anyViolation(JavaClasses classes, List<ArchRule> rules) {
        return rules.stream().map(rule -> rule.evaluate(classes)).anyMatch(EvaluationResult::hasViolation);
    }
}
