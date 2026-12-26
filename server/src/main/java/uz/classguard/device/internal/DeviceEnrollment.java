package uz.classguard.device.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import uz.classguard.device.api.DeviceRegistration;
import uz.classguard.platform.api.StorageSession;

/**
 * The only writer of new devices and credentials (FR-DEV-002, D-110 A). Called by enrollment inside its transaction,
 * after the token row is locked; the table checks repeat every limit, and the fingerprint is unique on the platform
 * (AC-05.3: a second use of one key fails with a conflict).
 */
final class DeviceEnrollment implements DeviceRegistration {

    @Override
    public Enrolled register(StorageSession session, Facts facts, String fingerprint, Instant now) {
        requireOrganization(session);
        if (DeviceRegistration.checkFacts(facts).isPresent() || fingerprint == null
                || !fingerprint.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("device registration: invalid facts");
        }
        UUID device = UUID.randomUUID();
        Instant expires = now.plus(CREDENTIAL_LIFETIME);
        session.update("INSERT INTO app.device (organization_id, id, name, os, os_version, agent_version, state,"
                + " ownership, created_at, suspected_copy, revision) VALUES (?, ?, ?, ?, ?, ?, 'pending', 'corporate',"
                + " ?, false, 1)", session.organization().get(), device, facts.name(), facts.os(), facts.osVersion(),
                facts.agentVersion(), now);
        session.update("INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint,"
                + " key_protection, started_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                session.organization().get(), UUID.randomUUID(), device, fingerprint, facts.keyProtection(), now,
                expires);
        session.update("INSERT INTO app.device_event (organization_id, id, device_id, occurred_at, type, summary)"
                + " VALUES (?, ?, ?, ?, 'enrolled', ?)", session.organization().get(), UUID.randomUUID(), device, now,
                "Enrolled by the agent with an enrollment token; pending until the first heartbeat.");
        return new Enrolled(device, facts.name(), fingerprint, expires);
    }

    @Override
    public Optional<Existing> find(StorageSession session, UUID deviceId) {
        requireOrganization(session);
        return session.queryOne("SELECT d.id, d.name, d.state, c.fingerprint, c.expires_at, c.ended_at"
                + " FROM app.device d LEFT JOIN app.device_credential c ON c.organization_id = d.organization_id"
                + " AND c.device_id = d.id WHERE d.id = ? ORDER BY c.started_at DESC NULLS LAST, c.id LIMIT 1",
                deviceId).map(r -> new Existing(r.getUuid("id"), r.getString("name"), r.getString("state"),
                        r.getString("fingerprint"), r.getInstant("expires_at"), r.getInstant("ended_at") != null));
    }

    private static void requireOrganization(StorageSession session) {
        if (session.organization().isEmpty()) {
            throw new IllegalStateException("device registration: only in an organization context");
        }
    }
}
