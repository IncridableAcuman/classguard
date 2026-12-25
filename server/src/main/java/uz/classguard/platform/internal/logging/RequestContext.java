package uz.classguard.platform.internal.logging;

/** Names of the mapped diagnostic context that connect all log lines of one request (NFR-OBS-001). */
public final class RequestContext {

    /** Request number, made by the server for each request; never taken from the client. */
    public static final String REQUEST = "request";
    /** Organization number of the request, once sign-in exists (part 8). */
    public static final String ORGANIZATION = "organization";
    /** Response header that gives the request number to the client, so a failure can be followed. */
    public static final String HEADER = "X-Request-Id";

    private RequestContext() {
    }
}
