package fixture.transitive.policy.internal;

import fixture.transitive.organization.api.Organizations;

/** Forbidden: policy reaches organization only through device (transitive). */
public class Effective {
    public String run(Organizations organizations) {
        return organizations.name();
    }
}
