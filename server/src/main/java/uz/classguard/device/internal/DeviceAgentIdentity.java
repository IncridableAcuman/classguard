package uz.classguard.device.internal;

import java.security.PublicKey;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import uz.classguard.device.api.AgentIdentity;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Row;
import uz.classguard.platform.api.Storage;
import uz.classguard.platform.api.StorageSession;

/** {@link AgentIdentity} on the device tables; the same checks as {@link DeviceHeartbeat}. */
public class DeviceAgentIdentity implements AgentIdentity {

    private static final Set<String> LIVE = Set.of("pending", "active");

    private final Storage storage;

    public DeviceAgentIdentity(Storage storage) {
        this.storage = storage;
    }

    @Override
    public Optional<Claim> claim(Object connectionCertificates) {
        Optional<PublicKey> key = DeviceKeys.fromConnection(connectionCertificates);
        if (key.isEmpty()) {
            return Optional.empty();
        }
        String fingerprint = DeviceKeys.fingerprint(key.get());
        return storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT organization_id, device_id FROM lookup.device_credential(?)", fingerprint))
                .map(r -> new Claim(new OrganizationId(r.getUuid("organization_id")), r.getUuid("device_id"),
                        fingerprint));
    }

    @Override
    public Check check(StorageSession s, Claim claim, boolean forUpdate) {
        String organizationState = s.queryOne("SELECT state FROM app.organization WHERE id = ?", claim.organization())
                .map(r -> r.getString("state")).orElse("unknown");
        if (!"active".equals(organizationState)) {
            return new Check.Suspended();
        }
        Optional<Row> locked = s.queryOne("SELECT name, state, suspected_copy FROM app.device WHERE id = ?"
                + (forUpdate ? " FOR UPDATE" : " FOR SHARE"), claim.device());
        if (locked.isEmpty() || !LIVE.contains(locked.get().getString("state"))) {
            return new Check.Refused();
        }
        Instant now = s.queryOne("SELECT now() AS now").map(r -> r.getInstant("now"))
                .orElseThrow(() -> new IllegalStateException("agent identity: no database time"));
        boolean credential = s.queryOne("SELECT id FROM app.device_credential WHERE device_id = ? AND fingerprint = ?"
                + " AND ended_at IS NULL AND started_at > ?", claim.device(), claim.fingerprint(),
                now.minus(DeviceRegistration.CREDENTIAL_LIFETIME)).isPresent();
        if (!credential) {
            return new Check.Refused();
        }
        return new Check.Valid(claim.device(), locked.get().getString("name"), locked.get().getString("state"),
                Boolean.TRUE.equals(locked.get().getBoolean("suspected_copy")));
    }
}
