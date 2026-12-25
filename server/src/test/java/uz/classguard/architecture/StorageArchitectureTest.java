package uz.classguard.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import java.util.List;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** Part 3: the production code keeps the storage rules, and the rules catch a violation. */
class StorageArchitectureTest {

    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            // The migration program is a separate program of the build (D-94), checked by MigrationArchitectureTest.
            .withImportOption(MigrationArchitectureTest.SERVER_ONLY)
            .importPackages("uz.classguard");

    @TestFactory
    List<DynamicTest> productionCodeKeepsTheStorageRules() {
        return StorageRules.rulesFor("uz.classguard").stream()
                .map(rule -> DynamicTest.dynamicTest(rule.getDescription(), () -> rule.check(PRODUCTION)))
                .toList();
    }

    @Test
    void rulesCatchJdbcInABusinessModuleAndSpringTypesInAnApi() {
        JavaClasses fixture = new ClassFileImporter().importPackages("fixture.storageleak");
        List<ArchRule> rules = StorageRules.rulesFor("fixture.storageleak");
        assertThat(rules.get(0).evaluate(fixture).getFailureReport().getDetails())
                .anyMatch(line -> line.contains("UsesJdbc"))
                .noneMatch(line -> line.contains("Allowed"));
        assertThat(rules.get(1).evaluate(fixture).hasViolation()).isTrue();
    }

    @Test
    void storageTypesExistWhereTheyBelong() {
        assertThat(PRODUCTION.contain("uz.classguard.platform.api.Storage")).isTrue();
        assertThat(PRODUCTION.contain("uz.classguard.platform.internal.storage.JdbcStorage")).isTrue();
    }
}
