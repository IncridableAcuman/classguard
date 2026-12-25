package uz.classguard.migration;

/**
 * The migration command of the insecure-test build (SECURITY_ARCHITECTURE §2.2, AT-004): the normal migration
 * program, but it accepts only a database with the test mark. Own jar {@code classguard-insecure-test-migrate.jar}.
 */
public final class InsecureTestMigration {

    static final String REFUSAL = "database: this database has no test mark; the insecure-test migration runs only"
            + " on a test database";

    private InsecureTestMigration() {
    }

    public static void main(String[] arguments) {
        System.exit(run(arguments, System.out, System.err));
    }

    public static int run(String[] arguments, java.io.PrintStream out, java.io.PrintStream err) {
        return MigrationProgram.run(arguments, out, err, marked -> marked ? null : REFUSAL);
    }
}
