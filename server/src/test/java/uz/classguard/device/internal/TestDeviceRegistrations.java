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

    /** With the subscription check of map section 17 (D-220). */
    public static DeviceRegistration licensed(AuditLog audit, uz.classguard.organization.api.Licensing licensing) {
        return new DeviceEnrollment(audit, licensing);
    }
}
