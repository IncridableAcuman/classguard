package fixture.ok.identity.internal;

import fixture.ok.audit.api.AuditLog;
import fixture.ok.organization.api.Organizations;
import fixture.ok.platform.api.Clock;

/** Permitted: identity uses the api of organization, audit and platform (D-107, D-108). */
public class SignIn {
    private final AuditLog log;
    private final Organizations organizations;
    private final Clock clock;

    public SignIn(AuditLog log, Organizations organizations, Clock clock) {
        this.log = log;
        this.organizations = organizations;
        this.clock = clock;
    }

    public void run(String organization) {
        if (organizations.active(organization)) {
            log.add("sign-in " + clock.now());
        }
    }
}
