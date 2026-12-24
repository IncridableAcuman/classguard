package fixture.cycle.platform.api;

import fixture.cycle.audit.api.Events;

/** ... and platform uses audit back (forbidden): a cycle. */
public interface Jobs {
    Events events();
}
