package uz.classguard.platform.api;

import org.slf4j.MDC;

/** The request number of the present request (NFR-OBS-001), made by the server; {@code null} outside a request. */
public final class RequestNumber {

    /** Same name as the logging context of the platform (RequestContext.REQUEST). */
    static final String KEY = "request";

    private RequestNumber() {
    }

    public static String current() {
        return MDC.get(KEY);
    }
}
