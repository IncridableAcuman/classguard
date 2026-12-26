package uz.classguard.platform.internal.backup;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The state of the backup for the Platform Operator (service.view, D-216). */
@RestController
class BackupController {

    private final BackupState state;

    BackupController(BackupState state) {
        this.state = state;
    }

    @GetMapping(path = "/api/v1/platform/backup", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> backup() {
        return ResponseEntity.ok(state.read());
    }
}
