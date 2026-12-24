package fixture.newmodule.device.internal;

import fixture.newmodule.identity.api.Users;
import fixture.newmodule.organization.api.Organizations;

/**
 * device has no hand-written rule: its rules come from the approved list. device to organization is
 * approved; device to identity is not.
 */
public class Devices {
    public String run(Organizations organizations, Users users) {
        return organizations.name() + users.count();
    }
}
