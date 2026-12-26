package uz.classguard.platform.internal.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Warnings of the Backup page from the state file of classguard-backup (D-216, D-22, D-217); no database. */
class BackupStateTest {

    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    @TempDir
    Path dir;

    private Map<String, Object> read(String json) throws IOException {
        Path file = dir.resolve("status.json");
        Files.writeString(file, json);
        return new BackupState(file, Clock.fixed(NOW, ZoneOffset.UTC)).read();
    }

    private static String step(String at, boolean ok) {
        return "{\"at\":\"" + at + "\",\"ok\":" + ok + ",\"name\":\"20261226T020000Z\",\"bytes\":1048576,"
                + "\"seconds\":12.6,\"message\":\"done\\u0007\"}";
    }

    @SuppressWarnings("unchecked")
    private static java.util.List<String> warnings(Map<String, Object> out) {
        return (java.util.List<String>) out.get("warnings");
    }

    @Test
    void aHealthyBackupHasNoWarning() throws IOException {
        Map<String, Object> out = read("{\"format\":1,\"updatedAt\":\"2026-12-26T11:59:40Z\",\"repository\":\"/mnt/b\","
                + "\"retentionDays\":30,\"baseCount\":31,\"oldestPoint\":\"2026-11-25T02:00:00Z\","
                + "\"base\":" + step("2026-12-26T02:00:00Z", true) + ",\"lastGoodBase\":" + step("2026-12-26T02:00:00Z", true)
                + ",\"wal\":" + step("2026-12-26T11:59:30Z", true) + ",\"verify\":" + step("2026-12-26T02:10:00Z", true)
                + ",\"config\":" + step("2026-12-26T02:05:00Z", true)
                + ",\"restoreTest\":" + step("2026-12-01T09:00:00Z", true)
                + ",\"freeBytes\":500,\"totalBytes\":1000}");
        assertThat(warnings(out)).isEmpty();
        assertThat(out.get("baseCount")).isEqualTo(31);
        assertThat(out.get("oldestPoint")).isEqualTo("2026-11-25T02:00:00Z");
        @SuppressWarnings("unchecked")
        Map<String, Object> base = (Map<String, Object>) out.get("lastBase");
        assertThat(base).containsEntry("bytes", 1048576L).containsEntry("seconds", 13L).containsEntry("message", "done");
    }

    @Test
    void oldOrFailedStepsGiveTheirWarnings() throws IOException {
        Map<String, Object> out = read("{\"base\":" + step("2026-12-25T02:00:00Z", false)
                + ",\"lastGoodBase\":" + step("2026-12-24T02:00:00Z", true)
                + ",\"wal\":" + step("2026-12-26T11:54:00Z", true) + ",\"walError\":" + step("2026-12-26T11:55:00Z", false)
                + ",\"verify\":" + step("2026-12-26T02:10:00Z", false)
                + ",\"restoreTest\":" + step("2026-11-01T09:00:00Z", true)
                + ",\"freeBytes\":50,\"totalBytes\":1000}");
        assertThat(warnings(out)).containsExactly("base_missing", "base_failed", "wal_stale",
                "wal_error", "verify_failed", "config_missing", "restore_test_missing", "space_low");
    }

    @Test
    void missingConfigurationFileOrDamagedState() throws IOException {
        assertThat(new BackupState(null, Clock.systemUTC()).read())
                .containsEntry("configured", false).containsEntry("warnings", java.util.List.of("not_configured"));
        assertThat(new BackupState(dir.resolve("none.json"), Clock.systemUTC()).read().get("warnings"))
                .isEqualTo(java.util.List.of("state_missing"));
        assertThat(read("{not json").get("warnings")).isEqualTo(java.util.List.of("state_missing"));
        assertThat(warnings(read("{\"restoreTest\":" + step("2026-12-20T09:00:00Z", false) + "}")))
                .contains("restore_test_failed").doesNotContain("restore_test_missing");
        assertThatThrownBy(() -> BackupConfiguration.stateFile("relative/status.json"))
                .hasMessage("classguard.backup.state-file: must be an absolute path");
        assertThat(BackupConfiguration.stateFile(" ")).isNull();
    }
}
