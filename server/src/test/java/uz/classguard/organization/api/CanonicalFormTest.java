package uz.classguard.organization.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import org.junit.jupiter.api.Test;

/** The canonical form of SRS §6.1 for sign-in names and e-mail addresses (AT-013 form part). */
class CanonicalFormTest {

    @Test
    void signInNameOnlyLowersAsciiCapitals() {
        assertThat(SignInName.parse("School-42").value()).isEqualTo("school-42");
        assertThat(SignInName.parse("abc").value()).isEqualTo("abc");
        assertThat(SignInName.parse("a".repeat(40)).value()).hasSize(40);
    }

    @Test
    void signInNameRefusesEveryOtherForm() {
        String[] wrong = {"ab", "a".repeat(41), "-abc", "abc-", "ab c", "ab_c", "abç", "аbc" /* Cyrillic а */,
            "ＡＢＣ", "abc\n", "", "a.b", "İstanbul"};
        for (String typed : wrong) {
            assertThatThrownBy(() -> SignInName.parse(typed)).as(typed).isInstanceOf(InvalidInput.class)
                    .hasMessage("invalid value: signInName");
        }
        assertThatThrownBy(() -> SignInName.parse(null)).isInstanceOf(InvalidInput.class);
    }

    /** The conversion does not depend on the language settings (Turkish dotless i). */
    @Test
    void conversionIgnoresTheDefaultLocale() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(SignInName.parse("TITAN").value()).isEqualTo("titan");
            assertThat(EmailAddress.parse("IVAN@EXAMPLE.ORG", "email").value()).isEqualTo("ivan@example.org");
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void emailKeepsOtherCharactersAndRefusesInvalidAddresses() {
        assertThat(EmailAddress.parse("Ana.Ñ+x@Example.ORG", "email").value()).isEqualTo("ana.Ñ+x@example.org");
        String[] wrong = {"plain", "@example.org", "a@b", "a@@example.org", "a@ex ample.org", "a b@example.org",
            "a@example.", "a@.example.org", "a@example..org", "x".repeat(65) + "@example.org",
            "a@" + "d".repeat(250) + ".org", "a\t@example.org"};
        for (String typed : wrong) {
            assertThatThrownBy(() -> EmailAddress.parse(typed, "ownerEmail")).as(typed)
                    .isInstanceOf(InvalidInput.class).hasMessage("invalid value: ownerEmail");
        }
    }

    @Test
    void secretsAndInputAreNeverShownByToString() {
        assertThat(new InvitationToken("s3cret").toString()).doesNotContain("s3cret");
        assertThat(new NewOrganization("School", "school", "a@example.org", "phone").toString())
                .doesNotContain("School").doesNotContain("a@example.org").doesNotContain("phone");
    }
}
