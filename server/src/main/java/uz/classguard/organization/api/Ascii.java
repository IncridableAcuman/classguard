package uz.classguard.organization.api;

/** The one conversion of SRS §6.1: only {@code A}–{@code Z} become {@code a}–{@code z}; nothing else changes. */
final class Ascii {

    private Ascii() {
    }

    static String lower(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            out.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
        }
        return out.toString();
    }
}
