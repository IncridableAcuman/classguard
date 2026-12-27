package uz.classguard.policy.internal;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The program entries of a rule set (map 9.2 to 9.4, D-257), normalized to lower case so that equal programs compare
 * equal and the agent gets one clear form.
 * <ul>
 * <li>A <b>program name</b> is the file name of the program, for example {@code steam.exe} or {@code minecraft}
 * (Linux): 1 to 100 letters, digits, spaces and {@code . _ - + ( ) &}, not starting or ending with a space or a dot.
 * It matches a running program of that file name in any folder.</li>
 * <li>A <b>folder</b> covers every program in it and its subfolders: a Windows path with a drive letter
 * ({@code C:\Games\}) or a Linux path ({@code /opt/games/}); a final separator is added. At most 250 characters, no
 * {@code ..} part, no wildcard, never a whole drive or the root.</li>
 * <li>Repeated entries are kept once, in the order of the first one; at most {@link #MAX_ENTRIES}.</li>
 * </ul>
 * A refused entry names the field {@code apps} and its position, starting at 1.
 */
final class AppEntries {

    static final int MAX_ENTRIES = 200;
    static final String MODE_OFF = "off";
    static final String MODE_BLOCK = "block";
    static final String MODE_ALLOW_ONLY = "allow_only";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_\\-+()&]([a-z0-9 ._\\-+()&]{0,98}[a-z0-9_\\-+()&])?");
    private static final Pattern WINDOWS_FOLDER = Pattern.compile("[a-z]:\\\\([^\\\\/:*?\"<>|\\x00-\\x1f]+\\\\)*");
    private static final Pattern LINUX_FOLDER = Pattern.compile("/([^/\\x00-\\x1f*?]+/)*");

    private AppEntries() {
    }

    /** The program rule mode: {@code off}, {@code block} or {@code allow_only}; anything else is 422 {@code appMode}. */
    static String mode(String value) {
        if (!MODE_OFF.equals(value) && !MODE_BLOCK.equals(value) && !MODE_ALLOW_ONLY.equals(value)) {
            throw new PolicyInvalid("appMode");
        }
        return value;
    }

    static List<String> entries(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        int position = 0;
        for (String value : values == null ? List.<String>of() : values) {
            position++;
            String entry = value == null ? null : entry(value);
            if (entry == null) {
                throw new PolicyInvalid("apps[" + position + "]");
            }
            result.add(entry);
        }
        if (result.size() > MAX_ENTRIES) {
            throw new PolicyInvalid("apps");
        }
        return List.copyOf(result);
    }

    /** The normalized entry, or {@code null} when it is neither a program name nor a folder. */
    static String entry(String value) {
        String v = value.strip().toLowerCase(Locale.ROOT);
        if (v.isEmpty() || v.length() > 250) {
            return null;
        }
        boolean windows = v.length() >= 2 && v.charAt(1) == ':';
        if (windows || v.startsWith("/")) {
            String sep = windows ? "\\" : "/";
            if (windows) {
                v = v.replace('/', '\\');
            }
            if (!v.endsWith(sep)) {
                v = v + sep;
            }
            if (v.length() > 250) {
                return null;
            }
            for (String part : v.split(Pattern.quote(sep))) {
                if (part.equals("..") || part.equals(".") || (!part.isEmpty() && !part.equals(part.strip()))) {
                    return null;
                }
            }
            if (v.contains(sep + sep) || v.equals("/") || v.length() == 3 && windows) {
                // A whole drive or the root would stop every program.
                return null;
            }
            return (windows ? WINDOWS_FOLDER : LINUX_FOLDER).matcher(v).matches() ? v : null;
        }
        return v.length() <= 100 && NAME.matcher(v).matches() ? v : null;
    }
}
