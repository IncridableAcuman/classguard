package uz.classguard.operatorsetup;

/**
 * The operator setup command of the insecure-test build (SECURITY_ARCHITECTURE §2.2, AT-004): the normal command, but
 * it accepts only a database with the test mark. Own jar {@code classguard-insecure-test-operator-setup.jar}.
 */
public final class InsecureTestOperatorSetup {

    static final String REFUSAL = "this database has no test mark; the insecure-test operator setup runs only on a"
            + " test database";

    private InsecureTestOperatorSetup() {
    }

    public static void main(String[] arguments) {
        System.exit(run(arguments, System.out, System.err));
    }

    public static int run(String[] arguments, java.io.PrintStream out, java.io.PrintStream err) {
        return OperatorSetupProgram.run(arguments, out, err, marked -> marked ? null : REFUSAL);
    }
}
