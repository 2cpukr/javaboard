package com.javaboard.config;

import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static com.javaboard.support.SourceRules.matches;
import static com.javaboard.support.SourceRules.violations;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Module boundaries that the code keeps (AGENTS.md "3"): services do not reach into the web layer, member accounts are
 * read through the member module ({@code MemberRecords}), and settings are read through {@code SettingCache}, which
 * empties every cached value once a setting is saved.
 */
class ModuleBoundaryTest {

    private static final Path MAIN_JAVA = Path.of("src/main/java/com/javaboard");

    @Test
    void servicesDoNotImportControllers() throws IOException {
        assertThat(violations(MAIN_JAVA.resolve("service"), ".java",
                List.of(new Rule("service imports a controller", "^import com\\.javaboard\\.controller\\.")))).isEmpty();
    }

    /** Authentication, administrator accounts and the point balance (a column of the account) keep their own queries. */
    @Test
    void otherFeaturesReadMembersThroughTheMemberModule() throws IOException {
        var rule = List.of(new Rule("reads member accounts directly (use MemberRecords)",
                "^import com\\.javaboard\\.repository\\.member\\.UserRepository;"));
        var allowed = List.of("service/member/", "service/point/", "service/admin/");
        var found = violations(MAIN_JAVA.resolve("service"), ".java", rule).stream()
                .filter(line -> allowed.stream().noneMatch(line::contains)).toList();
        assertThat(found).isEmpty();
    }

    @Test
    void settingsAreCachedThroughTheSettingCache() throws IOException {
        var rule = List.of(new Rule("makes its own CachedSetting (use SettingCache)", "new CachedSetting<"));
        var found = violations(MAIN_JAVA, ".java", rule).stream()
                .filter(line -> !line.contains("service/settings/SettingCache.java")).toList();
        assertThat(found).isEmpty();
    }

    @Test
    void theRulesCatchWhatTheyDescribe() {
        assertThat(matches(List.of(new Rule("", "new CachedSetting<")),
                "this.size = new CachedSetting<>(repository, KEY, parser, 10, ttl);")).isTrue();
        assertThat(matches(List.of(new Rule("", "^import com\\.javaboard\\.controller\\.")),
                "import com.javaboard.controller.board.AttachmentController;")).isTrue();
    }
}
