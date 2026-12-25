package uz.classguard.retention;

/**
 * The retention command of the insecure-test build (SECURITY_ARCHITECTURE §2.2, AT-004): the normal retention
 * program, but it accepts only a database with the test mark. Own jar {@code classguard-insecure-test-retention.jar}.
 */
public final class InsecureTestRetention {

    static final String REFUSAL = "this database has no test mark; the insecure-test retention runs only on a test"
            + " database";

    private InsecureTestRetention() {
    }

    public static void main(String[] arguments) {
        System.exit(run(arguments, System.out, System.err));
    }

    public static int run(String[] arguments, java.io.PrintStream out, java.io.PrintStream err) {
        return RetentionProgram.run(arguments, out, err, marked -> marked ? null : REFUSAL);
    }
}
