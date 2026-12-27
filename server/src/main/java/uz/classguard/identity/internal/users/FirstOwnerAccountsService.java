package uz.classguard.identity.internal.users;

import org.springframework.stereotype.Service;
import uz.classguard.organization.api.FirstOwnerAccounts;
import uz.classguard.organization.api.InvitationToken;

/** {@link FirstOwnerAccounts} by {@link UserAdministration#acceptFirstOwner} (D-232). */
@Service
class FirstOwnerAccountsService implements FirstOwnerAccounts {

    private final UserAdministration users;

    FirstOwnerAccountsService(UserAdministration users) {
        this.users = users;
    }

    @Override
    public Outcome issue(InvitationToken token, String ownerName, String requestId, String networkAddress) {
        return switch (users.acceptFirstOwner(token.reveal(), ownerName, requestId, networkAddress)) {
            case UserAdministration.FirstOwner.Issued issued -> new Outcome.Issued(issued.temporaryPassword());
            case UserAdministration.FirstOwner.Busy busy -> new Outcome.Busy();
            case UserAdministration.FirstOwner.Refused refused -> new Outcome.Refused();
        };
    }
}
