package fixture.apileak.audit.api;

import fixture.apileak.audit.internal.Row;

/** Forbidden: the api exposes an internal type. */
public interface Records {
    Row latest();
}
