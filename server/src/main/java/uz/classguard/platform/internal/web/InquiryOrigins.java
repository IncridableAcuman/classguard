package uz.classguard.platform.internal.web;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * {@code classguard.inquiry.allowed-origins}: the addresses of the landing page allowed to send its contact form,
 * separated by commas, each {@code https://host} or {@code https://host:port} (for a developer computer also
 * {@code http://localhost:port}). Optional; without it only the console's own address may send. A wrong value refuses
 * the start; the message names the key and the position, never the value.
 */
final class InquiryOrigins {

    static final String KEY = "classguard.inquiry.allowed-origins";

    private static final Pattern ORIGIN = Pattern.compile(
            "https://[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)*(:[0-9]{1,5})?"
                    + "|http://(localhost|127\\.0\\.0\\.1)(:[0-9]{1,5})?");

    private InquiryOrigins() {
    }

    static Set<String> parse(String value) {
        Set<String> origins = new LinkedHashSet<>();
        if (value == null || value.isBlank()) {
            return origins;
        }
        String[] parts = value.split(",");
        for (int i = 0; i < parts.length; i++) {
            String origin = parts[i].strip();
            if (!ORIGIN.matcher(origin).matches()) {
                throw new IllegalStateException(KEY + ": entry " + (i + 1) + " is not an address like https://example.uz");
            }
            origins.add(origin);
        }
        return origins;
    }
}
