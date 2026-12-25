package uz.classguard.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Each kind of forbidden link is refused by the rule meant for it (AT-086, module part). Each fixture is a
 * small package tree with its own base package.
 */
class ModuleRulesFixtureTest {

    @Test
    void permittedLinksPassEveryRule() {
        JavaClasses classes = load("fixture.ok");
        assertThat(ArchitectureTest.anyViolation(classes, ModuleRules.rulesFor("fixture.ok"))).isFalse();
    }

    @Test
    void directDependencyThatIsNotDrawnIsRefused() {
        assertViolation("fixture.undrawn", ModuleRules.onlyApprovedDirectDependencies("fixture.undrawn",
                "organization", ModuleRules.APPROVED.get("organization")), "Bad");
    }

    @Test
    void accessToAnotherModulesInternalPackageIsRefused() {
        assertViolation("fixture.internalaccess", ModuleRules.onlyApprovedDirectDependencies(
                "fixture.internalaccess", "identity", ModuleRules.APPROVED.get("identity")), "AuditStore");
    }

    @Test
    void transitiveUseIsRefused() {
        // policy -> device -> organization: policy may not use organization.
        assertViolation("fixture.transitive", ModuleRules.onlyApprovedDirectDependencies("fixture.transitive",
                "policy", ModuleRules.APPROVED.get("policy")), "Organizations");
    }

    @Test
    void platformImportingABusinessModuleIsRefused() {
        assertViolation("fixture.platformbusiness", ModuleRules.onlyApprovedDirectDependencies(
                "fixture.platformbusiness", "platform", ModuleRules.APPROVED.get("platform")), "Users");
    }

    @Test
    void unknownModuleIsRefused() {
        assertViolation("fixture.unknown", ModuleRules.onlyKnownModules("fixture.unknown"), "Invoice");
    }

    @Test
    void apiExposingItsInternalPartIsRefused() {
        assertViolation("fixture.apileak", ModuleRules.apiDoesNotExposeInternal("fixture.apileak", "audit"), "Row");
    }

    @Test
    void moduleUsingTheStartClassIsRefused() {
        assertViolation("fixture.startclass", ModuleRules.modulesDoNotUseTheStartClass("fixture.startclass"),
                "App");
    }

    @Test
    void cycleIsRefusedByTheCycleRuleItself() {
        ArchRule cycle = SlicesRuleDefinition.slices().matching("fixture.cycle.(*)..").should().beFreeOfCycles();
        assertViolation("fixture.cycle", cycle, "Cycle detected");
        // the same cycle is part of the full rule set
        assertThat(ArchitectureTest.anyViolation(load("fixture.cycle"), ModuleRules.rulesFor("fixture.cycle")))
                .isTrue();
    }

    @Test
    void aModuleWithoutHandWrittenRulesIsCoveredByTheApprovedList() {
        String base = "fixture.newmodule";
        assertThat(ModuleRules.APPROVED.get("device")).isEqualTo(Set.of("organization", "audit", "platform"));
        EvaluationResult result = ModuleRules.onlyApprovedDirectDependencies(base, "device",
                ModuleRules.APPROVED.get("device")).evaluate(load(base));
        String report = result.getFailureReport().toString();
        assertThat(result.hasViolation()).isTrue();
        assertThat(report).contains("Users").doesNotContain("Organizations.name");
    }

    private static void assertViolation(String base, ArchRule rule, String expectedInReport) {
        EvaluationResult result = rule.evaluate(load(base));
        assertThat(result.hasViolation()).as("%s with rule %s", base, rule.getDescription()).isTrue();
        assertThat(result.getFailureReport().toString()).contains(expectedInReport);
    }

    private static JavaClasses load(String base) {
        JavaClasses classes = new ClassFileImporter().importPackages(base);
        assertThat(classes).as(base).isNotEmpty();
        return classes;
    }
}
