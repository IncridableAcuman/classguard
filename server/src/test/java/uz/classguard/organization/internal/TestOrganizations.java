package uz.classguard.organization.internal;

import uz.classguard.audit.api.AuditLog;
import uz.classguard.organization.api.OrganizationCreation;
import uz.classguard.platform.api.Storage;

/** The real creation of organizations for tests of other packages. */
public final class TestOrganizations {

    private TestOrganizations() {
    }

    public static OrganizationCreation creation(Storage storage, AuditLog audit) {
        return new OrganizationCreationService(storage, audit);
    }

    public static uz.classguard.organization.api.Invitations invitations() {
        return new InvitationService();
    }

    public static uz.classguard.organization.api.OrganizationDirectory directory() {
        return new JdbcOrganizationDirectory();
    }
}
