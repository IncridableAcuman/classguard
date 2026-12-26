package uz.classguard.audit.internal;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The values of the audit chains saved outside the database (FR-AUD-002 main flow 2; ADR-015 "one small file per
 * hour"). One file per calendar month (UTC), {@code audit-anchors-YYYY-MM.log}, only appended to and forced to disk:
 * one line per chain and save, {@code v1 <time> <scope> <position> <value>}. The directory lies outside the database
 * and should be copied off the server with the backups (DEPLOYMENT_ARCHITECTURE §2: "audit values are outside the
 * server"); only a value an owner copied is independent of the operator (SECURITY_ARCHITECTURE §9 limit).
 */
public final class ChainAnchors {

    /** One saved value. */
    public record Anchor(Instant time, String scope, long position, String value) {
    }

    /** What reading found: the values, and lines that are not a valid value (a changed file is a finding too). */
    public record Read(List<Anchor> anchors, int badLines) {
    }

    private static final Pattern LINE = Pattern.compile(
            "v1 (\\S+) (platform|organization:[0-9a-f-]{36}) ([1-9][0-9]{0,18}) ([0-9a-f]{64})");
    private static final Pattern FILE = Pattern.compile("audit-anchors-[0-9]{4}-[0-9]{2}\\.log");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("uuuu-MM").withZone(ZoneOffset.UTC);

    private final Path directory;

    public ChainAnchors(Path directory) {
        this.directory = directory;
    }

    public Path directory() {
        return directory;
    }

    /** Appends the values and forces them to disk before returning. */
    public void save(Instant now, List<Anchor> anchors) throws IOException {
        if (anchors.isEmpty()) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (Anchor a : anchors) {
            text.append("v1 ").append(a.time()).append(' ').append(a.scope()).append(' ').append(a.position())
                    .append(' ').append(a.value()).append('\n');
        }
        Path file = directory.resolve("audit-anchors-" + MONTH.format(now) + ".log");
        if (!Files.exists(file)) {
            try {
                Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            } catch (UnsupportedOperationException e) {
                Files.createFile(file);
            } catch (java.nio.file.FileAlreadyExistsException e) {
                // created by a parallel save
            }
        }
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            channel.write(java.nio.ByteBuffer.wrap(text.toString().getBytes(StandardCharsets.US_ASCII)));
            channel.force(true);
        }
    }

    /** Every saved value of every month file. */
    public Read readAll() throws IOException {
        List<Anchor> anchors = new ArrayList<>();
        int bad = 0;
        if (!Files.isDirectory(directory)) {
            return new Read(anchors, 0);
        }
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> list = Files.newDirectoryStream(directory)) {
            for (Path p : list) {
                if (FILE.matcher(p.getFileName().toString()).matches()) {
                    files.add(p);
                }
            }
        }
        files.sort(null);
        for (Path file : files) {
            for (String line : Files.readAllLines(file, StandardCharsets.US_ASCII)) {
                if (line.isEmpty()) {
                    continue;
                }
                Matcher m = LINE.matcher(line);
                Instant time = null;
                if (m.matches()) {
                    try {
                        time = Instant.parse(m.group(1));
                    } catch (java.time.format.DateTimeParseException e) {
                        time = null;
                    }
                }
                if (time == null) {
                    bad++;
                } else {
                    anchors.add(new Anchor(time, m.group(2), Long.parseLong(m.group(3)), m.group(4)));
                }
            }
        }
        return new Read(anchors, bad);
    }
}
