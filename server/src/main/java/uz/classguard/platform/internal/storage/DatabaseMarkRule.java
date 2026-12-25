package uz.classguard.platform.internal.storage;

/**
 * What the program accepts of the test mark of its database (SECURITY_ARCHITECTURE §2.2, AT-004). The normal program
 * has only {@link #NORMAL}: it refuses a marked database. The rule that requires the mark exists only in the separate
 * insecure-test build.
 */
interface DatabaseMarkRule {

    /** The normal program: a database with the test mark is refused. */
    DatabaseMarkRule NORMAL = marked -> marked ? TestMark.NORMAL_REFUSAL : null;

    /** The refusal for a database with ({@code true}) or without the mark, or {@code null} to accept it. */
    String refusal(boolean marked);
}
