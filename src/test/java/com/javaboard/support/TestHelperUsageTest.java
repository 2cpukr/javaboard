package com.javaboard.support;

import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static com.javaboard.support.SourceRules.matches;
import static com.javaboard.support.SourceRules.violations;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Forms the tests leave for a shared helper, because the plain form made the suite slow: AssertJ's
 * {@code containsSubsequence} copies the rest of the text for each piece (20 seconds on one admin page), so page
 * order is checked with {@link TextOrder#inOrder} (design review 07). Settings are changed with
 * {@code siteSettings()} ({@link TestSettings}, put back after the test), not with SQL, and members and administrators
 * are made with {@code members()} and {@code menuAdmin()}, not by hand (design review 08 R10).
 */
class TestHelperUsageTest {

    /** Test files that still change settings with SQL; they move to {@code siteSettings()} a module at a time. */
    private static final int OLD_SETTING_SQL_FILES = 52;

    /** Test files that still make accounts by hand; they move to {@code members()} when they are changed anyway. */
    private static final int OLD_ACCOUNT_FILES = 112;

    private static final List<Rule> RULES = List.of(
            // A list's containsSubsequence is fine; such lines say so with "// a list, not text".
            new Rule("order in a text: use .satisfies(TextOrder.inOrder(...))",
                    "\\.containsSubsequence\\((?!.*// a list, not text)"));

    @Test
    void testsUseTheSharedHelpers() throws IOException {
        assertThat(violations(Path.of("src/test/java"), ".java", RULES)).isEmpty();
    }

    @Test
    void newTestsChangeSettingsThroughTheHelper() throws IOException {
        assertThat(filesWith("UPDATE site_" + "settings")).as("use siteSettings().set(key, value) in new tests")
                .hasSizeLessThanOrEqualTo(OLD_SETTING_SQL_FILES);
    }

    @Test
    void newTestsMakeAccountsThroughTheHelper() throws IOException {
        assertThat(filesWith("save\\(new Admin" + "User\\(|new User\\(.*\\.encode\\(|new User\\([^,;]+, hash\\)"))
                .as("use members().member(...), members().admin(...) or menuAdmin(...) in new tests")
                .hasSizeLessThanOrEqualTo(OLD_ACCOUNT_FILES);
    }

    private static List<String> filesWith(String pattern) throws IOException {
        return violations(Path.of("src/test/java"), ".java", List.of(new Rule("shared helper", pattern)))
                .stream().map(line -> line.substring(0, line.indexOf(".java:") + 5)).distinct().toList();
    }

    @Test
    void theRulesCatchWhatTheyDescribe() {
        assertThat(matches(RULES, "assertThat(html).contains" + "Subsequence(\"a\", \"b\");")).isTrue();
        assertThat(matches(RULES, "assertThat(html).satisfies(inOrder(\"a\", \"b\"));")).isFalse();
        assertThat(matches(RULES, "assertThat(ids).contains" + "Subsequence(1, 2); // a list, not text")).isFalse();
    }

    @Test
    void inOrderFindsThePiecesOneAfterAnother() {
        assertThat("<h1>제목</h1><ul id=\"list\">").satisfies(TextOrder.inOrder("<h1", "제목", "id=\"list\""));
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        assertThat("<ul id=\"list\"><h1>").satisfies(TextOrder.inOrder("<h1", "id=\"list\"")))
                .isInstanceOf(AssertionError.class).hasMessageContaining("piece 2").hasMessageContaining("is not found after \"<h1\"");
    }
}
