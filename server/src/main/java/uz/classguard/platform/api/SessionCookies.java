package uz.classguard.platform.api;

import java.time.Duration;

/**
 * {@code Set-Cookie} values of the session cookies (SECURITY_ARCHITECTURE §2): Secure, HttpOnly, SameSite=Strict, path
 * {@code /}, no domain; the {@code __Host-} prefix makes the browser enforce the last three.
 */
public final class SessionCookies {

    private SessionCookies() {
    }

    /** Header value that stores the session value for at most {@code maxAge}. */
    public static String set(String name, String value, Duration maxAge) {
        if (!value.matches("[A-Za-z0-9_-]{1,128}")) {
            throw new IllegalArgumentException("session cookie: value not allowed");
        }
        return name + "=" + value + "; Max-Age=" + maxAge.toSeconds() + "; Path=/; Secure; HttpOnly; SameSite=Strict";
    }

    /** Header value that removes the cookie in the browser. */
    public static String clear(String name) {
        return name + "=; Max-Age=0; Path=/; Secure; HttpOnly; SameSite=Strict";
    }
}
