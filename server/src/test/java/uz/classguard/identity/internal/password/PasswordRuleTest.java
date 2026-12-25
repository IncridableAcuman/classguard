package uz.classguard.identity.internal.password;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** FR-ORG-002/3: at least 12 characters, not a common password. */
class PasswordRuleTest {

    @Test
    void lengthLimits() {
        assertThat(PasswordRule.acceptable(null)).isFalse();
        assertThat(PasswordRule.acceptable("")).isFalse();
        assertThat(PasswordRule.acceptable("Short1!xyzA")).as("11 characters").isFalse();
        assertThat(PasswordRule.acceptable("Tashkent-river-42")).isTrue();
        assertThat(PasswordRule.acceptable("x".repeat(64) + "y".repeat(64))).as("128 characters").isTrue();
        assertThat(PasswordRule.acceptable("x".repeat(64) + "y".repeat(65))).as("129 characters").isFalse();
        // Characters, not bytes: 12 letters of another alphabet are enough.
        assertThat(PasswordRule.acceptable("тошкентдарёс")).isTrue();
    }

    @Test
    void commonPasswordsAreRefusedWhateverTheCase() {
        assertThat(PasswordRule.acceptable("password1234")).isFalse();
        assertThat(PasswordRule.acceptable("PASSWORD1234")).isFalse();
        assertThat(PasswordRule.acceptable("Qwerty123456")).isFalse();
        assertThat(PasswordRule.acceptable("ClassGuard123")).isFalse();
    }

    @Test
    void oneRepeatedCharacterIsRefused() {
        assertThat(PasswordRule.acceptable("zzzzzzzzzzzzzzzz")).isFalse();
    }
}
