package uz.classguard.platform.internal.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import uz.classguard.platform.api.StorageException;

/**
 * Answers of a request whose storage call failed. The client gets the status and a fixed title only:
 * never SQL, SQLSTATE, a value, an account or a server detail.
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
}
