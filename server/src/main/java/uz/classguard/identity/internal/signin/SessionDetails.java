package uz.classguard.identity.internal.signin;

/** The network address and browser description that a new session keeps (D-184); values that do not fit are left out. */
public final class SessionDetails {

    private SessionDetails() {
    }

    public static String address(SignInCompletion.PasswordAccepted accepted) {
        return address(accepted.attempt().networkAddress());
    }

    public static String address(String networkAddress) {
        return networkAddress == null || networkAddress.length() < 2 || networkAddress.length() > 45 ? null
                : networkAddress;
    }

    public static String browser(SignInCompletion.PasswordAccepted accepted) {
        return browser(accepted.attempt().userAgent());
    }

    public static String browser(String userAgent) {
        String summary = BrowserSummary.of(userAgent);
        return summary == null || summary.length() > 80 ? null : summary;
    }
}
