package uz.classguard.policy.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class AppEntriesTest {

    @Test
    void programNamesAndFoldersAreNormalized() {
        assertThat(AppEntries.entries(List.of(" Steam.EXE ", "minecraft", "steam.exe", "C:/Games", "D:\\Roblox\\",
                "/opt/Games", "Notepad++.exe", "My Game (x64).exe")))
                .containsExactly("steam.exe", "minecraft", "c:\\games\\", "d:\\roblox\\", "/opt/games/",
                        "notepad++.exe", "my game (x64).exe");
    }

    @Test
    void anythingElseIsRefusedWithItsPosition() {
        for (String bad : new String[] {"", " ", ".hidden", "game.", "a/b.exe", "*.exe", "c:\\", "/", "c:\\games\\..\\",
                "c:\\a\\\\b\\", "/opt/../etc/", "c:\\ga*mes\\", "x".repeat(101), "c:\\" + "a".repeat(250),
                "game\u0000.exe", "\\\\server\\share\\"}) {
            assertThatThrownBy(() -> AppEntries.entries(List.of("ok.exe", bad))).as(bad)
                    .isInstanceOf(PolicyInvalid.class).extracting(e -> ((PolicyInvalid) e).field()).isEqualTo("apps[2]");
        }
        assertThatThrownBy(() -> AppEntries.entries(java.util.stream.IntStream.range(0, 201)
                .mapToObj(i -> "p" + i + ".exe").toList())).isInstanceOf(PolicyInvalid.class)
                .extracting(e -> ((PolicyInvalid) e).field()).isEqualTo("apps");
        assertThatThrownBy(() -> AppEntries.mode("kill")).isInstanceOf(PolicyInvalid.class)
                .extracting(e -> ((PolicyInvalid) e).field()).isEqualTo("appMode");
    }
}
