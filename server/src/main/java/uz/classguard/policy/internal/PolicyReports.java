package uz.classguard.policy.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.ReportSource;
import uz.classguard.platform.api.ServerText;

/**
 * Reports of the policy module (map 15.5, 15.7), both with {@code policy.read}, state now. Compliance: whether each
 * reached computer applies its current website rules (map 7.19). Web filtering: the rule sets, their rooms and how
 * many computers apply them, and the DNS filter's counts of blocked lookups of the last 30 days (D-262, map 8.15). No
 * browsing data exists to report (D-166, D-172: browsers enforce, nothing is logged).
 */
public final class PolicyReports {

    private PolicyReports() {
    }

    static String state(EffectiveRules.RulesState s, String language) {
        return switch (s) {
            case CURRENT -> ServerText.of(language, "applies the current rules");
            case OUTDATED -> ServerText.of(language, "applies older rules");
            case WAITING -> ServerText.of(language, "has not reported yet");
            case UNSIGNED -> ServerText.of(language, "nothing delivered (no signing key)");
        };
    }

    static String level(RuleLevels.Level level, String language) {
        return switch (level) {
            case DEVICE -> ServerText.of(language, "device");
            case GROUP -> ServerText.of(language, "group");
            case ROOM -> ServerText.of(language, "room");
            case BRANCH -> ServerText.of(language, "branch");
            case ORGANIZATION -> ServerText.of(language, "organization");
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
            return ServerText.key("Policy compliance");
        }

        @Override
        public String description() {
            return ServerText.key("Whether every computer applies its current website rules, and where its rules come"
                    + " from.");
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
        public List<Section> build(ConsolePrincipal reader, Instant from, Instant to, String language) {
            EffectiveRules.Compliance c = effective.compliance(reader, null, null);
            Map<EffectiveRules.RulesState, Integer> counts = new LinkedHashMap<>();
            for (EffectiveRules.RulesState s : EffectiveRules.RulesState.values()) {
                counts.put(s, 0);
            }
            List<List<String>> devices = new ArrayList<>();
            for (EffectiveRules.ComplianceDevice d : c.devices()) {
                counts.merge(d.rules(), 1, Integer::sum);
                devices.add(Arrays.asList(d.name(), d.branchName(), d.roomName(),
                        d.online() ? ServerText.of(language, "online") : ServerText.of(language, "offline"),
                        state(d.rules(), language), d.appliedAt() == null ? null : d.appliedAt().toString(),
                        d.source() == null ? ServerText.of(language, "none") : d.source().set().name() + " ("
                                + level(d.source().level(), language) + (d.source().targetName() == null ? ""
                                        : " " + d.source().targetName()) + ")"));
            }
            List<List<String>> summary = new ArrayList<>();
            counts.forEach((s, n) -> summary.add(List.of(state(s, language), Integer.toString(n))));
            return List.of(new Section(ServerText.of(language, "Summary"), List.of(ServerText.of(language, "State"),
                    ServerText.of(language, "Computers")), summary),
                    new Section(ServerText.of(language, "Computers"), List.of(ServerText.of(language, "Computer"),
                            ServerText.of(language, "Branch"), ServerText.of(language, "Room"),
                            ServerText.of(language, "Connection"), ServerText.of(language, "Rules"),
                            ServerText.of(language, "Applied at"), ServerText.of(language, "Rule set (level)")),
                            devices));
        }
    }

    /** 15.7. */
    static final class WebFiltering implements ReportSource {
        private final SiteRules rules;
        private final EffectiveRules effective;
        private final WebBlocks blocks;

        WebFiltering(SiteRules rules, EffectiveRules effective, WebBlocks blocks) {
            this.rules = rules;
            this.effective = effective;
            this.blocks = blocks;
        }

        @Override
        public String id() {
            return "web-filtering";
        }

        @Override
        public String title() {
            return ServerText.key("Web filtering");
        }

        @Override
        public String description() {
            return ServerText.key("Website rule sets, their rooms, how many computers apply them and how many lookups the"
                    + " DNS filter blocked in the last 30 days. Browsing is not recorded.");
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
        public List<Section> build(ConsolePrincipal reader, Instant from, Instant to, String language) {
            WebBlocks.Statistics stats = blocks.statistics(reader, 30, null, null);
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
                sets.add(Arrays.asList(l.name(), "allow_only".equals(l.mode())
                        ? ServerText.of(language, "allow only listed sites")
                        : ServerText.of(language, "block listed sites"), Integer.toString(l.entries()),
                        l.currentVersion() == null ? ServerText.of(language, "not published")
                                : ServerText.of(language, "version {version}", Map.of("version", l.currentVersion())),
                        l.rooms().isEmpty() ? null : String.join(", ", l.rooms().stream()
                                .map(SiteRules.RoomRef::name).toList()),
                        Integer.toString(n[0]), Integer.toString(n[1])));
            }
            return List.of(new Section(ServerText.of(language, "Rule sets"), List.of(
                    ServerText.of(language, "Rule set"), ServerText.of(language, "Mode"),
                    ServerText.of(language, "Sites"), ServerText.of(language, "Published"),
                    ServerText.of(language, "Rooms"), ServerText.of(language, "Computers following"),
                    ServerText.of(language, "Applying the current version")), sets),
                    new Section(ServerText.of(language, "Coverage"), List.of(ServerText.of(language, "Measure"),
                            ServerText.of(language, "Computers")), List.of(List.of(
                                    ServerText.of(language, "Computers without website rules"),
                                    Integer.toString(without)))),
                    blockedBySet(stats, language), blockedByRoom(stats, language), blockedByDay(stats, language));
        }

        /** Blocked lookups of the last 30 days (map 8.15, D-262): counts only, no site or account. */
        private static Section blockedBySet(WebBlocks.Statistics stats, String language) {
            List<List<String>> rows = new ArrayList<>();
            rows.add(List.of(ServerText.of(language, "All rule sets"), Long.toString(stats.total())));
            for (WebBlocks.RuleSetTotal t : stats.byRuleSet()) {
                rows.add(List.of(t.name(), Long.toString(t.count())));
            }
            return new Section(ServerText.of(language, "Blocked lookups in the last 30 days"), List.of(
                    ServerText.of(language, "Rule set"), ServerText.of(language, "Blocked lookups")), rows);
        }

        private static Section blockedByRoom(WebBlocks.Statistics stats, String language) {
            List<List<String>> rows = new ArrayList<>();
            for (WebBlocks.RoomTotal t : stats.byRoom()) {
                rows.add(List.of(t.name() == null ? ServerText.of(language, "Computers in no room") : t.name(),
                        Long.toString(t.count())));
            }
            return new Section(ServerText.of(language, "Blocked lookups by room"), List.of(
                    ServerText.of(language, "Room"), ServerText.of(language, "Blocked lookups")), rows);
        }

        private static Section blockedByDay(WebBlocks.Statistics stats, String language) {
            List<List<String>> rows = new ArrayList<>();
            for (WebBlocks.DayTotal t : stats.byDay()) {
                rows.add(List.of(t.day(), Long.toString(t.count())));
            }
            return new Section(ServerText.of(language, "Blocked lookups by day"), List.of(
                    ServerText.of(language, "Day"), ServerText.of(language, "Blocked lookups")), rows);
        }
    }
}
