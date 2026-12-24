package uz.classguard.platform.internal.runtime;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The server never uses Docker; rights on the Docker socket equal root rights (C-19, P3-15). This check
 * warns when the server process could use the socket, which means it runs as a user with Docker rights.
 * It does not refuse the start: the separate server user (DK-A) needs a decision and an administrator.
 */
public final class DockerAccessCheck {

    private static final Logger LOG = LoggerFactory.getLogger(DockerAccessCheck.class);
    static final List<Path> SOCKETS = List.of(Path.of("/var/run/docker.sock"), Path.of("/run/docker.sock"));

    private DockerAccessCheck() {
    }

    public static void warnIfReachable() {
        if (reachable(SOCKETS)) {
            LOG.warn("The server process can use the Docker socket. Docker rights are equal to root rights:"
                    + " run the server as a user without Docker and sudo rights (P3-15, C-19).");
        }
    }

    static boolean reachable(List<Path> sockets) {
        return sockets.stream().anyMatch(socket -> Files.exists(socket) && Files.isWritable(socket));
    }
}
