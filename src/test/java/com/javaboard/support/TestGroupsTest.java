package com.javaboard.support;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private static final Path TESTS = Path.of("src/test/java");

    @Test
    void everyPatternOfEveryGroupFindsATestClass() throws IOException {
        var groups = new Properties();
        try (Reader reader = Files.newBufferedReader(Path.of("gradle/test-groups.properties"))) {
            groups.load(reader);
        }
        assertThat(groups.stringPropertyNames()).contains("quick", "rules", "performance", "browser");
        var classes = testClasses();
        for (var group : groups.stringPropertyNames()) {
            for (var pattern : Arrays.stream(groups.getProperty(group).split(",")).map(String::strip)
                    .filter(entry -> !entry.isEmpty()).toList()) {
                var regex = Pattern.compile(Arrays.stream(pattern.split("\\*", -1)).map(Pattern::quote)
                        .reduce((left, right) -> left + ".*" + right).orElseThrow());
                assertThat(classes).as("group %s: %s", group, pattern).anyMatch(name -> regex.matcher(name).matches());
            }
        }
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
