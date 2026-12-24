package fixture.storageleak.platform.api;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Violates part 3: an API type exposes a Spring JDBC type. */
public interface LeakyStorage {
    JdbcClient client();
}
