package uz.classguard.platform.internal.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import uz.classguard.platform.api.ApiError;
import uz.classguard.platform.api.StorageException;

/**
 * Answers of a request whose storage call failed, of a body that cannot be read, and of every other unexpected
 * failure (SRS §6.1: 500 {@code unexpected} with the request number). The client gets the status and a fixed title
 * only: never SQL, SQLSTATE, a value, an account or a server detail.
 */
@RestControllerAdvice
public class StorageExceptionHandler {

    @ExceptionHandler(StorageException.class)
    ResponseEntity<ProblemDetail> storageFailed(StorageException failure) {
        HttpStatus status = switch (failure) {
            case StorageException.Unavailable u -> HttpStatus.SERVICE_UNAVAILABLE;
            case StorageException.Timeout t -> HttpStatus.SERVICE_UNAVAILABLE;
            case StorageException.StorageFull f -> HttpStatus.SERVICE_UNAVAILABLE;
            case StorageException.Conflict c -> HttpStatus.CONFLICT;
            case StorageException.NotPermitted n -> HttpStatus.INTERNAL_SERVER_ERROR;
            case StorageException.Failed f -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        ProblemDetail body = ProblemDetail.forStatus(status);
        body.setTitle(status.getReasonPhrase());
        ResponseEntity.BodyBuilder answer = ResponseEntity.status(status);
        if (status == HttpStatus.SERVICE_UNAVAILABLE) {
            answer.header(HttpHeaders.RETRY_AFTER, "5");
        }
        return answer.body(body);
    }

    /** A body that is not JSON or does not fit the route's request type: 400 {@code malformed}, for every route. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable() {
        return ResponseEntity.badRequest().body(ApiError.of("malformed", "Malformed request."));
    }

    /**
     * Any other failure of a route: 500 {@code unexpected} with the request number, never a message, class or trace.
     * The log gets only the class of the failure (part 6: no free text of exceptions).
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception failure) {
        if (failure instanceof org.springframework.web.ErrorResponse known) {
            int status = known.getStatusCode().value();
            String code = switch (status) {
                case 404 -> "not_found";
                case 413 -> "too_large";
                case 415 -> "unsupported_type";
                default -> status < 500 ? "malformed" : "unexpected";
            };
            return ResponseEntity.status(status).body(ApiError.of(code, status < 500 ? "Request refused."
                    : "Unexpected error."));
        }
        LOG.error("unexpected failure of a route: {}", failure.getClass().getName());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiError.of("unexpected", "Unexpected error."));
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(StorageExceptionHandler.class);
}
