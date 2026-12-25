package uz.classguard.platform.api;

/**
 * Error body of every console route (SRS §6.1): {@code code}, {@code message}, optional {@code field}, and the
 * {@code requestId} of the server. The message is fixed text for the code, never a value from the request.
 */
public record ApiError(String code, String message, String field, String requestId) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, null, RequestNumber.current());
    }
}
