package com.javaboard.support;

import org.junit.jupiter.api.Test;
import org.junit.platform.engine.discovery.ClassNameFilter;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.TreeMap;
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

    /** Not a test: takes the pictures of the manual when asked to (scripts/manual-screenshots.sh). */
    private static final String PICTURES_OF_THE_MANUAL = "com.javaboard.manual.AdminManualScreenshots";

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

    /**
     * Each test is of one kind, so the checks of a pull request together run every test once. The tests are those JUnit
     * finds: a class whose name does not end in "Test", which the feature kind would miss, is seen here too.
     */
    @Test
    void everyTestIsOfOneKind() throws IOException {
        var groups = groups();
        var files = testClasses();
        var tests = tests();
        assertThat(tests).hasSizeGreaterThan(files.size());
        var wrong = new TreeMap<String, List<String>>();
        for (var test : tests) { // Gradle runs a nested class with the one around it.
            var kinds = kindsOf(test.getClassName().replaceAll("\\$.*", ""), test.getMethodName(), groups, files);
            if (kinds.size() != 1) {
                wrong.put(test.getClassName() + "." + test.getMethodName(), kinds);
            }
        }
        assertThat(wrong).as("tests of no kind (a test class is named ...Test) or of several (gradle/test-groups.properties)").isEmpty();
    }

    @Test
    void aMethodSentAtTheSameMomentIsOfTheDataKindOnly() throws IOException {
        var groups = groups();
        var files = List.of("com.javaboard.board.AskingSecurityTest", "com.javaboard.board.AskingTest");
        assertThat(kindsOf(files.get(0), "asking", groups, files)).containsExactly("security");
        assertThat(kindsOf(files.get(0), "askingInParallel", groups, files)).containsExactly("data");
        assertThat(kindsOf(files.get(1), "asking", groups, files)).containsExactly("feature");
        assertThat(kindsOf(files.get(1), "askingInParallel", groups, files)).containsExactly("data");
        assertThat(kindsOf("com.javaboard.board.AskingTests", "asking", groups, files)).isEmpty();
    }

    /** The kinds whose run alone has the test: the rules of the test task in build.gradle. */
    private static List<String> kindsOf(String test, String method, Properties groups, List<String> files) {
        var ofData = method.contains("InParallel");
        var kinds = new ArrayList<>(KINDS.stream().filter(kind -> !ofData || kind.equals("data"))
                .filter(kind -> patterns(groups, kind).stream()
                        .anyMatch(pattern -> matches(pattern, test) || matches(pattern, test + "." + method))).toList());
        var named = KINDS.stream().flatMap(kind -> patterns(groups, kind).stream()).anyMatch(pattern -> matches(pattern, test));
        if (!ofData && !named && files.contains(test)) {
            kinds.add("feature");
        }
        return kinds;
    }

    /** Every test method JUnit finds, without running them. */
    private static List<MethodSource> tests() {
        var request = LauncherDiscoveryRequestBuilder.request().selectors(DiscoverySelectors.selectPackage("com.javaboard"))
                .filters(ClassNameFilter.excludeClassNamePatterns(Pattern.quote(PICTURES_OF_THE_MANUAL))).build();
        var plan = LauncherFactory.create().discover(request);
        return plan.getRoots().stream().flatMap(root -> plan.getDescendants(root).stream())
                .flatMap(each -> each.getSource().stream()).filter(MethodSource.class::isInstance).map(MethodSource.class::cast).toList();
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
