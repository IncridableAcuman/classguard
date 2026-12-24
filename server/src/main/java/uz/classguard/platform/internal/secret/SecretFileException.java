package uz.classguard.platform.internal.secret;

import java.io.Serial;

/** A secret file was refused. The message names the configuration key and the reason, never a value. */
public final class SecretFileException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String key;
    private final String reason;

    public SecretFileException(String key, String reason) {
        super(key + ": " + reason, null, false, false);
        this.key = key;
        this.reason = reason;
    }

    public String key() {
        return key;
    }

    public String reason() {
        return reason;
    }
}
