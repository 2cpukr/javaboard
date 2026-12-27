package com.javaboard.config;

import com.javaboard.support.SourceRules;
import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Every short note has one look (site-ui/toast.js, admin/common-ui/notice.js): none is the browser's own window. */
class ToastRulesTest {

    private static final List<Rule> WINDOWS =
            List.of(new Rule("show it with javaboardToast or adminNotice", "(?<![.\\w])(window\\.)?alert\\("));

    @Test
    void noNoteIsAWindowOfTheBrowser() throws IOException {
        for (String scripts : List.of("src/main/resources/static/admin", "src/main/resources/static/site-ui")) {
            assertThat(SourceRules.violations(Path.of(scripts), ".js", WINDOWS)).isEmpty();
        }
    }
}
