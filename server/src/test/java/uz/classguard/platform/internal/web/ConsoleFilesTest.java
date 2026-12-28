package uz.classguard.platform.internal.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Delivery of the built console (ADR-003): only its pages and plain asset names of known types. */
class ConsoleFilesTest {

    @TempDir
    Path build;

    private MockMvc console() throws Exception {
        Files.writeString(build.resolve("index.html"), "<!doctype html><div id=\"root\"></div>");
        Files.createDirectories(build.resolve("assets"));
        Files.writeString(build.resolve("assets/index-a1.js"), "console.log(1)");
        Files.writeString(build.resolve("assets/index-a1.css"), "body{}");
        Files.writeString(build.resolve("assets/notes.txt"), "x");
        Files.writeString(build.resolve("secret.js"), "outside");
        return MockMvcBuilders.standaloneSetup(new ConsoleFiles(build.toString()))
                .setControllerAdvice(new StorageExceptionHandler()).build();
    }

    @Test
    void pagesAnswerTheConsoleAndAssetsTheirType() throws Exception {
        MockMvc mvc = console();
        for (String page : new String[] {"/", "/sign-in", "/devices", "/devices/3f1c", "/groups", "/groups/x", "/policies",
            "/policies/p", "/structure", "/departments", "/departments/d", "/enrollment-tokens", "/organization", "/organizations", "/backup", "/inquiries", "/subscription", "/subscriptions", "/subscriptions/s", "/audit", "/integrations", "/roles", "/users", "/directory", "/profile"}) {
            mvc.perform(get(page)).andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "text/html;charset=UTF-8"))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("root")));
        }
        mvc.perform(get("/assets/index-a1.js")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/javascript;charset=UTF-8"));
        mvc.perform(get("/assets/index-a1.css")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/css;charset=UTF-8"));
    }

    @Test
    void unknownTypesHiddenNamesAndPathsOutsideAreNotFound() throws Exception {
        MockMvc mvc = console();
        for (String path : new String[] {"/assets/notes.txt", "/assets/missing.js", "/assets/..%2Fsecret.js",
                "/assets/.hidden.js", "/assets/index-a1"}) {
            mvc.perform(get(path)).andExpect(status().isNotFound());
        }
    }

    @Test
    void withoutTheSettingEveryConsoleRouteIs404AndABadSettingStopsTheStart() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ConsoleFiles(""))
                .setControllerAdvice(new StorageExceptionHandler()).build();
        mvc.perform(get("/devices")).andExpect(status().isNotFound());
        mvc.perform(get("/assets/index-a1.js")).andExpect(status().isNotFound());
        assertThat(ConsoleFiles.check(null)).isNull();
        assertThatThrownBy(() -> ConsoleFiles.check("relative/dist")).hasMessageContaining("absolute");
        assertThatThrownBy(() -> ConsoleFiles.check(build.toString())).hasMessageContaining("index.html");
    }

    @Test
    void aLinkedFileIsNotServed() throws Exception {
        MockMvc mvc = console();
        Files.createSymbolicLink(build.resolve("assets/linked.js"), build.resolve("secret.js"));
        mvc.perform(get("/assets/linked.js")).andExpect(status().isNotFound());
    }
}
