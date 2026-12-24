package fixture.undrawn.organization.internal;

import fixture.undrawn.identity.api.Users;

/** Forbidden: organization to identity is not an approved arrow. */
public class Bad {
    public int run(Users users) {
        return users.count();
    }
}
