package uz.classguard.device.internal;

import static org.mockito.ArgumentMatchers.any;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;
import uz.classguard.platform.api.Work;

/** Shared fixtures of the device tests: principals of the three roles and a storage that runs the work. */
final class DeviceTestSupport {

    static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    static final OrganizationId ORG = new OrganizationId(UUID.fromString("11111111-1111-1111-1111-111111111111"));

    private DeviceTestSupport() {
    }

    static ConsolePrincipal principal(Set<String> permissions) {
        return new ConsolePrincipal(ORG, UUID.randomUUID(), "Admin", UUID.randomUUID(), permissions,
                NOW.plusSeconds(600), NOW);
    }

    static final Set<String> IT_ADMIN = Set.of("audit.read", "device.read", "device.enroll", "device.manage",
            "group.manage", "policy.read", "policy.manage");
    static final Set<String> READ_ONLY = Set.of("device.read", "policy.read");

    @SuppressWarnings("unchecked")
    static void runs(Storage storage, StorageSession session) {
        org.mockito.Mockito.doAnswer(i -> ((Work<Object>) i.getArgument(2)).run(session)).when(storage)
                .inOrganization(any(), any(), any());
    }

    static Row row(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return new Row(values);
    }

    static Row device(UUID id, String name, String state, Instant lastSeen) {
        return row("id", id, "name", name, "name_key", name.toLowerCase(java.util.Locale.ROOT), "os", "linux",
                "os_version", "24.04", "agent_version", "1.0.0", "state", state, "ownership", "corporate",
                "created_at", NOW.minusSeconds(86_400), "activated_at", null, "revoked_at", null,
                "retirement_requested_at", null, "retired_at", null, "removal_confirmed", null,
                "last_seen_at", lastSeen, "suspected_copy", false, "earlier_device_id", null, "revision", 1L);
    }
}
