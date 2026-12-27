package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.device.internal.AgentInstallers.Change;
import uz.classguard.device.internal.AgentInstallers.Installer;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.platform.api.Access;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/** The Windows installer of the server against PostgreSQL with the row rules of change file 0067 (map 6.4, D-177). */
class AgentInstallersDatabaseTest {

    private static final OperatorActor OPERATOR = new OperatorActor(UUID.randomUUID(), "Operator", "127.0.0.1", "r");

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static AgentInstallers installers;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        installers = new AgentInstallers(storage, audit, () -> false, Clock.systemUTC(), 1);
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private static byte[] msi(int size, int seed) {
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) {
            data[i] = (byte) (i * 31 + seed);
        }
        System.arraycopy(HexFormat.of().parseHex("d0cf11e0a1b11ae1"), 0, data, 0, 8);
        return data;
    }

    private static Installer upload(String version, byte[] file) {
        Installer started = ((Change.Done) installers.start(null, version, (long) file.length, "Pilot", OPERATOR))
                .installer();
        assertThat(started.state()).isEqualTo("uploading");
        for (int i = 0; i < started.partsExpected(); i++) {
            byte[] part = Arrays.copyOfRange(file, i * AgentInstallers.PART_SIZE,
                    Math.min(file.length, (i + 1) * AgentInstallers.PART_SIZE));
            assertThat(installers.storePart(started.id(), i, Base64.getEncoder().encodeToString(part)))
                    .isInstanceOf(Change.Done.class);
        }
        return started;
    }

    @Test
    void anUploadedInstallerReplacesTheEarlierOneAndIsDownloadedWhole() throws Exception {
        assertThat(installers.ready("windows")).isEmpty();
        byte[] first = msi(AgentInstallers.PART_SIZE + 100, 1);
        Installer one = upload("0.2.0", first);
        assertThat(installers.ready("windows")).isEmpty();
        Installer readyOne = ((Change.Done) installers.complete(one.id(), OPERATOR)).installer();
        assertThat(readyOne.state()).isEqualTo("ready");
        assertThat(readyOne.sha256()).isEqualTo(HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(first)));
        assertThat(readyOne.fileName()).isEqualTo("ClassGuardAgent-0.2.0.msi");

        byte[] second = msi(1000, 7);
        Installer two = upload("0.3.0", second);
        assertThat(installers.list()).extracting(Installer::state).containsExactly("ready", "uploading");
        assertThat(installers.complete(two.id(), OPERATOR)).isInstanceOf(Change.Done.class);
        assertThat(installers.list()).extracting(Installer::version).containsExactly("0.3.0");
        Long left = storage.inPlatform(Access.READ_ONLY, s -> s.queryOne(
                "SELECT count(*) AS n FROM app.agent_installer_part WHERE installer_id = ?", one.id())
                .orElseThrow().getLong("n"));
        assertThat(left).isZero();

        Installer ready = installers.ready("windows").orElseThrow();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        installers.write(ready, out);
        assertThat(out.toByteArray()).isEqualTo(second);
        assertThat(installers.tryDownload()).isTrue();
        assertThat(installers.tryDownload()).isFalse();
        installers.downloadDone();

        assertThat(installers.delete(ready.id(), OPERATOR)).isInstanceOf(Change.Done.class);
        assertThat(installers.ready("windows")).isEmpty();
        assertThat(database.admin("classguard", "SELECT string_agg(DISTINCT action, ',' ORDER BY action) FROM"
                + " audit.platform_record WHERE action LIKE 'agent.installer_%'"))
                .isEqualTo("agent.installer_deleted,agent.installer_uploaded");
    }

    private static byte[] deb(int size) {
        byte[] data = msi(size, 3);
        byte[] start = "!<arch>\ndebian-binary".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(start, 0, data, 0, start.length);
        return data;
    }

    private static Installer uploadLinux(String version, byte[] file) {
        Installer started = ((Change.Done) installers.start("linux", version, (long) file.length, null, OPERATOR))
                .installer();
        for (int i = 0; i < started.partsExpected(); i++) {
            byte[] part = Arrays.copyOfRange(file, i * AgentInstallers.PART_SIZE,
                    Math.min(file.length, (i + 1) * AgentInstallers.PART_SIZE));
            assertThat(installers.storePart(started.id(), i, Base64.getEncoder().encodeToString(part)))
                    .isInstanceOf(Change.Done.class);
        }
        return started;
    }

    @Test
    void theLinuxPackageIsReadyBesideTheWindowsInstallerAndReplacesOnlyItsOwnSystem() throws Exception {
        Installer windows = ((Change.Done) installers.complete(upload("0.2.0", msi(500, 2)).id(), OPERATOR))
                .installer();
        byte[] first = deb(AgentInstallers.PART_SIZE + 10);
        Installer linux = ((Change.Done) installers.complete(uploadLinux("0.2.0", first).id(), OPERATOR))
                .installer();
        assertThat(linux.system()).isEqualTo("linux");
        assertThat(linux.fileName()).isEqualTo("classguard-agent_0.2.0_amd64.deb");
        assertThat(linux.contentType()).isEqualTo("application/vnd.debian.binary-package");
        assertThat(installers.ready("windows").orElseThrow().id()).isEqualTo(windows.id());
        assertThat(installers.ready("linux").orElseThrow().id()).isEqualTo(linux.id());

        byte[] second = deb(300);
        assertThat(installers.complete(uploadLinux("0.3.0", second).id(), OPERATOR)).isInstanceOf(Change.Done.class);
        assertThat(installers.ready("linux").orElseThrow().version()).isEqualTo("0.3.0");
        assertThat(installers.ready("windows").orElseThrow().id()).isEqualTo(windows.id());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        installers.write(installers.ready("linux").orElseThrow(), out);
        assertThat(out.toByteArray()).isEqualTo(second);

        // An MSI is not a Debian package, and an unknown system is refused.
        assertThat(installers.complete(uploadLinux("0.4.0", msi(300, 1)).id(), OPERATOR))
                .isEqualTo(new Change.Conflict("not_deb"));
        assertThat(installers.start("macos", "1.0.0", 100L, null, OPERATOR)).isEqualTo(new Change.Invalid("system"));
        for (Installer i : installers.list()) {
            installers.delete(i.id(), OPERATOR);
        }
    }

    @Test
    void wrongInputAndFilesThatAreNotAnInstallerAreRefused() {
        assertThat(installers.start(null, "1.2", 10L, null, OPERATOR)).isEqualTo(new Change.Invalid("version"));
        assertThat(installers.start(null, "256.0.0", 10L, null, OPERATOR)).isEqualTo(new Change.Invalid("version"));
        assertThat(installers.start(null, "1.0.0", 0L, null, OPERATOR)).isEqualTo(new Change.Invalid("size"));
        assertThat(installers.start(null, "1.0.0", AgentInstallers.MAX_SIZE + 1, null, OPERATOR))
                .isEqualTo(new Change.Invalid("size"));
        assertThat(installers.start(null, "1.0.0", 10L, "x".repeat(501), OPERATOR)).isEqualTo(new Change.Invalid("notes"));

        Installer started = ((Change.Done) installers.start(null, "1.0.0", 20L, null, OPERATOR)).installer();
        assertThat(installers.complete(started.id(), OPERATOR)).isEqualTo(new Change.Conflict("parts_missing"));
        assertThat(installers.storePart(started.id(), 1, "AAAA")).isEqualTo(new Change.Invalid("part"));
        assertThat(installers.storePart(started.id(), 0, "AAAA")).isEqualTo(new Change.Invalid("data"));
        assertThat(installers.storePart(started.id(), 0, "not base64!")).isEqualTo(new Change.Invalid("data"));
        assertThat(installers.storePart(started.id(), 0, Base64.getEncoder().encodeToString(new byte[20])))
                .isInstanceOf(Change.Done.class);
        assertThat(installers.complete(started.id(), OPERATOR)).isEqualTo(new Change.Conflict("not_msi"));
        assertThat(installers.storePart(UUID.randomUUID(), 0, "AAAA")).isInstanceOf(Change.NotFound.class);
        assertThat(installers.delete(started.id(), OPERATOR)).isInstanceOf(Change.Done.class);
    }
}
