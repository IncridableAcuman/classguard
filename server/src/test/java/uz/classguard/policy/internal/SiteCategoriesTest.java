package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;

/** Reading a UT1 category file into the list agents download (map 8.6, D-263). */
class SiteCategoriesTest {

    private static final String DOMAINS = "games.example\nWWW.Example.COM.\n# comment\n192.0.2.1\nexample.com/path\n"
            + "games.example\nlocalhost\nxn--80ak6aa92e.com\n";

    @Test
    void theHashIsTheFirstEightBytesOfTheSha256AsTheAgentComputesIt() {
        assertThat(SiteCategories.hash("example.com")).isEqualTo(0xa379a6f6eeafb9a5L);
        assertThat(SiteCategories.hash("games.example")).isEqualTo(0xb4b13436571db765L);
    }

    @Test
    void onlyDomainsAreRead() {
        assertThat(SiteCategories.domain(" WWW.Example.COM. ")).isEqualTo("www.example.com");
        assertThat(SiteCategories.domain("xn--80ak6aa92e.com")).isEqualTo("xn--80ak6aa92e.com");
        assertThat(SiteCategories.domain("192.0.2.1")).isNull();
        assertThat(SiteCategories.domain("example.com/path")).isNull();
        assertThat(SiteCategories.domain("localhost")).isNull();
        assertThat(SiteCategories.domain("#example.com")).isNull();
        assertThat(SiteCategories.domain("-bad.example")).isNull();
    }

    @Test
    void aPlainFileGivesSortedUnsignedHashesWithoutRepeats() throws IOException {
        long[] hashes = SiteCategories.hashes(new ByteArrayInputStream(DOMAINS.getBytes(StandardCharsets.US_ASCII)));
        assertThat(hashes).hasSize(3); // games.example once, www.example.com, xn--80ak6aa92e.com
        for (int i = 1; i < hashes.length; i++) {
            assertThat(Long.compareUnsigned(hashes[i - 1], hashes[i])).isNegative();
        }
        assertThat(hashes).contains(SiteCategories.hash("games.example"), SiteCategories.hash("www.example.com"));
    }

    @Test
    void gzipAndTheUt1ArchiveGiveTheSameList() throws IOException {
        long[] plain = SiteCategories.hashes(new ByteArrayInputStream(DOMAINS.getBytes(StandardCharsets.US_ASCII)));
        assertThat(SiteCategories.hashes(new ByteArrayInputStream(gzip(DOMAINS.getBytes(StandardCharsets.US_ASCII)))))
                .isEqualTo(plain);
        byte[] tar = tar("games/usage", "black\n", "games/urls", "games.example/play\n", "games/domains", DOMAINS);
        assertThat(SiteCategories.hashes(new ByteArrayInputStream(gzip(tar)))).isEqualTo(plain);
        assertThat(SiteCategories.hashes(new ByteArrayInputStream(tar))).isEqualTo(plain);
        assertThatThrownBy(() -> SiteCategories.hashes(new ByteArrayInputStream(tar("games/urls", "x.example/a\n"))))
                .isInstanceOf(IOException.class);
    }

    @Test
    void theListFormatHasMagicCountAndBigEndianHashes() {
        byte[] list = SiteCategories.list(new long[] {1L, 0xa379a6f6eeafb9a5L});
        ByteBuffer b = ByteBuffer.wrap(list);
        byte[] magic = new byte[8];
        b.get(magic);
        assertThat(new String(magic, StandardCharsets.US_ASCII)).isEqualTo("CGCAT001");
        assertThat(b.getInt()).isEqualTo(2);
        assertThat(b.getLong()).isEqualTo(1L);
        assertThat(b.getLong()).isEqualTo(0xa379a6f6eeafb9a5L);
        assertThat(list).hasSize(12 + 16);
    }

    @Test
    void ruleSetCategoriesComeFromTheCatalogInItsOrder() {
        assertThat(SiteRules.categories(java.util.List.of("games", "adult"))).containsExactly("adult", "games");
        assertThatThrownBy(() -> SiteRules.categories(java.util.List.of("news"))).isInstanceOf(PolicyInvalid.class);
        assertThatThrownBy(() -> SiteRules.categories(java.util.List.of("games", "games")))
                .isInstanceOf(PolicyInvalid.class);
    }

    static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream z = new GZIPOutputStream(out)) {
            z.write(data);
        }
        return out.toByteArray();
    }

    /** A ustar archive of name/content pairs. */
    static byte[] tar(String... entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < entries.length; i += 2) {
            byte[] content = entries[i + 1].getBytes(StandardCharsets.US_ASCII);
            byte[] header = new byte[512];
            put(header, 0, entries[i]);
            put(header, 100, "0000644");
            put(header, 108, "0000000");
            put(header, 116, "0000000");
            put(header, 124, String.format("%011o", content.length));
            put(header, 136, "00000000000");
            Arrays.fill(header, 148, 156, (byte) ' ');
            header[156] = '0';
            put(header, 257, "ustar");
            put(header, 263, "00");
            int sum = 0;
            for (byte x : header) {
                sum += x & 0xff;
            }
            put(header, 148, String.format("%06o", sum));
            header[154] = 0;
            out.write(header);
            out.write(content);
            out.write(new byte[(512 - content.length % 512) % 512]);
        }
        out.write(new byte[1024]);
        return out.toByteArray();
    }

    private static void put(byte[] header, int at, String value) {
        byte[] b = value.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(b, 0, header, at, b.length);
    }
}
