package uz.classguard.identity.internal.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import uz.classguard.organization.api.InvalidInput;

/** The value rules of the work details (D-194); no database. */
class WorkDetailsTest {

    @Test
    void aJobTitleIsTrimmedAndBlankMeansNone() {
        assertThat(WorkDetails.jobTitle("  Informatika o'qituvchisi ")).isEqualTo("Informatika o'qituvchisi");
        assertThat(WorkDetails.jobTitle(null)).isNull();
        assertThat(WorkDetails.jobTitle("   ")).isNull();
        assertThat(WorkDetails.jobTitle("x".repeat(100))).hasSize(100);
        assertThatThrownBy(() -> WorkDetails.jobTitle("x".repeat(101))).isInstanceOf(InvalidInput.class)
                .extracting(e -> ((InvalidInput) e).field()).isEqualTo("jobTitle");
        assertThatThrownBy(() -> WorkDetails.jobTitle("a\nb")).isInstanceOf(InvalidInput.class);
    }

    @Test
    void aWorkPhoneHasDigitsAndFewSigns() {
        assertThat(WorkDetails.workPhone(" +998 (90) 123-45-67 ")).isEqualTo("+998 (90) 123-45-67");
        assertThat(WorkDetails.workPhone("12345")).isEqualTo("12345");
        assertThat(WorkDetails.workPhone("")).isNull();
        for (String wrong : new String[] {"1234", "+998 90 abc", "++99890", "-12345", "12345-", "1".repeat(33),
                "123\n456"}) {
            assertThatThrownBy(() -> WorkDetails.workPhone(wrong)).as(wrong).isInstanceOf(InvalidInput.class)
                    .extracting(e -> ((InvalidInput) e).field()).isEqualTo("workPhone");
        }
    }
}
