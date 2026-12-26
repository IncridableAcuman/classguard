package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The deterministic JSON of signed documents (classroom track C-4). */
class CanonicalJsonTest {

    @Test
    void sortsKeysAndWritesNoWhiteSpace() {
        Map<String, Object> value = new HashMap<>();
        value.put("b", List.of(1, "x", true));
        value.put("a", null);
        value.put("c", Map.of("z", 2L, "y", "q\"\\\n\u0001ü"));
        assertThat(new String(CanonicalJson.bytes(value), StandardCharsets.UTF_8))
                .isEqualTo("{\"a\":null,\"b\":[1,\"x\",true],\"c\":{\"y\":\"q\\\"\\\\\\n\\u0001ü\",\"z\":2}}");
    }

    @Test
    void theSameValueGivesTheSameBytesWhateverTheMapOrder() {
        Map<String, Object> one = new java.util.LinkedHashMap<>();
        one.put("x", 1);
        one.put("a", 2);
        Map<String, Object> two = new java.util.LinkedHashMap<>();
        two.put("a", 2);
        two.put("x", 1);
        assertThat(Arrays.equals(CanonicalJson.bytes(one), CanonicalJson.bytes(two))).isTrue();
        assertThatThrownBy(() -> CanonicalJson.bytes(Map.of("f", 1.5))).isInstanceOf(IllegalArgumentException.class);
    }
}
