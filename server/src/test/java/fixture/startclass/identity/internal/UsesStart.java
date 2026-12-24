package fixture.startclass.identity.internal;

import fixture.startclass.App;

/** Forbidden: a module uses the start class. */
public class UsesStart {
    public String run() {
        return App.name();
    }
}
