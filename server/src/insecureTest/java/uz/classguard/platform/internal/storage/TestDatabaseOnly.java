package uz.classguard.platform.internal.storage;

import org.springframework.context.support.GenericApplicationContext;

/**
 * Insecure-test build only (SECURITY_ARCHITECTURE §2.2, AT-004): the program starts only on a database with the test
 * mark. Replaces the rule of the normal program as the primary one.
 */
public final class TestDatabaseOnly {

    public static final String REFUSAL = "database: this database has no test mark; the insecure-test build starts"
            + " only on a test database";

    private TestDatabaseOnly() {
    }

    public static void register(GenericApplicationContext context) {
        context.registerBean("testDatabaseOnly", DatabaseMarkRule.class,
                () -> marked -> marked ? null : REFUSAL, definition -> definition.setPrimary(true));
    }
}
