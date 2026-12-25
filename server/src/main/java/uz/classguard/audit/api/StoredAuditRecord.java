package uz.classguard.audit.api;

import java.time.Instant;
import java.util.UUID;

/** Identity, position, time and chain value given to a record when it was stored. */
public record StoredAuditRecord(UUID id, long position, Instant storedAt, String chainValue) {
}
