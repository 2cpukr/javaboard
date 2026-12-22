package com.javaboard.support;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The kind groups of gradle/test-groups.properties ({@code ./gradlew test -Pgroups=quick,performance}) still find
 * their tests: a renamed or moved test would otherwise drop out of its group without a word.
 */
class TestGroupsTest {

    /** Beside "feature", which is every other test. */
    private static final List<String> KINDS = List.of("performance", "screen", "security", "data");

    private static final Path TESTS = Path.of("src/test/java");
    private static final Pattern METHOD = Pattern.compile("void (\\w*InParallel\\w*)\\(");

    @Test
    void everyPatternOfEveryGroupFindsATest() throws IOException {
        var groups = groups();
        assertThat(groups.stringPropertyNames()).contains("quick", "rules", "browser").containsAll(KINDS).doesNotContain("feature");
        var tests = new ArrayList<>(testClasses());
        for (var each : testClasses()) {
            METHOD.matcher(Files.readString(TESTS.resolve(each.replace('.', '/') + ".java"))).results()
                    .forEach(method -> tests.add(each + "." + method.group(1)));
        }
        for (var group : groups.stringPropertyNames()) {
            for (var pattern : patterns(groups, group)) {
                assertThat(tests).as("group %s: %s", group, pattern).anyMatch(name -> matches(pattern, name));
            }
        }
    }

    /** Each test class is of one kind, so the checks of a pull request together run every test once. */
    @Test
    void noTestClassIsOfTwoKinds() throws IOException {
        var groups = groups();
        for (var test : testClasses()) {
            assertThat(KINDS.stream().filter(kind -> patterns(groups, kind).stream().anyMatch(pattern -> matches(pattern, test))))
                    .as(test).hasSizeLessThanOrEqualTo(1);
        }
    }

    private static Properties groups() throws IOException {
        var groups = new Properties();
        try (Reader reader = Files.newBufferedReader(Path.of("gradle/test-groups.properties"))) {
            groups.load(reader);
        }
        return groups;
    }

    private static List<String> patterns(Properties groups, String group) {
        return Arrays.stream(groups.getProperty(group).split(",")).map(String::strip).filter(entry -> !entry.isEmpty()).toList();
    }

    private static boolean matches(String pattern, String name) {
        return Pattern.matches(Arrays.stream(pattern.split("\\*", -1)).map(Pattern::quote)
                .reduce((left, right) -> left + ".*" + right).orElseThrow(), name);
    }

    private static List<String> testClasses() throws IOException {
        try (Stream<Path> files = Files.walk(TESTS)) {
            return files.filter(file -> file.toString().endsWith("Test.java"))
                    .map(file -> TESTS.relativize(file).toString().replace(java.io.File.separatorChar, '.')
                            .replaceAll("\\.java$", ""))
                    .toList();
        }
    }
}
