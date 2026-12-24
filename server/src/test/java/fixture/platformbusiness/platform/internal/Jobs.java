package fixture.platformbusiness.platform.internal;

import fixture.platformbusiness.identity.api.Users;

/** Forbidden: platform imports a business module (D-109). */
public class Jobs {
    public int run(Users users) {
        return users.count();
    }
}
