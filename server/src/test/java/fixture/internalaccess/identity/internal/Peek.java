package fixture.internalaccess.identity.internal;

import fixture.internalaccess.audit.internal.AuditStore;

/** Forbidden: identity reaches the internal package of audit. */
public class Peek {
    public void run() {
        new AuditStore().write();
    }
}
