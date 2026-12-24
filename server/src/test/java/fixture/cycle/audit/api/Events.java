package fixture.cycle.audit.api;

import fixture.cycle.platform.api.Jobs;

/** Part of a cycle: audit uses platform (permitted) ... */
public interface Events {
    Jobs jobs();
}
