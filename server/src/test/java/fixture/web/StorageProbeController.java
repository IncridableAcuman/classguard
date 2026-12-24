package fixture.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Storage;

/** Test-only route that makes one storage call (not part of the server; registered by the outage test). */
@RestController
public class StorageProbeController {

    private final Storage storage;

    public StorageProbeController(Storage storage) {
        this.storage = storage;
    }

    @GetMapping("/test/storage")
    public String probe() {
        return storage.inPlatform(Access.READ_ONLY, session ->
                session.queryOne("SELECT 'ok' AS answer").orElseThrow().getString("answer"));
    }
}
