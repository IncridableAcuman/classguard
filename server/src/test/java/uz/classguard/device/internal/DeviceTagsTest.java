package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import uz.classguard.organization.api.InvalidInput;

/** Device map 5.16 (D-248): the rules of a tag. */
class DeviceTagsTest {

    @Test
    void tagsAreTrimmedAndKeepTheirOrderAndCapitalLetters() {
        assertThat(DeviceTags.normalize(List.of("  Lab  3 ", "Projector", "Ўқитувчи", "room_2.b-1")))
                .containsExactly("Lab 3", "Projector", "Ўқитувчи", "room_2.b-1");
        assertThat(DeviceTags.normalize(List.of())).isEmpty();
        assertThat(DeviceTags.filter(" LAB  3 ")).isEqualTo("lab 3");
    }

    @Test
    void tooManyInvalidOrRepeatedTagsAreRefused() {
        for (List<String> bad : List.of(Collections.nCopies(11, "x"), List.of("Lab", "lab"), List.of(""),
                List.of(" "), List.of("-lab"), List.of("a|b"), List.of("a,b"), List.of("x".repeat(31)),
                Arrays.asList("ok", null))) {
            assertThatThrownBy(() -> DeviceTags.normalize(bad)).isInstanceOf(InvalidInput.class)
                    .extracting("field").isEqualTo("tags");
        }
        assertThatThrownBy(() -> DeviceTags.normalize(null)).isInstanceOf(InvalidInput.class);
        assertThatThrownBy(() -> DeviceTags.filter("a|b")).isInstanceOf(InvalidInput.class)
                .extracting("field").isEqualTo("tag");
        assertThat(DeviceTags.normalize(List.of("x".repeat(30)))).hasSize(1);
    }

    @Test
    void theStoredFormReadsBack() {
        List<String> tags = List.of("Lab 3", "Projector");
        assertThat(DeviceTags.parse(DeviceTags.join(tags))).isEqualTo(tags);
        assertThat(DeviceTags.parse("")).isEmpty();
        assertThat(DeviceTags.parse(null)).isEmpty();
    }
}
