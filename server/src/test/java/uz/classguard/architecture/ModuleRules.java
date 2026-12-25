package uz.classguard.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.lang.ArchRule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Module rules of ADR-001 (D-104, D-107 to D-112), built from one explicit list of approved direct
 * dependencies. The base package is a parameter, so that the same rules can be shown to fail on test
 * fixtures.
 */
public final class ModuleRules {

    /**
     * Approved direct dependencies (BACKEND_ARCHITECTURE.md §2). An arrow points to the {@code api} package
     * of the target. device is built from M3 (console side) with its arrow to platform (D-108). policy is built with its arrows to
     * platform (D-108) and to audit (D-150, the policy part of D-110 decided on 2026-12-25: direct and synchronous,
     * like D-107). enrollment is built for token management only (M4-0) with its arrows to audit (D-155, conditionally
     * approved: direct and synchronous, like D-107 and D-150) and platform (D-108). Tasks and releases
     * are not modules (D-111).
     */
    public static final Map<String, Set<String>> APPROVED;

    static {
        Map<String, Set<String>> approved = new LinkedHashMap<>();
        approved.put("platform", Set.of());
        approved.put("audit", Set.of("platform"));
        approved.put("organization", Set.of("audit", "platform"));
        approved.put("identity", Set.of("organization", "audit", "platform"));
        approved.put("device", Set.of("organization", "audit", "platform"));
        approved.put("enrollment", Set.of("device", "identity", "audit", "platform"));
        approved.put("policy", Set.of("device", "audit", "platform"));
        APPROVED = java.util.Collections.unmodifiableMap(approved);
    }

    private ModuleRules() {
    }

    /** All rules for the given base package. */
    public static List<ArchRule> rulesFor(String base) {
        List<ArchRule> rules = new ArrayList<>();
        rules.add(onlyKnownModules(base));
        for (Map.Entry<String, Set<String>> module : APPROVED.entrySet()) {
            rules.add(onlyApprovedDirectDependencies(base, module.getKey(), module.getValue()));
            rules.add(apiDoesNotExposeInternal(base, module.getKey()));
        }
        rules.add(modulesDoNotUseTheStartClass(base));
        rules.add(slices().matching(base + ".(*)..").should().beFreeOfCycles()
                .allowEmptyShould(true)
                .because("modules must not form cycles (ADR-001)"));
        return rules;
    }

    /** Every class lives in the start package or in the api or internal package of a known module. */
    static ArchRule onlyKnownModules(String base) {
        List<String> allowed = new ArrayList<>();
        allowed.add(base);
        for (String module : APPROVED.keySet()) {
            allowed.add(base + "." + module + ".api..");
            allowed.add(base + "." + module + ".internal..");
        }
        return classes().that().resideInAPackage(base + "..")
                .should().resideInAnyPackage(allowed.toArray(String[]::new))
                .allowEmptyShould(true)
                .because("each module has only <base>.<module>.api and <base>.<module>.internal, and only the"
                        + " seven modules of D-34 exist (D-111, D-112)");
    }

    /**
     * A module uses only itself and the api packages of its approved direct dependencies: no internal package
     * of another module, no transitive use, no undrawn link, platform imports no business module.
     */
    static ArchRule onlyApprovedDirectDependencies(String base, String module, Set<String> targets) {
        List<String> permitted = new ArrayList<>();
        permitted.add(base + "." + module + "..");
        for (String target : targets) {
            permitted.add(base + "." + target + ".api..");
        }
        return noClasses().that().resideInAPackage(base + "." + module + "..")
                .should().dependOnClassesThat(resideInAPackage(base + "..")
                        .and(not(resideInAnyPackage(permitted.toArray(String[]::new)))))
                .allowEmptyShould(true)
                .because(module + " may use only the api of " + (targets.isEmpty() ? "no module" : targets)
                        + " (D-104, D-107, D-108, D-109)");
    }

    /** The api of a module does not show its own internal types. */
    static ArchRule apiDoesNotExposeInternal(String base, String module) {
        return noClasses().that().resideInAPackage(base + "." + module + ".api..")
                .should().dependOnClassesThat().resideInAPackage(base + "." + module + ".internal..")
                .allowEmptyShould(true)
                .because("the api of " + module + " must not expose its internal part (D-112)");
    }

    /** Modules do not depend on the start class (composition root). */
    static ArchRule modulesDoNotUseTheStartClass(String base) {
        List<String> modules = new ArrayList<>();
        for (String module : APPROVED.keySet()) {
            modules.add(base + "." + module + "..");
        }
        return noClasses().that().resideInAnyPackage(modules.toArray(String[]::new))
                .should().dependOnClassesThat().resideInAPackage(base)
                .allowEmptyShould(true)
                .because("the start class is the composition root, not a module (D-112)");
    }
}
