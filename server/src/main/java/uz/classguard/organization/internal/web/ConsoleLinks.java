package uz.classguard.organization.internal.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Links shown once in an answer (SRS §6.2: invitation links). In M1/M2 the console address is this server's own HTTPS
 * address with the host {@code localhost} and the port of the request, as in the {@code Origin} check; it becomes a
 * setting with the console. The secret is put after {@code #}, so a browser never sends it to a server, and it never
 * appears in a request line, an access log or a {@code Referer}.
 */
final class ConsoleLinks {

    private ConsoleLinks() {
    }

    static String invitation(HttpServletRequest request, String token) {
        return "https://localhost:" + request.getLocalPort() + "/invitation#" + token;
    }
}
