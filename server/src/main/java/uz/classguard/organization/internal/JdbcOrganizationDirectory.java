package uz.classguard.organization.internal;

import java.util.Optional;
import org.springframework.stereotype.Component;
import uz.classguard.organization.api.OrganizationDirectory;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.StorageSession;

@Component
class JdbcOrganizationDirectory implements OrganizationDirectory {

    @Override
    public Optional<OrganizationSummary> current(StorageSession session) {
        OrganizationId organization = session.organization()
                .orElseThrow(() -> new IllegalStateException("organization directory: platform context"));
        return session.queryOne("SELECT display_name, sign_in_name, state, kind FROM app.organization WHERE id = ?",
                organization).map(r -> new OrganizationSummary(organization, r.getString("display_name"),
                        r.getString("sign_in_name"), "active".equals(r.getString("state")), r.getString("kind")));
    }

    @Override
    public Optional<RecoveryContact> recoveryContact(StorageSession session) {
        OrganizationId organization = session.organization()
                .orElseThrow(() -> new IllegalStateException("organization directory: platform context"));
        return session.queryOne("SELECT recovery_contact, recovery_contact_changed_at FROM app.organization"
                + " WHERE id = ? AND recovery_contact IS NOT NULL", organization).map(r -> {
                    java.time.Instant changed = r.getInstant("recovery_contact_changed_at");
                    return new RecoveryContact(r.getString("recovery_contact"),
                            changed == null ? null : changed.plus(OrganizationSettings.CONTACT_DELAY));
                });
    }
}
