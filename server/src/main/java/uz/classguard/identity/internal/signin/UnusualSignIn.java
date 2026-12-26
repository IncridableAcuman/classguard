package uz.classguard.identity.internal.signin;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import uz.classguard.audit.api.ActorKind;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.api.AuditRecord;
import uz.classguard.audit.api.AuditResult;
import uz.classguard.identity.internal.notice.SecurityNotices;
import uz.classguard.platform.api.StorageSession;

/**
 * Unusual sign-in (D-183): a complete sign-in of a user from a browser that is not a known browser of the account
 * <b>and</b> from a network (IPv4 /24, IPv6 /64) not used in a successful sign-in of the account in the last 90 days.
 * It is recorded ({@code access.unusual_sign_in}) and gives a notice to the user and to every active owner. The first
 * sign-in of an account is not unusual, and detection never refuses or delays a sign-in. Operators are not checked.
 */
final class UnusualSignIn {

    static final Duration NETWORK_MEMORY = Duration.ofDays(90);

    private UnusualSignIn() {
    }

    /** Runs in the transaction that opens the session; records the network of this sign-in. */
    static void check(StorageSession s, AuditLog audit, SignInCompletion.PasswordAccepted accepted, String browser,
            Instant now) {
        String network = network(accepted.attempt().networkAddress());
        if (network == null) {
            return;
        }
        boolean firstSignIn = s.queryOne("SELECT 1 AS one FROM app.user_sign_in_network WHERE user_id = ? LIMIT 1",
                accepted.user()).isEmpty();
        boolean knownNetwork = s.queryOne("SELECT 1 AS one FROM app.user_sign_in_network WHERE user_id = ?"
                + " AND network = ? AND last_seen_at > ?", accepted.user(), network, now.minus(NETWORK_MEMORY))
                .isPresent();
        s.update("INSERT INTO app.user_sign_in_network (organization_id, user_id, network, last_seen_at)"
                + " VALUES (?, ?, ?, ?) ON CONFLICT (organization_id, user_id, network)"
                + " DO UPDATE SET last_seen_at = greatest(app.user_sign_in_network.last_seen_at, excluded.last_seen_at)",
                accepted.organization(), accepted.user(), network, now);
        if (firstSignIn || knownNetwork || accepted.knownBrowser() != null) {
            return;
        }
        String email = s.queryOne("SELECT email FROM app.user_account WHERE id = ?", accepted.user())
                .map(r -> r.getString("email")).orElse(null);
        TreeMap<String, String> details = new TreeMap<>();
        details.put("network", network);
        if (browser != null) {
            details.put("browser", browser);
        }
        audit.recordInOrganization(s, new AuditRecord(accepted.attempt().requestId(), ActorKind.USER,
                accepted.user(), null, accepted.attempt().networkAddress(), "access.unusual_sign_in",
                AuditResult.SUCCESS, "user", accepted.user(), email, details));
        List<UUID> told = new ArrayList<>(SecurityNotices.activeOwners(s));
        told.add(0, accepted.user());
        TreeMap<String, String> notice = new TreeMap<>(details);
        notice.put("user_id", accepted.user().toString());
        if (email != null) {
            notice.put("email", email);
        }
        SecurityNotices.add(s, accepted.organization(), told, SecurityNotices.UNUSUAL_SIGN_IN, notice, now);
    }

    /** IPv4 /24 or IPv6 /64 of a literal address, e.g. {@code 192.0.2.0/24}; null for anything else. */
    static String network(String address) {
        if (address == null || address.isEmpty() || address.length() > 45 || !address.matches("[0-9A-Fa-f:.]+")) {
            return null;
        }
        try {
            byte[] bytes = InetAddress.getByName(address).getAddress();
            if (bytes.length == 4) {
                return (bytes[0] & 0xff) + "." + (bytes[1] & 0xff) + "." + (bytes[2] & 0xff) + ".0/24";
            }
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 8; i += 2) {
                out.append(Integer.toHexString(((bytes[i] & 0xff) << 8) | (bytes[i + 1] & 0xff))).append(':');
            }
            return out.append(":/64").toString();
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
