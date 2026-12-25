package uz.classguard.identity.internal.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** ADR-012 parameters, PHC form, equal work for an unknown account; measurement for D-58. */
class PasswordHashingTest {

    private final PasswordHashing hashing = new PasswordHashing();

    @Test
    void usesArgon2idWithTheOwaspMinimum() {
        String hash = hashing.hash("correct horse battery");
        assertThat(hash).startsWith("$argon2id$v=19$m=19456,t=2,p=1$").doesNotContain("correct horse");
        assertThat(hashing.hash("correct horse battery")).as("random salt").isNotEqualTo(hash);
        assertThat(hashing.matches("correct horse battery", hash)).isTrue();
        assertThat(hashing.matches("Correct horse battery", hash)).isFalse();
        assertThat(hashing.matches(null, hash)).isFalse();
        assertThatThrownBy(() -> hashing.hash("")).isInstanceOf(IllegalArgumentException.class);
    }

    /** FR-IAM-001/2: an unknown account needs the same work; the answer is always false. */
    @Test
    void unknownAccountNeedsComparableWork() {
        String hash = hashing.hash("x".repeat(12));
        for (int i = 0; i < 3; i++) { // warm-up
            hashing.matches("y", hash);
            hashing.matches("y", null);
        }
        long known = time(() -> hashing.matches("y", hash), 5);
        long unknown = time(() -> hashing.matches("y", null), 5);
        assertThat(hashing.matches("x".repeat(12), null)).isFalse();
        System.out.printf("D-58 measurement: Argon2id check %.1f ms (known), %.1f ms (unknown)%n",
                known / 1e6, unknown / 1e6);
        assertThat((double) unknown).isBetween(known * 0.5, known * 2.0);
    }

    private static long time(Runnable r, int n) {
        long start = System.nanoTime();
        for (int i = 0; i < n; i++) {
            r.run();
        }
        return (System.nanoTime() - start) / n;
    }
}
