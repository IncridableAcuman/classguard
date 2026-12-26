package uz.classguard.policy.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ReportSource;

/**
 * Reports of the policy module (map 15.5, 15.7), both with {@code policy.read}, state now. Compliance: whether each
 * reached computer applies its current website rules (map 7.19). Web filtering: the rule sets, their rooms and how
 * many computers apply them. No browsing data exists to report (D-166, D-172: browsers enforce, nothing is logged).
 */
public final class PolicyReports {

    private PolicyReports() {
    }

    static String state(EffectiveRules.RulesState s) {
        return switch (s) {
            case CURRENT -> "applies the current rules";
            case OUTDATED -> "applies older rules";
            case WAITING -> "has not reported yet";
            case UNSIGNED -> "nothing delivered (no signing key)";
        };
    }

    /** 15.5. */
    static final class Compliance implements ReportSource {
        private final EffectiveRules effective;

        Compliance(EffectiveRules effective) {
            this.effective = effective;
        }

        @Override
        public String id() {
            return "compliance";
        }

        @Override
        public String title() {
            return "Policy compliance";
        }

        @Override
        public String description() {
            return "Whether every computer applies its current website rules, and where its rules come from.";
        }

        @Override
        public String permission() {
            return "policy.read";
        }

        @Override
        public boolean periodic() {
            return false;
        }

        @Override
        public List<Section> build(ConsolePrincipal reader, Instant from, Instant to) {
            EffectiveRules.Compliance c = effective.compliance(reader, null, null);
            Map<EffectiveRules.RulesState, Integer> counts = new LinkedHashMap<>();
            for (EffectiveRules.RulesState s : EffectiveRules.RulesState.values()) {
                counts.put(s, 0);
            }
            List<List<String>> devices = new ArrayList<>();
            for (EffectiveRules.ComplianceDevice d : c.devices()) {
                counts.merge(d.rules(), 1, Integer::sum);
                devices.add(Arrays.asList(d.name(), d.branchName(), d.roomName(), d.online() ? "online" : "offline",
                        state(d.rules()), d.appliedAt() == null ? null : d.appliedAt().toString(),
                        d.source() == null ? "none" : d.source().set().name() + " (" + d.source().level().name()
                                .toLowerCase(Locale.ROOT) + (d.source().targetName() == null ? ""
                                        : " " + d.source().targetName()) + ")"));
            }
            List<List<String>> summary = new ArrayList<>();
            counts.forEach((s, n) -> summary.add(List.of(state(s), Integer.toString(n))));
            return List.of(new Section("Summary", List.of("State", "Computers"), summary),
                    new Section("Computers", List.of("Computer", "Branch", "Room", "Connection", "Rules",
                            "Applied at", "Rule set (level)"), devices));
        }
    }

    /** 15.7. */
    static final class WebFiltering implements ReportSource {
        private final SiteRules rules;
        private final EffectiveRules effective;

        WebFiltering(SiteRules rules, EffectiveRules effective) {
            this.rules = rules;
            this.effective = effective;
        }

        @Override
        public String id() {
            return "web-filtering";
        }

        @Override
        public String title() {
            return "Web filtering";
        }

        @Override
        public String description() {
            return "Website rule sets, their rooms and how many computers apply them. Browsing is not recorded.";
        }

        @Override
        public String permission() {
            return "policy.read";
        }

        @Override
        public boolean periodic() {
            return false;
        }

        @Override
        public List<Section> build(ConsolePrincipal reader, Instant from, Instant to) {
            Map<String, int[]> bySet = new LinkedHashMap<>(); // set name -> computers, current
            int without = 0;
            for (EffectiveRules.ComplianceDevice d : effective.compliance(reader, null, null).devices()) {
                if (d.source() == null) {
                    without++;
                    continue;
                }
                int[] n = bySet.computeIfAbsent(d.source().set().name(), k -> new int[2]);
                n[0]++;
                if (d.rules() == EffectiveRules.RulesState.CURRENT) {
                    n[1]++;
                }
            }
            List<List<String>> sets = new ArrayList<>();
            for (SiteRules.Listed l : rules.list(reader)) {
                int[] n = bySet.getOrDefault(l.name(), new int[2]);
                sets.add(Arrays.asList(l.name(), "allow_only".equals(l.mode()) ? "allow only listed sites"
                        : "block listed sites", Integer.toString(l.entries()),
                        l.currentVersion() == null ? "not published" : "version " + l.currentVersion(),
                        l.rooms().isEmpty() ? null : String.join(", ", l.rooms().stream()
                                .map(SiteRules.RoomRef::name).toList()),
                        Integer.toString(n[0]), Integer.toString(n[1])));
            }
            return List.of(new Section("Rule sets", List.of("Rule set", "Mode", "Sites", "Published", "Rooms",
                    "Computers following", "Applying the current version"), sets),
                    new Section("Coverage", List.of("Measure", "Computers"),
                            List.of(List.of("Computers without website rules", Integer.toString(without)))));
        }
    }
}
