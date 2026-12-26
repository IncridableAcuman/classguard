package uz.classguard.identity.internal.signin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** D-184: the short browser description keeps only family and system. */
class BrowserSummaryTest {

    @Test
    void commonBrowsers() {
        assertThat(BrowserSummary.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko)"
                + " Chrome/140.0.0.0 Safari/537.36")).isEqualTo("Chrome on Windows");
        assertThat(BrowserSummary.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko)"
                + " Chrome/140.0.0.0 Safari/537.36 Edg/140.0.0.0")).isEqualTo("Edge on Windows");
        assertThat(BrowserSummary.of("Mozilla/5.0 (X11; Linux x86_64; rv:140.0) Gecko/20100101 Firefox/140.0"))
                .isEqualTo("Firefox on Linux");
        assertThat(BrowserSummary.of("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15"
                + " (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1")).isEqualTo("Safari on iOS");
        assertThat(BrowserSummary.of("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko)"
                + " Chrome/140.0.0.0 Mobile Safari/537.36")).isEqualTo("Chrome on Android");
    }

    @Test
    void unknownOrEmpty() {
        assertThat(BrowserSummary.of(null)).isNull();
        assertThat(BrowserSummary.of(" ")).isNull();
        assertThat(BrowserSummary.of("curl/8.5.0")).isNull();
        assertThat(BrowserSummary.of("Java-http-client/21 (Linux)")).isEqualTo("Browser on Linux");
    }

    @Test
    void sessionDetailsDropValuesThatDoNotFit() {
        assertThat(SessionDetails.address("192.0.2.10")).isEqualTo("192.0.2.10");
        assertThat(SessionDetails.address("x".repeat(46))).isNull();
        assertThat(SessionDetails.address((String) null)).isNull();
    }
}
