package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The ready-made lists (POL-01) are valid rule set drafts as they stand. */
class SiteTemplatesTest {

    @Test
    void everyDomainIsAlreadyNormalizedAndListedOnce() {
        Set<String> ids = new HashSet<>();
        for (SiteTemplates.Template t : SiteTemplates.ALL) {
            assertThat(ids.add(t.id())).as(t.id()).isTrue();
            assertThat(t.id()).matches("[a-z]{3,20}");
            assertThat(t.name()).isNotBlank();
            assertThat(t.domains()).as(t.id()).isNotEmpty().doesNotHaveDuplicates()
                    .hasSizeLessThanOrEqualTo(SiteEntries.MAX_ENTRIES);
            assertThat(SiteEntries.domains(t.domains())).as(t.id()).isEqualTo(t.domains());
            for (String d : t.domains()) {
                // No entry is already covered by another entry of the same template (a domain covers subdomains).
                assertThat(t.domains()).as(d).noneMatch(o -> !o.equals(d) && d.endsWith("." + o));
            }
        }
        assertThat(ids).contains("social", "games", "video", "gambling", "adult", "messengers");
    }
}
