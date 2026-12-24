package uz.classguard.platform.internal.secret;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * Checks and reads secret files of the server and of Liquibase (D-105, D-113).
 *
 * <p>The start is refused when the file or its directory gives any right to group or others, when the
 * owner of the file is not the user that runs the program, or when the file or any directory on its path is
 * a symbolic link. There is no exception for root. Messages name the configuration key and the reason,
 * never the path or the content.
 */
public final class SecretFilePolicy {

    /** Largest accepted secret file; a secret is short. */
    static final int MAX_SIZE = 4096;

    private static final Set<PosixFilePermission> GROUP_OR_OTHERS = EnumSet.of(
            PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_WRITE, PosixFilePermission.GROUP_EXECUTE,
            PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_WRITE, PosixFilePermission.OTHERS_EXECUTE);

    /** Numeric user id that must own every secret file; {@code null} if it could not be determined. */
    private final Integer expectedUid;

    /**
     * Policy for the user that runs this program. The user is the numeric owner of {@code /proc/self}
     * (the effective user id of this process). The {@code user.name} property is not used, because it can be
     * changed with {@code -Duser.name} at start. If the user id cannot be read, every secret file is refused.
     */
    public SecretFilePolicy() {
        this(processUid());
    }

    /** Policy with an explicit owner; used by tests, because a normal user cannot change owners. */
    public SecretFilePolicy(Integer expectedUid) {
        this.expectedUid = expectedUid;
    }

    /** Effective user id of this process, or {@code null} if it cannot be read. */
    static Integer processUid() {
        try {
            Object uid = Files.getAttribute(Path.of("/proc/self"), "unix:uid");
            return uid instanceof Integer value ? value : null;
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException | SecurityException e) {
            return null;
        }
    }

    private static int uidOf(String key, Path path) {
        try {
            Object uid = Files.getAttribute(path, "unix:uid", LinkOption.NOFOLLOW_LINKS);
            if (uid instanceof Integer value) {
                return value;
            }
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
            // reported below
        }
        throw new SecretFileException(key, "file owner cannot be determined");
    }

    /**
     * Checks the file named by the value of {@code key} and returns its path.
     *
     * @throws SecretFileException with the key and a reason, never with the value
     */
    public Path check(String key, String value) {
        if (value == null || value.isBlank()) {
            throw new SecretFileException(key, "missing");
        }
        Path path;
        try {
            path = Path.of(value);
        } catch (InvalidPathException e) {
            throw new SecretFileException(key, "not a valid path");
        }
        if (!path.isAbsolute()) {
            throw new SecretFileException(key, "not an absolute path");
        }
        Path normalized = path.normalize();
        Path real;
        try {
            real = normalized.toRealPath();
        } catch (NoSuchFileException e) {
            throw new SecretFileException(key, "file does not exist");
        } catch (IOException e) {
            throw new SecretFileException(key, "file cannot be checked");
        }
        if (!real.equals(normalized)) {
            throw new SecretFileException(key, "the path contains a symbolic link");
        }
        PosixFileAttributes file = posix(key, real);
        if (!file.isRegularFile()) {
            throw new SecretFileException(key, "not a regular file");
        }
        if (!disjoint(file.permissions())) {
            throw new SecretFileException(key, "file permissions give rights to group or others (600 required)");
        }
        Path directory = real.getParent();
        if (directory == null) {
            throw new SecretFileException(key, "file has no directory");
        }
        if (!disjoint(posix(key, directory).permissions())) {
            throw new SecretFileException(key,
                    "directory permissions give rights to group or others (700 required)");
        }
        if (expectedUid == null) {
            throw new SecretFileException(key, "the user that runs the program cannot be determined");
        }
        if (uidOf(key, real) != expectedUid) {
            throw new SecretFileException(key, "file owner is not the user that runs the program");
        }
        if (file.size() == 0) {
            throw new SecretFileException(key, "file is empty");
        }
        if (file.size() > MAX_SIZE) {
            throw new SecretFileException(key, "file is too large for a secret");
        }
        return real;
    }

    /**
     * Checks the file and reads it. One trailing line end is removed.
     *
     * @throws SecretFileException with the key and a reason, never with the value or the content
     */
    public Secret read(String key, String value) {
        Path path = check(key, value);
        byte[] content = new byte[MAX_SIZE + 1];
        int length = 0;
        try (SeekableByteChannel channel = Files.newByteChannel(path,
                Set.<OpenOption>of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS))) {
            ByteBuffer buffer = ByteBuffer.wrap(content);
            while (buffer.hasRemaining() && channel.read(buffer) >= 0) {
                // read until the end of the file or one byte more than the limit
            }
            length = buffer.position();
        } catch (IOException e) {
            Arrays.fill(content, (byte) 0);
            throw new SecretFileException(key, "file cannot be read");
        }
        if (length > MAX_SIZE) {
            Arrays.fill(content, (byte) 0);
            throw new SecretFileException(key, "file is too large for a secret");
        }
        if (length > 0 && content[length - 1] == '\n') {
            length--;
            if (length > 0 && content[length - 1] == '\r') {
                length--;
            }
        }
        if (length == 0) {
            Arrays.fill(content, (byte) 0);
            throw new SecretFileException(key, "file is empty");
        }
        return Secret.ofBytes(key, content, length);
    }

    private static PosixFileAttributes posix(String key, Path path) {
        try {
            return Files.readAttributes(path, PosixFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        } catch (UnsupportedOperationException e) {
            throw new SecretFileException(key, "the file system has no POSIX permissions");
        } catch (IOException e) {
            throw new SecretFileException(key, "file cannot be checked");
        }
    }

    private static boolean disjoint(Set<PosixFilePermission> permissions) {
        for (PosixFilePermission permission : permissions) {
            if (GROUP_OR_OTHERS.contains(permission)) {
                return false;
            }
        }
        return true;
    }
}
