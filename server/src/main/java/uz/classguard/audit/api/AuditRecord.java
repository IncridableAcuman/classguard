package uz.classguard.audit.api;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Content of one audit record (FR-AUD-001, SRS §7.4, §7.5): actor, action, target, result, network address, request
 * number and named details. Position, time and chain value are set by the audit log when it stores the record. A
 * record never contains a password, token, key, session value or hash of a secret (FR-AUD-001/3): callers put only
 * the fields of the event list into {@code details}.
 *
 * @param requestId the request number of the server (NFR-OBS-001), or {@code null} for work without a request
 * @param networkAddress a literal IPv4 or IPv6 address, or {@code null}; stored in its canonical form
 * @param details named values; keys {@code [a-z][a-z0-9_]{0,39}}, values at most 500 characters
 */
public record AuditRecord(String requestId, ActorKind actorKind, UUID actorId, String actorName,
        String networkAddress, String action, AuditResult result, String targetKind, UUID targetId,
        String targetName, SortedMap<String, String> details) {

    private static final Pattern ACTION = Pattern.compile("[a-z]+(\\.[a-z_]+)+");
    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9_]{0,39}");
    private static final Pattern IPV4 = Pattern.compile(
            "((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)");
    private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

    public AuditRecord {
        Objects.requireNonNull(actorKind, "actorKind");
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(action, "action");
        if (!ACTION.matcher(action).matches() || action.length() > 64) {
            throw new IllegalArgumentException("audit action: not of the form area.event");
        }
        limit("requestId", requestId, 64);
        limit("actorName", actorName, 200);
        limit("targetKind", targetKind, 40);
        limit("targetName", targetName, 200);
        networkAddress = canonicalAddress(networkAddress);
        SortedMap<String, String> copy = new TreeMap<>();
        for (Map.Entry<String, String> entry : (details == null ? Map.<String, String>of() : details).entrySet()) {
            if (!KEY.matcher(entry.getKey()).matches()) {
                throw new IllegalArgumentException("audit detail: key not allowed");
            }
            Objects.requireNonNull(entry.getValue(), "audit detail value");
            limit("detail", entry.getValue(), 500);
            copy.put(entry.getKey(), entry.getValue());
        }
        details = Collections.unmodifiableSortedMap(copy);
    }

    private static void limit(String name, String value, int length) {
        if (value != null && value.length() > length) {
            throw new IllegalArgumentException("audit " + name + ": longer than " + length);
        }
    }

    /** Literal addresses only (no name lookup); IPv6 in the form of {@link InetAddress#getHostAddress()}. */
    private static String canonicalAddress(String address) {
        if (address == null) {
            return null;
        }
        if (IPV4.matcher(address).matches()) {
            return address;
        }
        if (address.indexOf(':') >= 0 && IPV6.matcher(address).matches()) {
            try {
                return InetAddress.getByName(address).getHostAddress();
            } catch (UnknownHostException e) {
                throw new IllegalArgumentException("audit network address: not a literal address");
            }
        }
        throw new IllegalArgumentException("audit network address: not a literal address");
    }

    /** Code of the actor kind as stored. */
    public String actorCode() {
        return actorKind.code();
    }

    /** Code of the result as stored. */
    public String resultCode() {
        return result.code();
    }
}
