package uz.classguard.enrollment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Room code values (D-176): 160 bits in Base32, shown in groups, accepted with or without dashes in any case. */
class RoomCodeSecretsTest {

    @Test
    void aNewCodeHasEightGroupsOfFourBase32Characters() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String code = RoomCodeSecrets.newValue();
            assertThat(code).matches("([A-Z2-7]{4}-){7}[A-Z2-7]{4}");
            assertThat(seen.add(code)).isTrue();
        }
    }

    @Test
    void base32FollowsRfc4648() {
        // RFC 4648 §10 test vectors without padding.
        assertThat(RoomCodeSecrets.base32("f".getBytes())).isEqualTo("MY");
        assertThat(RoomCodeSecrets.base32("foobar".getBytes())).isEqualTo("MZXW6YTBOI");
        assertThat(RoomCodeSecrets.base32(new byte[20])).hasSize(32);
    }

    @Test
    void theNormalFormIgnoresDashesSpacesAndCase() {
        String code = RoomCodeSecrets.newValue();
        String normal = code.replace("-", "");
        assertThat(RoomCodeSecrets.normalize(code)).isEqualTo(normal);
        assertThat(RoomCodeSecrets.normalize(" " + code.toLowerCase(java.util.Locale.ROOT).replace("-", " ") + " "))
                .isEqualTo(normal);
        assertThat(RoomCodeSecrets.normalize(normal.substring(1))).isNull();
        assertThat(RoomCodeSecrets.normalize(normal.substring(1) + "1")).isNull();
        assertThat(RoomCodeSecrets.normalize(null)).isNull();
        assertThat(RoomCodeSecrets.normalize("A".repeat(81))).isNull();
    }
}
