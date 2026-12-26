package uz.classguard.identity.internal.signin;

import java.util.Locale;

/**
 * A short description of a browser from its {@code User-Agent} header, such as "Chrome on Windows", so a user can
 * recognize own sessions (D-184). Only the browser family and the system are kept, never the full header; an empty or
 * unknown header gives {@code null}.
 */
public final class BrowserSummary {

    private BrowserSummary() {
    }

    public static String of(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return null;
        }
        String ua = userAgent.toLowerCase(Locale.ROOT);
        String browser = ua.contains("edg/") ? "Edge"
                : ua.contains("opr/") || ua.contains("opera") ? "Opera"
                : ua.contains("yabrowser") ? "Yandex"
                : ua.contains("firefox/") ? "Firefox"
                : ua.contains("chrome/") || ua.contains("crios/") ? "Chrome"
                : ua.contains("safari/") ? "Safari"
                : null;
        String system = ua.contains("windows") ? "Windows"
                : ua.contains("android") ? "Android"
                : ua.contains("iphone") || ua.contains("ipad") ? "iOS"
                : ua.contains("mac os") ? "macOS"
                : ua.contains("cros") ? "ChromeOS"
                : ua.contains("linux") ? "Linux"
                : null;
        if (browser == null && system == null) {
            return null;
        }
        if (browser == null) {
            return "Browser on " + system;
        }
        return system == null ? browser : browser + " on " + system;
    }
}
