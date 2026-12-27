package uz.classguard.organization.api;

/**
 * The first owner account of a new organization (D-232), given by the identity module: the open first-owner invitation
 * that {@link OrganizationCreation} leaves is accepted at once inside the server with a one-time password, which the
 * Platform Operator hands over and the owner replaces at the first sign-in. The organization module knows only this
 * interface, so it needs no dependency on identity.
 */
public interface FirstOwnerAccounts {

    Outcome issue(InvitationToken token, String ownerName, String requestId, String networkAddress);

    sealed interface Outcome {
        /** The owner account exists; the password is shown once. {@code toString()} hides it. */
        record Issued(String temporaryPassword) implements Outcome {
            @Override
            public String toString() {
                return "Issued[temporaryPassword=hidden]";
            }
        }

        /** The password gate is full: the organization exists, its owner invitation stays open. */
        record Busy() implements Outcome {
        }

        /** The invitation could not be used (should not happen right after the creation). */
        record Refused() implements Outcome {
        }
    }
}
