package uz.classguard.audit.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;

/** The chain value of version 1 is stable and cannot be imitated by moving text between fields. */
class ChainValueTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final Instant AT = Instant.parse("2027-01-15T10:20:30.123456Z");

    private static AuditRecord record(String actorName, String targetName) {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("b", "2");
        details.put("a", "quote\" and \\ and\nline");
        return new AuditRecord("r-1", ActorKind.OPERATOR, ID, actorName, "192.0.2.1", "organization.created",
                AuditResult.SUCCESS, "organization", ID, targetName, details);
    }

    @Test
    void isStableForFixedInput() {
        String value = ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT, record("Ann", "school"));
        assertThat(value).matches("[0-9a-f]{64}");
        // Pinned once: a change of the canonical form must be a new version, never a silent change.
        assertThat(value).isEqualTo(PINNED);
        assertThat(ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT, record("Ann", "school")))
                .isEqualTo(value);
    }

    @Test
    void everyFieldAndThePreviousValueChangeTheValue() {
        String base = ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT, record("Ann", "school"));
        assertThat(ChainValue.of("1".repeat(64), "platform", 1, ID, AT, record("Ann", "school"))).isNotEqualTo(base);
        assertThat(ChainValue.of(ChainValue.GENESIS, "platform", 2, ID, AT, record("Ann", "school")))
                .isNotEqualTo(base);
        assertThat(ChainValue.of(ChainValue.GENESIS, "organization:" + ID, 1, ID, AT, record("Ann", "school")))
                .isNotEqualTo(base);
        assertThat(ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT.plusNanos(1000), record("Ann", "school")))
                .isNotEqualTo(base);
    }

    @Test
    void textCannotMoveBetweenFieldsUnnoticed() {
        String a = ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT, record("Ann\n6:school", null));
        String b = ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT, record("Ann", "school"));
        String c = ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT, record("~", "school"));
        String d = ChainValue.of(ChainValue.GENESIS, "platform", 1, ID, AT, record(null, "school"));
        assertThat(a).isNotEqualTo(b);
        assertThat(c).isNotEqualTo(d);
    }

    @Test
    void detailsAreWrittenWithSortedKeysAndEscapes() {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("b", "2");
        details.put("a", "q\"\\\n\u0001");
        assertThat(ChainValue.json(details)).isEqualTo("{\"a\":\"q\\\"\\\\\\n\\u0001\",\"b\":\"2\"}");
    }

    private static final String PINNED = "69cb16727ec9ce3563d8dda066f424088bc2a381e1ba8bfd931f44ac182a2bbe";
}
