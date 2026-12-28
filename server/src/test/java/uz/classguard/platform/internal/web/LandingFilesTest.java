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

/** The public landing page under /welcome/: its page, its plain files of known types, nothing else. */
class LandingFilesTest {

    @TempDir
    Path root;

    private MockMvc landing() throws Exception {
        Path site = Files.createDirectories(root.resolve("landing"));
        Files.writeString(site.resolve("index.html"), "<!doctype html><title>ClassGuard</title>");
        Files.writeString(site.resolve("main.js"), "1");
        Files.writeString(site.resolve("styles.css"), "body{}");
        Files.writeString(site.resolve("README.md"), "notes");
        Files.createDirectories(site.resolve("assets"));
        Files.write(site.resolve("assets/founder-1.webp"), new byte[] {1, 2});
        Files.write(site.resolve("assets/founder-1.jpg"), new byte[] {3});
        Files.writeString(root.resolve("secret.js"), "outside");
        return MockMvcBuilders.standaloneSetup(new LandingFiles(site.toString()))
                .setControllerAdvice(new StorageExceptionHandler()).build();
    }

    @Test
    void thePageItsFilesAndItsPicturesAnswerTheirType() throws Exception {
        MockMvc mvc = landing();
        mvc.perform(get("/welcome")).andExpect(status().isFound()).andExpect(header().string("Location", "/welcome/"));
        mvc.perform(get("/welcome/")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/html;charset=UTF-8"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ClassGuard")));
        mvc.perform(get("/welcome/main.js")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/javascript;charset=UTF-8"));
        mvc.perform(get("/welcome/styles.css")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/css;charset=UTF-8"));
        mvc.perform(get("/welcome/assets/founder-1.webp")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/webp"));
        mvc.perform(get("/welcome/assets/founder-1.jpg")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"));
    }

    @Test
    void unknownTypesHiddenNamesLinksAndPathsOutsideAreNotFound() throws Exception {
        MockMvc mvc = landing();
        Files.createSymbolicLink(root.resolve("landing/linked.js"), root.resolve("secret.js"));
        for (String path : new String[] {"/welcome/README.md", "/welcome/missing.js", "/welcome/..%2Fsecret.js",
                "/welcome/.hidden.js", "/welcome/linked.js", "/welcome/assets/..%2F..%2Fsecret.js", "/welcome/assets/x"}) {
            mvc.perform(get(path)).andExpect(status().isNotFound());
        }
    }

    @Test
    void withoutTheSettingEveryRouteIs404AndABadSettingStopsTheStart() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new LandingFiles(""))
                .setControllerAdvice(new StorageExceptionHandler()).build();
        mvc.perform(get("/welcome")).andExpect(status().isNotFound());
        mvc.perform(get("/welcome/")).andExpect(status().isNotFound());
        mvc.perform(get("/welcome/main.js")).andExpect(status().isNotFound());
        assertThat(LandingFiles.check(null)).isNull();
        assertThatThrownBy(() -> LandingFiles.check("relative/landing")).hasMessageContaining("absolute");
        assertThatThrownBy(() -> LandingFiles.check(root.toString())).hasMessageContaining("index.html");
    }
}
