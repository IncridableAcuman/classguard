package uz.classguard.device.internal;

import java.util.Collections;

/** SQL text helpers shared by the device services. */
final class DeviceSql {

    /** Most values one {@code IN (...)} list takes; longer lists are read in parts. */
    static final int IN_LIST = 1000;

    private DeviceSql() {
    }

    /** {@code n} comma-separated parameter marks for an {@code IN (...)} list. */
    static String placeholders(int n) {
        return String.join(", ", Collections.nCopies(n, "?"));
    }
}
