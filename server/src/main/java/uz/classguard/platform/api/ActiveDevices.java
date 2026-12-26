package uz.classguard.platform.api;

/**
 * Map section 17 (D-218): the number of computers of the organization of the session that count against the device
 * limit of its subscription, that is waiting ({@code pending}) or {@code active}. The device module provides it; the
 * organization module, which keeps subscriptions and may not use the device module, reads it through platform.
 */
public interface ActiveDevices {

    /** Counted in the organization context of {@code session}. */
    long count(StorageSession session);
}
