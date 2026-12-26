package uz.classguard.identity.internal.signin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** D-181: TOTP after RFC 6238 (SHA-1 vectors of its appendix B, last 6 digits), replay rule, secret encryption. */
class TotpTest {

    private static final byte[] RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void rfc6238Vectors() {
        assertThat(Totp.code(RFC, Totp.step(Instant.ofEpochSecond(59)))).isEqualTo("287082");
        assertThat(Totp.code(RFC, Totp.step(Instant.ofEpochSecond(1111111109)))).isEqualTo("081804");
        assertThat(Totp.code(RFC, Totp.step(Instant.ofEpochSecond(1234567890)))).isEqualTo("005924");
        assertThat(Totp.code(RFC, Totp.step(Instant.ofEpochSecond(2000000000)))).isEqualTo("279037");
    }

    @Test
    void oneStepOfToleranceAndNoReplay() {
        Instant now = Instant.ofEpochSecond(1111111109);
        long step = Totp.step(now);
        assertThat(Totp.match(RFC, Totp.code(RFC, step - 1), now, 0)).hasValue(step - 1);
        assertThat(Totp.match(RFC, Totp.code(RFC, step + 1), now, 0)).hasValue(step + 1);
        assertThat(Totp.match(RFC, Totp.code(RFC, step - 2), now, 0)).isEmpty();
        // A step at or below the last accepted one is refused (FR-IAM-002/2).
        assertThat(Totp.match(RFC, Totp.code(RFC, step), now, step)).isEmpty();
        assertThat(Totp.match(RFC, "081 804", now, 0)).hasValue(step);
        assertThat(Totp.match(RFC, "12345", now, 0)).isEmpty();
        assertThat(Totp.match(RFC, null, now, 0)).isEmpty();
    }

    @Test
    void base32AndUri() {
        assertThat(Totp.base32("12345678901234567890".getBytes(StandardCharsets.US_ASCII)))
                .isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(Totp.uri("ClassGuard", "a@b.uz (school)", RFC))
                .isEqualTo("otpauth://totp/ClassGuard:a%40b.uz%20%28school%29?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
                        + "&issuer=ClassGuard&algorithm=SHA1&digits=6&period=30");
    }

    @Test
    void secretsAreEncryptedAndBoundToTheAccount() {
        FactorCipher cipher = FactorCipher.derivedFrom(new byte[32]);
        String sealed = cipher.encrypt(RFC, "org:user");
        assertThat(sealed).doesNotContain("GEZDGNBV").matches("[A-Za-z0-9_-]+");
        assertThat(cipher.decrypt(sealed, cipher.keyId(), "org:user")).isEqualTo(RFC);
        assertThat(cipher.encrypt(RFC, "org:user")).isNotEqualTo(sealed);
        assertThatThrownBy(() -> cipher.decrypt(sealed, cipher.keyId(), "org:other"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> FactorCipher.derivedFrom(new byte[] {1}).decrypt(sealed, cipher.keyId(), "org:user"))
                .isInstanceOf(IllegalArgumentException.class);
        byte[] other = new byte[32];
        other[0] = 1;
        assertThatThrownBy(() -> FactorCipher.derivedFrom(other).decrypt(sealed, cipher.keyId(), "org:user"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(cipher.keyId()).matches("[0-9a-f]{16}");
    }

    @Test
    void recoveryCodeForms() {
        assertThat(SecondFactors.normalize("ABCD-efgh-23")).isEqualTo("abcdefgh23");
        assertThat(SecondFactors.normalize("abc")).isNull();
        assertThat(SecondFactors.looksLikeRecoveryCode("abcd-efgh-23")).isTrue();
        assertThat(SecondFactors.looksLikeRecoveryCode("123456")).isFalse();
    }
}
