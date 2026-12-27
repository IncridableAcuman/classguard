package uz.classguard.platform.api;

import java.time.Instant;
import java.util.List;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;

/**
 * One report of the catalog (map section 15). A business module implements it for its own data, and the report
 * routes collect every implementation, so no module reaches another (BACKEND_ARCHITECTURE §2: an interface of the
 * platform implemented by the modules). A report shows only what its permission allows and, for a reader limited to
 * rooms (D-186), only what the reader reaches. Values are display texts; device values may be false and are shown
 * as plain text only.
 */
public interface ReportSource {

    /** Stable identifier, lower case words joined by hyphens, for example {@code devices}. */
    String id();

    /** The English title; audit records store it, and people see it through {@code ServerText.of}. */
    String title();

    /** The English description, translated like the title. */
    String description();

    /** The permission a reader needs. */
    String permission();

    /** Whether the report covers a period ({@code from} to {@code to}); otherwise it shows the state now. */
    boolean periodic();

    /**
     * Builds the report for the reader; {@code from} and {@code to} are null for a report of the state now. Section
     * titles, column names and fixed cell texts are written in {@code language} (D-236: {@code uz}, {@code ru} or
     * {@code en}); data such as names, versions and times stays as it is.
     */
    List<Section> build(ConsolePrincipal reader, Instant from, Instant to, String language);

    /** One table of a report: its title, column names and rows of display texts ({@code null} for no value). */
    record Section(String title, List<String> columns, List<List<String>> rows) {
        public Section {
            columns = List.copyOf(columns);
            rows = rows.stream().map(r -> java.util.Collections.unmodifiableList(new java.util.ArrayList<>(r)))
                    .toList();
        }
    }
}
