package com.javaboard.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What the build does to the visitors' scripts and stylesheets (gradle/slim-assets.gradle): smaller, nothing lost. */
class SlimAssetsTest {

    private static final Path SOURCES = Path.of("src/main/resources/static/site-ui");
    /** Made slim by their own builds, so they go as they are. */
    private static final Set<String> SLIM_ALREADY = Set.of("editor.js", "code-view.js", "site.css", "themes.css");

    @Test
    void visitorsScriptsGoWithoutTheirComments() throws IOException {
        long written = 0;
        long sent = 0;
        try (var files = Files.list(SOURCES)) {
            for (var file : files.filter(path -> path.toString().matches(".*\\.(js|css)")).toList()) {
                var name = file.getFileName().toString();
                var source = Files.readString(file);
                var built = built(name);
                if (SLIM_ALREADY.contains(name)) {
                    assertThat(built).as(name).isEqualTo(source);
                    continue;
                }
                assertThat(built).as(name).isNotBlank().doesNotContain("\n * ", "\n// ", "\n    ");
                assertThat(built.contains("use strict")).as(name).isEqualTo(source.contains("\"use strict\";"));
                written += source.length();
                sent += built.length();
            }
        }
        assertThat(sent).isPositive().isLessThan(written * 7 / 10);
    }

    @Test
    void whatTheSiteSaysAndTheNamesInAScriptStay() throws IOException {
        assertThat(built("attachments.js")).contains("폴더는 첨부할 수 없습니다.");
        assertThat(built("common.js")).contains("window.javaboardWhenShown=");
        assertThat(built("rich.css")).startsWith(".rich-editor {").contains("var(--jb-page, #fff)");
    }

    private static String built(String name) throws IOException {
        return new ClassPathResource("static/site-ui/" + name).getContentAsString(StandardCharsets.UTF_8);
    }
}
