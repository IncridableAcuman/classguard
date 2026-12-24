package uz.classguard.platform.internal.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Part 3 (C-19, P3-15): the check sees whether the process could use a Docker socket. */
class DockerAccessCheckTest {

    @Test
    void detectsAWritableSocketPath(@TempDir Path dir) throws Exception {
        Path socket = Files.createFile(dir.resolve("docker.sock"));
        assertThat(DockerAccessCheck.reachable(List.of(dir.resolve("absent"), socket))).isTrue();
        Files.setPosixFilePermissions(socket, PosixFilePermissions.fromString("r--------"));
        assertThat(DockerAccessCheck.reachable(List.of(socket))).isFalse();
        assertThat(DockerAccessCheck.reachable(List.of(dir.resolve("absent")))).isFalse();
    }
}
