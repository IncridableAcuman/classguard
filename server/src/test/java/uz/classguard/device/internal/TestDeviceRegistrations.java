package uz.classguard.device.internal;

import uz.classguard.audit.api.AuditLog;
import uz.classguard.device.api.DeviceRegistration;

/** The real device registration for tests of other modules, which cannot see the inner class. */
public final class TestDeviceRegistrations {

    private TestDeviceRegistrations() {
    }

    public static DeviceRegistration real(AuditLog audit) {
        return new DeviceEnrollment(audit);
    }
}
