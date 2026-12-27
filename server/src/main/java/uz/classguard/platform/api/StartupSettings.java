package uz.classguard.platform.api;

import java.util.List;

/**
 * The settings this server was started with (map 18.1, D-268), for the Platform Operator to read in the console. They
 * change only in the server's settings file and take effect at the next start. A secret file is shown only as set or
 * not set, never with its path; every other value as written.
 */
public interface StartupSettings {

    /** One setting: its key, its value (null when not set, or for a secret), and whether it names a secret file. */
    record Entry(String key, String value, boolean set, boolean secret) {
    }

    List<Entry> entries();

    StartupSettings NONE = List::of;
}
