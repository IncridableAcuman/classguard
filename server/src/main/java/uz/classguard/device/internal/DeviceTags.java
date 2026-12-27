package uz.classguard.device.internal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import uz.classguard.organization.api.InvalidInput;

/**
 * Device tags (device map 5.16, D-248): free labels on a device. At most {@link #MAX_TAGS} per device, each 1 to
 * {@link #MAX_LENGTH} characters of letters, digits, space, {@code -}, {@code _} and {@code .}, starting with a letter
 * or digit; the same tag twice on one device is refused regardless of capital letters. Stored as {@code app.device.tags}
 * and written through {@link #SEPARATOR}, which no tag contains.
 */
public final class DeviceTags {

    public static final int MAX_TAGS = 10;
    public static final int MAX_LENGTH = 30;
    /** Joins the tags for {@code string_to_array} and {@code array_to_string}; never part of a tag. */
    static final String SEPARATOR = "|";
    private static final Pattern TAG = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]{0," + (MAX_LENGTH - 1) + "}");

    private DeviceTags() {
    }

    /**
     * The tags as stored: each trimmed with inner runs of spaces made one, in the given order.
     *
     * @throws InvalidInput {@code tags} for a missing list, too many tags, an invalid or repeated tag
     */
    public static List<String> normalize(List<String> tags) {
        if (tags == null || tags.size() > MAX_TAGS) {
            throw new InvalidInput("tags");
        }
        List<String> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String tag : tags) {
            if (tag == null) {
                throw new InvalidInput("tags");
            }
            String clean = tag.strip().replaceAll(" {2,}", " ");
            if (!TAG.matcher(clean).matches() || !seen.add(clean.toLowerCase(Locale.ROOT))) {
                throw new InvalidInput("tags");
            }
            result.add(clean);
        }
        return List.copyOf(result);
    }

    /**
     * A tag of a filter, compared regardless of capital letters.
     *
     * @throws InvalidInput {@code tag} for an invalid value
     */
    public static String filter(String tag) {
        String clean = tag.strip().replaceAll(" {2,}", " ");
        if (!TAG.matcher(clean).matches()) {
            throw new InvalidInput("tag");
        }
        return clean.toLowerCase(Locale.ROOT);
    }

    /** The stored value read back with {@code array_to_string(tags, '|')}. */
    static List<String> parse(String joined) {
        if (joined == null || joined.isEmpty()) {
            return List.of();
        }
        return List.of(joined.split(Pattern.quote(SEPARATOR)));
    }

    /** The value for {@code string_to_array(?, '|')}. */
    static String join(List<String> tags) {
        return String.join(SEPARATOR, tags);
    }
}
