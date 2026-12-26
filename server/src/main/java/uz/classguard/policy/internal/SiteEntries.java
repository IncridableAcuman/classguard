package uz.classguard.policy.internal;

import java.net.IDN;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The entries of a website rule set (classroom track C-2), normalized so that equal sites compare equal and the agent
 * gets one clear form.
 * <ul>
 * <li>A <b>domain</b> covers itself and all its subdomains: {@code youtube.com} also blocks {@code m.youtube.com}.
 * Accepted input: {@code YouTube.com}, {@code *.youtube.com}, {@code https://youtube.com/}, {@code www.youtube.com}
 * stays as written (it covers only that name and its subdomains). Stored in lower case, internationalized names as
 * ASCII ({@code IDN}); at least two labels of 1 to 63 letters, digits or hyphens (not at an end), at most 253
 * characters; a top label of letters (or {@code xn--}); no address made of numbers; no name with a character that
 * IDNA2003 and the browsers' UTS-46 map differently ({@code ß}, {@code ς}, zero width joiner and non-joiner).</li>
 * <li>A <b>page</b> is one address: host and path, with the query if given, without scheme and fragment, for example
 * {@code youtube.com/watch?v=abc}. A path of only {@code /} is a domain, not a page. At most 2,000 characters.</li>
 * <li>Repeated entries are kept once, in the order of the first one; at most 1,000 entries together.</li>
 * </ul>
 * Every refused entry names its field ({@code domains} or {@code pages}) and its position, starting at 1.
 */
final class SiteEntries {

    static final int MAX_ENTRIES = 1000;
    static final int MAX_PAGE = 2000;
    private static final Pattern LABEL = Pattern.compile("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?");
    private static final Pattern TOP = Pattern.compile("[a-z]{2,63}|xn--[a-z0-9-]{1,59}");
    private static final Pattern PATH = Pattern.compile("[\\x21-\\x7e]*");
    /** Sharp s, final sigma, zero width non-joiner and joiner: mapped differently by IDNA2003 and UTS-46. */
    private static final String DEVIATIONS = "\u00df\u03c2\u200c\u200d";

    private SiteEntries() {
    }

    /** 422 naming the field and the position (1-based) of the first refused value, for example {@code pages[2]}. */
    private static PolicyInvalid refused(String field, int position) {
        return new PolicyInvalid(field + "[" + position + "]");
    }

    static List<String> domains(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        int position = 0;
        for (String value : values == null ? List.<String>of() : values) {
            position++;
            String domain = value == null ? null : domain(value);
            if (domain == null) {
                throw refused("domains", position);
            }
            result.add(domain);
        }
        return List.copyOf(result);
    }

    static List<String> pages(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        int position = 0;
        for (String value : values == null ? List.<String>of() : values) {
            position++;
            String page = value == null ? null : page(value);
            if (page == null) {
                throw refused("pages", position);
            }
            result.add(page);
        }
        return List.copyOf(result);
    }

    static void checkTotal(List<String> domains, List<String> pages) {
        if (domains.size() + pages.size() > MAX_ENTRIES) {
            throw refused(domains.size() > MAX_ENTRIES ? "domains" : "pages", MAX_ENTRIES + 1);
        }
    }

    /** The normalized domain, or {@code null}. */
    static String domain(String value) {
        String v = value.strip().toLowerCase(Locale.ROOT);
        v = stripScheme(v);
        int slash = v.indexOf('/');
        if (slash >= 0) {
            // "youtube.com/" is a domain; anything after the slash makes it a page, not a domain.
            if (slash != v.length() - 1) {
                return null;
            }
            v = v.substring(0, slash);
        }
        if (v.startsWith("*.")) {
            v = v.substring(2);
        }
        if (v.endsWith(".")) {
            v = v.substring(0, v.length() - 1);
        }
        return host(v);
    }

    /** The normalized page (host and path, with the query), or {@code null}. */
    static String page(String value) {
        String v = value.strip();
        if (v.length() > MAX_PAGE + 8 || v.isEmpty()) {
            return null;
        }
        v = stripScheme(v);
        int hash = v.indexOf('#');
        if (hash >= 0) {
            v = v.substring(0, hash);
        }
        int slash = v.indexOf('/');
        int question = v.indexOf('?');
        int end = slash < 0 ? question : (question < 0 ? slash : Math.min(slash, question));
        if (end < 0) {
            return null;
        }
        String host = host(v.substring(0, end).toLowerCase(Locale.ROOT));
        String rest = v.substring(end);
        if (host == null || rest.equals("/") || rest.isEmpty() || !PATH.matcher(rest).matches()) {
            return null;
        }
        if (rest.startsWith("?")) {
            rest = "/" + rest;
        }
        String page = host + rest;
        return page.length() > MAX_PAGE ? null : page;
    }

    private static String stripScheme(String v) {
        String lower = v.toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://")) {
            return v.substring(8);
        }
        if (lower.startsWith("http://")) {
            return v.substring(7);
        }
        return v;
    }

    private static String host(String v) {
        if (v.isEmpty() || v.length() > 253 || v.contains("@") || v.contains(":")) {
            return null;
        }
        // java.net.IDN follows IDNA2003, browsers UTS-46/IDNA2008. For the deviation characters the two give other
        // names (faß.de: fass.de against xn--fa-hia.de), so a rule would hit the wrong site: such names are refused.
        if (v.chars().anyMatch(c -> DEVIATIONS.indexOf(c) >= 0)) {
            return null;
        }
        String ascii;
        try {
            ascii = IDN.toASCII(v, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (ascii.isEmpty() || ascii.length() > 253) {
            return null;
        }
        String[] labels = ascii.split("\\.", -1);
        if (labels.length < 2) {
            return null;
        }
        List<String> checked = new ArrayList<>();
        for (String label : labels) {
            if (!LABEL.matcher(label).matches()) {
                return null;
            }
            checked.add(label);
        }
        if (!TOP.matcher(checked.get(checked.size() - 1)).matches()) {
            return null;
        }
        return ascii;
    }
}
