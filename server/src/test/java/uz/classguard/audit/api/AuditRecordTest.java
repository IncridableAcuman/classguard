package uz.classguard.audit.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Checks of the content of an audit record before it is stored. */
class AuditRecordTest {

    static AuditRecord record(String action, String address, TreeMap<String, String> details) {
        return new AuditRecord(null, ActorKind.SYSTEM, null, null, address, action, AuditResult.SUCCESS, null, null,
                null, details);
    }

    @Test
    void acceptsAreaEventActionsAndCanonicalAddresses() {
        assertThat(record("organization.created", "192.0.2.10", null).networkAddress()).isEqualTo("192.0.2.10");
        assertThat(record("organization.created", "::1", null).networkAddress()).isEqualTo("0:0:0:0:0:0:0:1");
        assertThat(record("organization.created", "2001:DB8::1", null).networkAddress())
                .isEqualTo("2001:db8:0:0:0:0:0:1");
        assertThat(record("organization.created", null, null).details()).isEmpty();
    }

    @Test
    void refusesMalformedActionsAddressesAndDetails() {
        for (String action : new String[] {"created", "Organization.created", "organization.", "a.b;drop"}) {
            assertThatThrownBy(() -> record(action, null, null)).as(action)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (String address : new String[] {"example.org", "localhost", "256.1.1.1", "1.2.3", "::g"}) {
            assertThatThrownBy(() -> record("a.b", address, null)).as(address)
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("literal address");
        }
        TreeMap<String, String> badKey = new TreeMap<>();
        badKey.put("Password", "x");
        assertThatThrownBy(() -> record("a.b", null, badKey)).isInstanceOf(IllegalArgumentException.class);
        TreeMap<String, String> longValue = new TreeMap<>();
        longValue.put("note", "x".repeat(501));
        assertThatThrownBy(() -> record("a.b", null, longValue)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void detailsAreACopyThatCannotBeChanged() {
        TreeMap<String, String> details = new TreeMap<>();
        details.put("display_name", "School");
        AuditRecord record = record("organization.created", null, details);
        details.put("display_name", "changed");
        assertThat(record.details()).containsEntry("display_name", "School");
        assertThatThrownBy(() -> record.details().put("x", "y")).isInstanceOf(UnsupportedOperationException.class);
    }
}
