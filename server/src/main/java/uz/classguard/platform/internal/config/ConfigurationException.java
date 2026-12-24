package uz.classguard.platform.internal.config;

import java.io.Serial;
import java.util.List;

/** The start is refused. The message lists keys and reasons, never values (M1 part 2). */
public final class ConfigurationException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Not serialized; the message keeps the same text. */
    private final transient List<String> problems;

    public ConfigurationException(List<String> problems) {
        super("ClassGuard configuration refused: " + String.join("; ", problems), null, false, false);
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
