package uz.classguard.device.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import uz.classguard.audit.api.AuditLog;
import uz.classguard.audit.internal.TestAuditLogs;
import uz.classguard.organization.api.CreationResult;
import uz.classguard.organization.api.NewOrganization;
import uz.classguard.organization.api.OperatorActor;
import uz.classguard.organization.internal.TestOrganizations;
import uz.classguard.platform.api.AccessScope;
import uz.classguard.platform.api.ConsoleAuthentication.ConsolePrincipal;
import uz.classguard.platform.api.DeviceKeys;
import uz.classguard.platform.api.OrganizationId;
import uz.classguard.platform.api.Storage;
import uz.classguard.support.DeviceKeyMaterial;
import uz.classguard.support.TestDatabase;
import uz.classguard.support.TestMaterial;
import uz.classguard.support.TestStorage;

/**
 * Typed device tasks against PostgreSQL as the application account with the row rules of change file 0039 (map
 * section 11, D-200, D-201; FR-AGENT-006): creation for a device and a room, delivery only to the device of the key,
 * one final result, cancellation, expiry, reach and organization isolation.
 */
class DeviceTasksDatabaseTest {

    private static TestMaterial material;
    private static TestDatabase database;
    private static TestStorage testStorage;
    private static Storage storage;
    private static AuditLog audit;
    private static DeviceTasks tasks;
    private static DeviceKeyMaterial keys;
    private static int counter;

    @BeforeAll
    static void start() {
        material = TestMaterial.create();
        database = TestDatabase.dedicated("localhost");
        testStorage = new TestStorage(database, material);
        storage = testStorage.storage();
        audit = TestAuditLogs.real();
        tasks = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage), Clock.systemUTC());
        keys = new DeviceKeyMaterial(material.root());
    }

    @AfterAll
    static void stop() {
        testStorage.close();
        database.close();
        material.close();
    }

    private record School(OrganizationId id, ConsolePrincipal admin, UUID room, UUID otherRoom) {
    }

    private static School school() {
        String name = "task-" + (++counter);
        OrganizationId org = ((CreationResult.Created) TestOrganizations.creation(storage, audit)
                .create(new NewOrganization("Org " + name, name, "owner@example.org", null),
                        new OperatorActor(UUID.randomUUID(), "Operator", null, "setup"))).organization();
        UUID user = UUID.randomUUID();
        UUID branch = UUID.randomUUID();
        UUID room = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        sql("INSERT INTO app.user_account (organization_id, id, email, name, role, scope, state, password_hash,"
                + " created_at, revision) VALUES ('" + org.value() + "', '" + user + "', 'it@" + name + ".test', 'IT',"
                + " 'it_administrator', 'organization', 'active', chr(36) || 'argon2id' || chr(36) || 'v=19', now(), 1);"
                + " INSERT INTO app.branch (organization_id, id, name, created_at, revision) VALUES ('" + org.value()
                + "', '" + branch + "', 'B', now(), 1);"
                + " INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) VALUES ('"
                + org.value() + "', '" + room + "', '" + branch + "', '101', now(), 1), ('" + org.value() + "', '"
                + other + "', '" + branch + "', '102', now(), 1);");
        return new School(org, principal(org, user, AccessScope.ORGANIZATION), room, other);
    }

    private static ConsolePrincipal principal(OrganizationId org, UUID user, AccessScope scope) {
        return new ConsolePrincipal(org, user, "IT", UUID.randomUUID(), Set.of("device.read", "device.manage"),
                Instant.now().plusSeconds(600), Instant.now(), scope);
    }

    private static UUID device(School school, DeviceKeyMaterial.Key key, String state, boolean copy, UUID room) {
        UUID id = UUID.randomUUID();
        String fingerprint = DeviceKeys.fingerprint(key.certificate().getPublicKey());
        String lifecycle = "active".equals(state) ? ", activated_at" : "";
        sql("INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy,"
                + " revision" + lifecycle + ") VALUES ('" + school.id().value() + "', '" + id + "', 'PC-" + (++counter)
                + "', 'windows', '" + state + "', 'corporate', now() - interval '1 hour', " + copy + ", 1"
                + (lifecycle.isEmpty() ? "" : ", now()") + ");"
                + " INSERT INTO app.device_credential (organization_id, id, device_id, fingerprint, key_protection,"
                + " started_at) VALUES ('" + school.id().value() + "', gen_random_uuid(), '" + id + "', '"
                + fingerprint + "', 'file', now() - interval '1 hour');"
                + (room == null ? "" : " INSERT INTO app.room_device (organization_id, device_id, room_id, added_at)"
                        + " VALUES ('" + school.id().value() + "', '" + id + "', '" + room + "', now());"));
        return id;
    }

    private static X509Certificate[] tls(DeviceKeyMaterial.Key key) {
        return new X509Certificate[] {key.certificate()};
    }

    private static String sql(String query) {
        return database.admin("classguard", query);
    }

    private static long records(OrganizationId org, String action) {
        return Long.parseLong(sql("SELECT count(*) FROM audit.organization_record WHERE organization_id = '"
                + org.value() + "' AND action = '" + action + "';"));
    }

    @Test
    void aTaskIsDeliveredOnlyToItsDeviceRunsOnceAndKeepsItsResult() {
        School school = school();
        DeviceKeyMaterial.Key key = keys.p256();
        DeviceKeyMaterial.Key otherKey = keys.p256();
        UUID pc = device(school, key, "active", false, school.room());
        device(school, otherKey, "active", false, null);

        DeviceTasks.Creation created = tasks.forDevice(school.admin(), pc, "command", "disk_space", "r1", "192.0.2.1");
        DeviceTasks.Task task = ((DeviceTasks.Creation.Created) created).tasks().get(0);
        assertThat(task.state()).isEqualTo("waiting");
        assertThat(task.expiresAt()).isEqualTo(task.createdAt().plus(DeviceTasks.LIFETIME));
        assertThat(records(school.id(), "device.task_created")).isEqualTo(1);

        // Another device's key sees nothing and cannot answer it.
        assertThat(tasks.fetch(tls(otherKey))).isEqualTo(new DeviceTasks.AgentAnswer.Tasks(List.of()));
        assertThat(tasks.report(tls(otherKey), task.id(), "succeeded", null, "x"))
                .isInstanceOf(DeviceTasks.AgentAnswer.NotFound.class);
        // Not yet delivered: a result is refused.
        assertThat(tasks.report(tls(key), task.id(), "succeeded", null, "x"))
                .isInstanceOf(DeviceTasks.AgentAnswer.NotFound.class);

        DeviceTasks.AgentAnswer.Tasks fetched = (DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(key));
        assertThat(fetched.tasks()).singleElement().satisfies(d -> {
            assertThat(d.id()).isEqualTo(task.id());
            assertThat(d.kind()).isEqualTo("command");
            assertThat(d.command()).isEqualTo("disk_space");
            assertThat(d.expiresInSeconds()).isBetween(1L, DeviceTasks.LIFETIME.toSeconds());
        });
        // Delivered again until it has a result (the agent runs each identity once).
        assertThat(((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(key))).tasks()).hasSize(1);

        assertThat(tasks.report(tls(key), task.id(), "succeeded", "done", "C:\\ 12 GB free\n\u0007bell"))
                .isInstanceOf(DeviceTasks.AgentAnswer.Stored.class);
        // A repeat changes nothing.
        assertThat(tasks.report(tls(key), task.id(), "failed", "other", "other"))
                .isInstanceOf(DeviceTasks.AgentAnswer.Stored.class);
        DeviceTasks.Task stored = tasks.list(school.admin(), pc).orElseThrow().get(0);
        assertThat(stored.state()).isEqualTo("succeeded");
        assertThat(stored.message()).isEqualTo("done");
        assertThat(stored.output()).isEqualTo("C:\\ 12 GB free\nbell");
        assertThat(stored.deliveredAt()).isNotNull();
        assertThat(((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(key))).tasks()).isEmpty();

        // A lock keeps no output even when the agent sends one.
        DeviceTasks.Task lock = ((DeviceTasks.Creation.Created) tasks.forDevice(school.admin(), pc, "lock", null, "r2",
                null)).tasks().get(0);
        tasks.fetch(tls(key));
        tasks.report(tls(key), lock.id(), "failed", "no session", "ignored");
        assertThat(tasks.list(school.admin(), pc).orElseThrow().get(0)).satisfies(t -> {
            assertThat(t.state()).isEqualTo("failed");
            assertThat(t.output()).isNull();
        });
    }

    @Test
    void aDeliveredTaskIsSignedForItsDeviceWithTheRulesKey() throws Exception {
        java.security.KeyPair pair = java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        uz.classguard.platform.api.RulesSigningKey key = new uz.classguard.platform.api.RulesSigningKey() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public String keyId() {
                return "0123456789abcdef";
            }

            @Override
            public byte[] publicKey() {
                byte[] e = pair.getPublic().getEncoded();
                return java.util.Arrays.copyOfRange(e, 12, e.length);
            }

            @Override
            public byte[] sign(byte[] data) {
                try {
                    java.security.Signature s = java.security.Signature.getInstance("Ed25519");
                    s.initSign(pair.getPrivate());
                    s.update(data);
                    return s.sign();
                } catch (java.security.GeneralSecurityException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        DeviceTasks signing = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC(), key);
        assertThat(signing.signingKeyId()).isEqualTo("0123456789abcdef");
        assertThat(tasks.signingKeyId()).isNull();

        School school = school();
        DeviceKeyMaterial.Key deviceKey = keys.p256();
        UUID pc = device(school, deviceKey, "active", false, school.room());
        DeviceTasks.Task task = ((DeviceTasks.Creation.Created) signing.forDevice(school.admin(), pc, "command",
                "disk_space", "r1", "192.0.2.1")).tasks().get(0);

        DeviceTasks.Delivery d = ((DeviceTasks.AgentAnswer.Tasks) signing.fetch(tls(deviceKey))).tasks().get(0);
        assertThat(d.keyId()).isEqualTo("0123456789abcdef");
        java.security.Signature verify = java.security.Signature.getInstance("Ed25519");
        verify.initVerify(pair.getPublic());
        verify.update(d.document());
        assertThat(verify.verify(d.signature())).isTrue();
        tools.jackson.databind.JsonNode doc = tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree(d.document());
        assertThat(doc.get("purpose").asString()).isEqualTo("device-task");
        assertThat(doc.get("format").asInt()).isEqualTo(1);
        assertThat(doc.get("taskId").asString()).isEqualTo(task.id().toString());
        assertThat(doc.get("deviceId").asString()).isEqualTo(pc.toString());
        assertThat(doc.get("kind").asString()).isEqualTo("command");
        assertThat(doc.get("command").asString()).isEqualTo("disk_space");
        assertThat(Instant.parse(doc.get("expiresAt").asString()))
                .isEqualTo(task.expiresAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        assertThat(Instant.parse(doc.get("issuedAt").asString()))
                .isEqualTo(task.createdAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));

        // Without a key the same task goes unsigned (current agents refuse it).
        DeviceTasks.Delivery unsigned = ((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(deviceKey))).tasks().get(0);
        assertThat(unsigned.document()).isNull();
        assertThat(unsigned.signature()).isNull();
        assertThat(unsigned.keyId()).isNull();
    }

    /** D-258: uploads a ready package of the given bytes. */
    private static SoftwarePackages.Package upload(SoftwarePackages packages, School school, String name,
            String fileName, String silent, String program, byte[] file) {
        return upload(packages, school, name, "1.0", fileName, silent, program, file);
    }

    private static SoftwarePackages.Package upload(SoftwarePackages packages, School school, String name,
            String version, String fileName, String silent, String program, byte[] file) {
        SoftwarePackages.Package started = ((SoftwarePackages.Change.Done) packages.start(school.admin(), name, version,
                fileName, silent, program, (long) file.length, "r", "192.0.2.1")).pkg();
        for (int part = 0; part * SoftwarePackages.PART_SIZE < file.length; part++) {
            int from = part * SoftwarePackages.PART_SIZE;
            byte[] chunk = java.util.Arrays.copyOfRange(file, from, Math.min(file.length, from + SoftwarePackages.PART_SIZE));
            assertThat(packages.storePart(school.admin(), started.id(), part,
                    java.util.Base64.getEncoder().encodeToString(chunk))).isInstanceOf(SoftwarePackages.Change.Done.class);
        }
        return ((SoftwarePackages.Change.Done) packages.complete(school.admin(), started.id(), "r", "192.0.2.1")).pkg();
    }

    /** Map 9.8, D-286: a newer version goes to the computers whose last ClassGuard install was an earlier one. */
    @Test
    void aNewerVersionUpdatesOnlyComputersWithAnEarlierVersionStillInstalled() {
        SoftwarePackages packages = new SoftwarePackages(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC(), 2);
        School school = school();
        DeviceKeyMaterial.Key k1 = keys.p256();
        DeviceKeyMaterial.Key k2 = keys.p256();
        DeviceKeyMaterial.Key k3 = keys.p256();
        DeviceKeyMaterial.Key k4 = keys.p256();
        UUID pc1 = device(school, k1, "active", false, school.room());
        UUID pc2 = device(school, k2, "active", false, school.room());
        UUID pc3 = device(school, k3, "active", false, school.otherRoom());
        device(school, k4, "active", false, school.otherRoom());
        byte[] file = {'M', 'Z', 1, 2, 3};
        SoftwarePackages.Package v1 = upload(packages, school, "Scratch", "3.9", "s1.exe", "quiet", "Scratch 3", file);
        SoftwarePackages.Package v3 = upload(packages, school, "Scratch", "3.10.1", "s3.exe", "quiet", "Scratch 3",
                file);
        // pc1 keeps 3.9; pc2 removed it afterwards; pc3 has the newer 3.10.1; pc4 never had it.
        succeed(k1, tasks.software(school.admin(), "install", v1.id(), null, "device", pc1, "r", null));
        succeed(k2, tasks.software(school.admin(), "install", v1.id(), null, "device", pc2, "r", null));
        succeed(k2, tasks.software(school.admin(), "uninstall", v1.id(), null, "device", pc2, "r", null));
        succeed(k3, tasks.software(school.admin(), "install", v3.id(), null, "device", pc3, "r", null));

        SoftwarePackages.Package v2 = upload(packages, school, "scratch", "3.10", "s2.exe", "quiet", "Scratch 3",
                file);
        DeviceTasks.Creation.Created update = (DeviceTasks.Creation.Created) tasks.software(school.admin(), "install",
                v2.id(), null, "earlier", null, "r", null);
        assertThat(update.tasks()).singleElement().satisfies(t -> {
            assertThat(t.device()).isEqualTo(pc1);
            assertThat(t.packageId()).isEqualTo(v2.id());
        });
        // Asked again while the task is open: nothing more to update.
        assertThat(tasks.software(school.admin(), "install", v2.id(), null, "earlier", null, "r", null))
                .isEqualTo(new DeviceTasks.Creation.NoActiveDevice());
        // Only installs update; a limited user updates only the computers of its rooms.
        assertThat(tasks.software(school.admin(), "uninstall", v2.id(), null, "earlier", null, "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("level"));
        SoftwarePackages.Package v4 = upload(packages, school, "Scratch", "4.0", "s4.exe", "quiet", "Scratch 3",
                file);
        ConsolePrincipal limited = principal(school.id(), school.admin().actor(),
                AccessScope.limited(Set.of(), Set.of(school.otherRoom())));
        assertThat(((DeviceTasks.Creation.Created) tasks.software(limited, "install", v4.id(), null, "earlier", null,
                "r", null)).tasks()).singleElement().satisfies(t -> assertThat(t.device()).isEqualTo(pc3));
    }

    private static void succeed(DeviceKeyMaterial.Key key, DeviceTasks.Creation creation) {
        DeviceTasks.Task task = ((DeviceTasks.Creation.Created) creation).tasks().get(0);
        assertThat(tasks.fetch(tls(key))).isInstanceOf(DeviceTasks.AgentAnswer.Tasks.class);
        assertThat(tasks.report(tls(key), task.id(), "succeeded", "exit code 0", null))
                .isInstanceOf(DeviceTasks.AgentAnswer.Stored.class);
    }

    @Test
    void aPackageIsUploadedCheckedAndInstalledOnARoomWithASignedHash() throws Exception {
        SoftwarePackages packages = new SoftwarePackages(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC(), 2);
        School school = school();
        DeviceKeyMaterial.Key k1 = keys.p256();
        DeviceKeyMaterial.Key k2 = keys.p256();
        DeviceKeyMaterial.Key other = keys.p256();
        UUID pc1 = device(school, k1, "active", false, school.room());
        device(school, k2, "active", true, school.room());
        device(school, other, "active", false, school.otherRoom());

        // A file that does not start like its type is refused and its parts are dropped.
        byte[] fake = new byte[SoftwarePackages.PART_SIZE + 10];
        SoftwarePackages.Package started = ((SoftwarePackages.Change.Done) packages.start(school.admin(), "Fake",
                "1", "fake.msi", null, null, (long) fake.length, "r", null)).pkg();
        packages.storePart(school.admin(), started.id(), 0, java.util.Base64.getEncoder().encodeToString(
                java.util.Arrays.copyOf(fake, SoftwarePackages.PART_SIZE)));
        assertThat(packages.complete(school.admin(), started.id(), "r", null))
                .isEqualTo(new SoftwarePackages.Change.Conflict("parts_missing"));
        packages.storePart(school.admin(), started.id(), 1, java.util.Base64.getEncoder().encodeToString(new byte[10]));
        assertThat(packages.complete(school.admin(), started.id(), "r", null))
                .isEqualTo(new SoftwarePackages.Change.Conflict("not_msi"));
        assertThat(packages.start(school.admin(), "X", "1", "x.bat", "quiet", null, 10L, "r", null))
                .isEqualTo(new SoftwarePackages.Change.Invalid("fileName"));
        assertThat(packages.start(school.admin(), "X", "1", "x.exe", "rm -rf", null, 10L, "r", null))
                .isEqualTo(new SoftwarePackages.Change.Invalid("silent"));

        byte[] file = new byte[SoftwarePackages.PART_SIZE * 2 + 7];
        new java.util.Random(7).nextBytes(file);
        file[0] = 'M';
        file[1] = 'Z';
        SoftwarePackages.Package chrome = upload(packages, school, "Chrome", "ChromeSetup.exe", "quiet",
                "Google Chrome", file);
        assertThat(chrome.state()).isEqualTo("ready");
        assertThat(chrome.sha256()).isEqualTo(java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest(file)));
        assertThat(packages.start(school.admin(), "chrome", "1.0", "a.exe", "quiet", null, 10L, "r", null))
                .isEqualTo(new SoftwarePackages.Change.Conflict("name_used"));
        assertThat(records(school.id(), "software.package_ready")).isEqualTo(1);

        // Install on the room: one task for the active computer, the suspected copy skipped, 7 days to live.
        DeviceTasks.Creation.Created created = (DeviceTasks.Creation.Created) tasks.software(school.admin(), "install",
                chrome.id(), null, "room", school.room(), "r", "192.0.2.1");
        assertThat(created.tasks()).singleElement().satisfies(t -> {
            assertThat(t.device()).isEqualTo(pc1);
            assertThat(t.packageId()).isEqualTo(chrome.id());
            assertThat(t.expiresAt()).isEqualTo(t.createdAt().plus(DeviceTasks.SOFTWARE_LIFETIME));
        });
        assertThat(created.skipped()).isEqualTo(1);

        // Only the computer with the open task downloads the file.
        assertThat(packages.forAgent(tls(other), chrome.id())).isInstanceOf(SoftwarePackages.Download.NotFound.class);
        assertThat(packages.forAgent(tls(keys.p256()), chrome.id()))
                .isInstanceOf(SoftwarePackages.Download.Refused.class);
        SoftwarePackages.Download.File download = (SoftwarePackages.Download.File) packages.forAgent(tls(k1),
                chrome.id());
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        packages.write(school.id(), download.pkg(), out);
        assertThat(out.toByteArray()).isEqualTo(file);

        // The signed task names the package and its hash, so the agent refuses any other file.
        DeviceTasks signing = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC(), testKey());
        DeviceTasks.Delivery d = ((DeviceTasks.AgentAnswer.Tasks) signing.fetch(tls(k1))).tasks().get(0);
        tools.jackson.databind.JsonNode doc = tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree(d.document());
        assertThat(doc.get("kind").asString()).isEqualTo("install");
        assertThat(doc.get("package").get("sha256").asString()).isEqualTo(chrome.sha256());
        assertThat(doc.get("package").get("silent").asString()).isEqualTo("quiet");
        assertThat(doc.get("package").get("size").asLong()).isEqualTo(file.length);

        // The deployment counts its computers per state; the result comes back as for other tasks.
        UUID batch = created.tasks().get(0).batch();
        assertThat(tasks.report(tls(k1), created.tasks().get(0).id(), "succeeded", "exit code 0", null))
                .isInstanceOf(DeviceTasks.AgentAnswer.Stored.class);
        assertThat(tasks.deployments(school.admin(), chrome.id())).singleElement().satisfies(x -> {
            assertThat(x.batch()).isEqualTo(batch);
            assertThat(x.states()).containsEntry("succeeded", 1).containsEntry("waiting", 0);
        });
        assertThat(tasks.deployment(school.admin(), batch)).singleElement()
                .satisfies(x -> assertThat(x.task().state()).isEqualTo("succeeded"));
        // After the result the file is no longer offered.
        assertThat(packages.forAgent(tls(k1), chrome.id())).isInstanceOf(SoftwarePackages.Download.NotFound.class);

        // Uninstall by the package's program name on the whole organization; by name on one computer.
        DeviceTasks.Creation.Created removal = (DeviceTasks.Creation.Created) tasks.software(school.admin(),
                "uninstall", chrome.id(), null, "organization", null, "r", null);
        assertThat(removal.tasks()).hasSize(2).allSatisfy(t -> assertThat(t.programName()).isEqualTo("Google Chrome"));
        assertThat(tasks.software(school.admin(), "uninstall", null, "Roblox", "device", pc1, "r", null))
                .isInstanceOf(DeviceTasks.Creation.Created.class);
        assertThat(tasks.software(school.admin(), "uninstall", null, null, "device", pc1, "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("programName"));
        // An upload that never became ready cannot be installed.
        assertThat(tasks.software(school.admin(), "install", started.id(), null, "device", pc1, "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("packageId"));

        // A limited user reaches only its rooms and never the whole organization.
        ConsolePrincipal limited = principal(school.id(), UUID.randomUUID(),
                AccessScope.limited(Set.of(), Set.of(school.otherRoom())));
        assertThat(tasks.software(limited, "install", chrome.id(), null, "room", school.room(), "r", null))
                .isEqualTo(new DeviceTasks.Creation.NotFound());
        assertThat(tasks.software(limited, "install", chrome.id(), null, "organization", null, "r", null))
                .isEqualTo(new DeviceTasks.Creation.NotFound());

        // An archived package takes no new deployment.
        packages.archive(school.admin(), chrome.id(), "r", null);
        assertThat(tasks.software(school.admin(), "install", chrome.id(), null, "device", pc1, "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("packageId"));
    }

    @Test
    void aFileIsSentToARoomIntoTheClassGuardFolderWithItsHashSigned() throws Exception {
        SoftwarePackages packages = new SoftwarePackages(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC(), 2);
        School school = school();
        DeviceKeyMaterial.Key k1 = keys.p256();
        UUID pc1 = device(school, k1, "active", false, school.room());

        // Only a plain file name: no folder, no reserved Windows name, no hidden or trailing-dot name.
        for (String bad : new String[] {"../x.pdf", "a\\b.pdf", "C:x.pdf", "CON", "nul.txt", ".hidden", "x.", ""}) {
            assertThat(packages.startFile(school.admin(), bad, 10L, "r", null))
                    .as(bad).isEqualTo(new SoftwarePackages.Change.Invalid("fileName"));
        }
        assertThat(packages.startFile(school.admin(), "Dars 5.pdf", SoftwarePackages.MAX_SIZE + 1, "r", null))
                .isEqualTo(new SoftwarePackages.Change.Invalid("size"));

        // Any content is accepted: the agent writes the file, it never runs it.
        byte[] file = "%PDF-1.7 lesson".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        SoftwarePackages.Package started = ((SoftwarePackages.Change.Done) packages.startFile(school.admin(),
                "Dars 5.pdf", (long) file.length, "r", null)).pkg();
        assertThat(started.fileType()).isEqualTo("file");
        assertThat(started.version()).isNull();
        assertThat(started.silent()).isNull();
        packages.storePart(school.admin(), started.id(), 0, java.util.Base64.getEncoder().encodeToString(file));
        SoftwarePackages.Package lesson = ((SoftwarePackages.Change.Done) packages.complete(school.admin(),
                started.id(), "r", null)).pkg();
        assertThat(lesson.state()).isEqualTo("ready");
        assertThat(lesson.fileName()).isEqualTo("Dars 5.pdf");
        assertThat(packages.startFile(school.admin(), "dars 5.PDF", 3L, "r", null))
                .isEqualTo(new SoftwarePackages.Change.Conflict("name_used"));

        // A file is only sent, never installed; an installer is never sent as a file.
        assertThat(tasks.software(school.admin(), "install", lesson.id(), null, "device", pc1, "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("packageId"));
        assertThat(tasks.software(school.admin(), "uninstall", lesson.id(), null, "device", pc1, "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("packageId"));
        byte[] exe = new byte[] {'M', 'Z', 1};
        SoftwarePackages.Package app = upload(packages, school, "App", "app.exe", "nsis", null, exe);
        assertThat(tasks.software(school.admin(), "file", app.id(), null, "device", pc1, "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("packageId"));

        DeviceTasks.Creation.Created created = (DeviceTasks.Creation.Created) tasks.software(school.admin(), "file",
                lesson.id(), null, "room", school.room(), "r", null);
        assertThat(created.tasks()).singleElement().satisfies(t -> {
            assertThat(t.kind()).isEqualTo("file");
            assertThat(t.expiresAt()).isEqualTo(t.createdAt().plus(DeviceTasks.SOFTWARE_LIFETIME));
        });
        DeviceTasks signing = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.systemUTC(), testKey());
        DeviceTasks.Delivery d = ((DeviceTasks.AgentAnswer.Tasks) signing.fetch(tls(k1))).tasks().get(0);
        tools.jackson.databind.JsonNode doc = tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree(d.document());
        assertThat(doc.get("kind").asString()).isEqualTo("file");
        assertThat(doc.get("package").get("name").asString()).isEqualTo("Dars 5.pdf");
        assertThat(doc.get("package").get("fileType").asString()).isEqualTo("file");
        assertThat(doc.get("package").get("sha256").asString()).isEqualTo(lesson.sha256());
        SoftwarePackages.Download.File download = (SoftwarePackages.Download.File) packages.forAgent(tls(k1),
                lesson.id());
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        packages.write(school.id(), download.pkg(), out);
        assertThat(out.toByteArray()).isEqualTo(file);
    }

    private static uz.classguard.platform.api.RulesSigningKey testKey() throws Exception {
        java.security.KeyPair pair = java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        return new uz.classguard.platform.api.RulesSigningKey() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public String keyId() {
                return "0123456789abcdef";
            }

            @Override
            public byte[] publicKey() {
                byte[] e = pair.getPublic().getEncoded();
                return java.util.Arrays.copyOfRange(e, 12, e.length);
            }

            @Override
            public byte[] sign(byte[] data) {
                try {
                    java.security.Signature sig = java.security.Signature.getInstance("Ed25519");
                    sig.initSign(pair.getPrivate());
                    sig.update(data);
                    return sig.sign();
                } catch (java.security.GeneralSecurityException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    @Test
    void aRoomGetsOneTaskPerActiveDeviceAndInactiveOrCopiedOnesAreSkipped() {
        School school = school();
        DeviceKeyMaterial.Key k1 = keys.p256();
        UUID a = device(school, k1, "active", false, school.room());
        UUID b = device(school, keys.p256(), "active", false, school.room());
        device(school, keys.p256(), "pending", false, school.room());
        device(school, keys.p256(), "active", true, school.room());
        UUID elsewhere = device(school, keys.p256(), "active", false, school.otherRoom());

        DeviceTasks.Creation.Created created = (DeviceTasks.Creation.Created) tasks.forRoom(school.admin(),
                school.room(), "shutdown", "r1", null);
        assertThat(created.tasks()).extracting(DeviceTasks.Task::device).containsExactlyInAnyOrder(a, b);
        assertThat(created.skipped()).isEqualTo(2);
        assertThat(created.tasks()).extracting(DeviceTasks.Task::batch).containsOnly(created.tasks().get(0).batch())
                .doesNotContainNull();
        assertThat(tasks.list(school.admin(), elsewhere).orElseThrow()).isEmpty();
        assertThat(((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(k1))).tasks()).singleElement()
                .satisfies(d -> assertThat(d.kind()).isEqualTo("shutdown"));

        assertThat(tasks.forRoom(school.admin(), school.room(), "diagnose", "r2", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("kind"));
        assertThat(tasks.forRoom(school.admin(), UUID.randomUUID(), "lock", "r3", null))
                .isInstanceOf(DeviceTasks.Creation.NotFound.class);
        UUID empty = UUID.randomUUID();
        sql("INSERT INTO app.room (organization_id, id, branch_id, name, created_at, revision) SELECT '"
                + school.id().value() + "', '" + empty + "', branch_id, '103', now(), 1 FROM app.room WHERE id = '"
                + school.room() + "';");
        assertThat(tasks.forRoom(school.admin(), empty, "lock", "r4", null))
                .isInstanceOf(DeviceTasks.Creation.NoActiveDevice.class);
    }

    @Test
    void reachInactiveDevicesCancellationExpiryAndOtherOrganizations() {
        School school = school();
        DeviceKeyMaterial.Key key = keys.p256();
        UUID pc = device(school, key, "active", false, school.room());
        UUID pending = device(school, keys.p256(), "pending", false, school.room());
        UUID noRoom = device(school, keys.p256(), "active", false, null);

        assertThat(tasks.forDevice(school.admin(), pending, "lock", null, "r", null))
                .isInstanceOf(DeviceTasks.Creation.NoActiveDevice.class);
        assertThat(tasks.forDevice(school.admin(), pc, "command", "rm_rf", "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("command"));
        assertThat(tasks.forDevice(school.admin(), pc, "lock", "disk_space", "r", null))
                .isEqualTo(new DeviceTasks.Creation.Invalid("command"));

        // A user limited to the other room reaches neither the device nor its room, nor a device in no room.
        ConsolePrincipal limited = principal(school.id(), school.admin().actor(),
                AccessScope.limited(Set.of(), Set.of(school.otherRoom())));
        assertThat(tasks.forDevice(limited, pc, "lock", null, "r", null))
                .isInstanceOf(DeviceTasks.Creation.NotFound.class);
        assertThat(tasks.forDevice(limited, noRoom, "lock", null, "r", null))
                .isInstanceOf(DeviceTasks.Creation.NotFound.class);
        assertThat(tasks.forRoom(limited, school.room(), "lock", "r", null))
                .isInstanceOf(DeviceTasks.Creation.NotFound.class);
        assertThat(tasks.list(limited, pc)).isEmpty();

        // Cancellation only while waiting.
        DeviceTasks.Task waiting = ((DeviceTasks.Creation.Created) tasks.forDevice(school.admin(), pc, "restart", null,
                "r", null)).tasks().get(0);
        assertThat(tasks.cancel(limited, waiting.id(), "r", null)).isInstanceOf(DeviceTasks.Cancellation.NotFound.class);
        assertThat(tasks.cancel(school.admin(), waiting.id(), "r", null))
                .isInstanceOf(DeviceTasks.Cancellation.Cancelled.class);
        assertThat(records(school.id(), "device.task_cancelled")).isEqualTo(1);
        assertThat(((DeviceTasks.AgentAnswer.Tasks) tasks.fetch(tls(key))).tasks()).isEmpty();
        DeviceTasks.Task delivered = ((DeviceTasks.Creation.Created) tasks.forDevice(school.admin(), pc, "lock", null,
                "r", null)).tasks().get(0);
        tasks.fetch(tls(key));
        assertThat(tasks.cancel(school.admin(), delivered.id(), "r", null))
                .isInstanceOf(DeviceTasks.Cancellation.NotWaiting.class);

        // Expiry: seen 16 minutes later, an unfinished task is expired, no longer delivered nor answerable.
        DeviceTasks later = new DeviceTasks(storage, audit, () -> false, new DeviceAgentIdentity(storage),
                Clock.fixed(Instant.now().plus(Duration.ofMinutes(16)), ZoneOffset.UTC));
        assertThat(later.list(school.admin(), pc).orElseThrow().get(0).state()).isEqualTo("expired");
        assertThat(((DeviceTasks.AgentAnswer.Tasks) later.fetch(tls(key))).tasks()).isEmpty();

        // Another organization's administrator does not find the device or the task.
        School other = school();
        assertThat(tasks.forDevice(other.admin(), pc, "lock", null, "r", null))
                .isInstanceOf(DeviceTasks.Creation.NotFound.class);
        assertThat(tasks.cancel(other.admin(), delivered.id(), "r", null))
                .isInstanceOf(DeviceTasks.Cancellation.NotFound.class);
        assertThat(tasks.list(other.admin(), pc)).isEmpty();
    }

    @Test
    void anInactiveOrCopiedDeviceGetsNoTasksAndAnUnknownKeyIsRefused() {
        School school = school();
        DeviceKeyMaterial.Key copyKey = keys.p256();
        device(school, copyKey, "active", true, school.room());
        assertThat(tasks.fetch(tls(copyKey))).isInstanceOf(DeviceTasks.AgentAnswer.NotActive.class);
        assertThat(tasks.fetch(tls(keys.p256()))).isInstanceOf(DeviceTasks.AgentAnswer.Refused.class);
        assertThat(tasks.report(tls(keys.p256()), UUID.randomUUID(), "maybe", null, null))
                .isEqualTo(new DeviceTasks.AgentAnswer.Invalid("result"));
    }
}
