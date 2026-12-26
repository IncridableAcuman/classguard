package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Normalization of website rule entries (classroom track C-2). */
class SiteEntriesTest {

    @Test
    void domainsAreLowerCaseWithoutSchemeWildcardOrTrailingDot() {
        assertThat(SiteEntries.domain("YouTube.com")).isEqualTo("youtube.com");
        assertThat(SiteEntries.domain(" https://www.YouTube.com/ ")).isEqualTo("www.youtube.com");
        assertThat(SiteEntries.domain("*.tiktok.com")).isEqualTo("tiktok.com");
        assertThat(SiteEntries.domain("http://games.example.")).isEqualTo("games.example");
        // Internationalized names become their ASCII form, so equal names compare equal.
        assertThat(SiteEntries.domain("o'yin.uz")).isNull();
        assertThat(SiteEntries.domain("пример.рф")).isEqualTo("xn--e1afmkfd.xn--p1ai");
        // Names that IDNA2003 (java.net.IDN) and the browsers map differently are refused, never mapped to another site.
        assertThat(SiteEntries.domain("faß.de")).isNull();
        assertThat(SiteEntries.domain("FAẞ.de")).isNull();
        assertThat(SiteEntries.domain("σοφος\u03c2.gr")).isNull();
        assertThat(SiteEntries.domain("a\u200db.com")).isNull();
        assertThat(SiteEntries.page("https://faß.de/x")).isNull();
        assertThat(SiteEntries.domain("fass.de")).isEqualTo("fass.de");
    }

    @Test
    void notADomain() {
        for (String bad : new String[] {"", "localhost", "youtube", "youtube.com/watch", "-bad.com", "bad-.com",
                "a..com", "user@mail.com", "youtube.com:8080", "192.168.0.1", "exa mple.com", "ftp://x.com",
                "x".repeat(64) + ".com", "a.b.c." + "d".repeat(250)}) {
            assertThat(SiteEntries.domain(bad)).as(bad).isNull();
        }
    }

    @Test
    void pagesKeepHostPathAndQueryWithoutSchemeAndFragment() {
        assertThat(SiteEntries.page("https://YouTube.com/watch?v=abc#t=10")).isEqualTo("youtube.com/watch?v=abc");
        assertThat(SiteEntries.page("youtube.com/Shorts")).isEqualTo("youtube.com/Shorts");
        assertThat(SiteEntries.page("example.com?x=1")).isEqualTo("example.com/?x=1");
        for (String bad : new String[] {"youtube.com", "youtube.com/", "https://youtube.com/", "/watch",
                "youtube.com/a b", "localhost/x", "example.com/" + "a".repeat(2000)}) {
            assertThat(SiteEntries.page(bad)).as(bad).isNull();
        }
    }

    @Test
    void repeatsAreKeptOnceAndARefusedEntryNamesItsPosition() {
        assertThat(SiteEntries.domains(List.of("a.com", "A.com", "b.com", "*.a.com"))).containsExactly("a.com",
                "b.com");
        assertThatThrownBy(() -> SiteEntries.domains(List.of("a.com", "b.com", "not a domain")))
                .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("domains[3]");
        assertThatThrownBy(() -> SiteEntries.pages(List.of("x.com")))
                .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("pages[1]");
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 1001; i++) {
            many.add("site" + i + ".com");
        }
        assertThatThrownBy(() -> SiteEntries.checkTotal(SiteEntries.domains(many), List.of()))
                .isInstanceOf(PolicyInvalid.class).extracting("field").isEqualTo("domains[1001]");
    }
}
