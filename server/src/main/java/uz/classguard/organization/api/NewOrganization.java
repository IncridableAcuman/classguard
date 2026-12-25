package uz.classguard.organization.api;

/**
 * The typed input of FR-ORG-001 as it came in, not yet checked. {@link #toString()} shows no value: the record holds
 * personal data and the recovery contact.
 *
 * @param recoveryContact the contact for recovery, or {@code null} when none is given
 */
public record NewOrganization(String displayName, String signInName, String ownerEmail, String recoveryContact) {

    @Override
    public String toString() {
        return "NewOrganization[values hidden]";
    }
}
