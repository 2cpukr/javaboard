package com.javaboard.support;

import com.javaboard.support.SourceRules.Rule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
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

    private static final Path TESTS = Path.of("src/test/java");

    /** The files written before the helpers; they move to them when they are changed anyway, and no new one comes in. */
    private static final Path OLD_FILES = Path.of("gradle/test-old-helpers.txt");

    private static final List<Rule> RULES = List.of(
            // A list's containsSubsequence is fine; such lines say so with "// a list, not text".
            new Rule("order in a text: use .satisfies(TextOrder.inOrder(...))",
                    "\\.containsSubsequence\\((?!.*// a list, not text)"));

    @Test
    void testsUseTheSharedHelpers() throws IOException {
        assertThat(violations(TESTS, ".java", RULES)).isEmpty();
    }

    @Test
    void newTestsChangeSettingsThroughTheHelper() throws IOException {
        assertOnlyOldFiles("settings", "UPDATE site_" + "settings", "siteSettings().set(key, value)");
    }

    @Test
    void newTestsMakeAccountsThroughTheHelper() throws IOException {
        assertOnlyOldFiles("accounts", "save\\(new Admin" + "User\\(|new User\\(.*\\.encode\\(|new User\\([^,;]+, hash\\)",
                "members().member(...), members().admin(...) or menuAdmin(...)");
    }

    /** JUnit does not inherit it: without it a class opens a browser where none was asked for, and fails where there is none. */
    @Test
    void everyBrowserTestIsOptIn() throws IOException {
        try (var files = Files.list(TESTS.resolve("com/javaboard/browser"))) {
            var tests = files.filter(file -> file.toString().endsWith("Test.java")).toList();
            assertThat(tests).isNotEmpty();
            for (var test : tests) {
                assertThat(Files.readAllLines(test)).as("%s needs @BrowserTest on its class", test.getFileName()).contains("@BrowserTest");
            }
        }
    }

    /** By name, not by number: a file that moved to the helper does not make room for a new one. */
    private static void assertOnlyOldFiles(String kind, String pattern, String helper) throws IOException {
        var root = TESTS.resolve("com/javaboard");
        var found = violations(TESTS, ".java", List.of(new Rule(kind, pattern))).stream()
                .map(line -> root.relativize(Path.of(line.substring(0, line.indexOf(".java:") + 5))).toString().replace('\\', '/'))
                .distinct().toList();
        var old = Files.readAllLines(OLD_FILES).stream().filter(line -> line.startsWith(kind + " "))
                .map(line -> line.substring(kind.length() + 1)).toList();
        assertThat(found).filteredOn(file -> !old.contains(file)).as("use %s in new tests", helper).isEmpty();
        assertThat(old).filteredOn(file -> !found.contains(file))
                .as("no longer by hand, or gone: take their \"%s\" lines out of %s", kind, OLD_FILES).isEmpty();
        assertThat(old).doesNotHaveDuplicates();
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
