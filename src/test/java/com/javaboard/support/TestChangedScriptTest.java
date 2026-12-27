package com.javaboard.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code scripts/test-changed.py} runs the tests that belong to a change: it picks them by folder, so a test left in
 * another feature's folder would be skipped while its feature is broken, and nobody would know before the pull request.
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class TestChangedScriptTest {

    private static final String MAIN = "src/main/java/com/javaboard/";
    private static final String TEMPLATES = "src/main/resources/templates/";
    private static final String EDITOR = "src/main/resources/static/site-ui/editor.js";
    private static final String EDITOR_TEST = "src/test/java/com/javaboard/browser/EditorBrowserTest.java";
    private static final Path SCRIPT = Path.of("scripts/test-changed.py");

    @Test
    void aChangedServiceRunsTheTestsOfItsFeatureWhereverTheyAre() throws Exception {
        assertThat(groups(MAIN + "service/poll/PollService.java")).contains("poll", "app", "quick").doesNotContain("board");
        assertThat(groups(MAIN + "service/member/MemberSuspensions.java")).contains("member", "app",
                "com.javaboard.controller.admin.account.AdminUserManagementTest");
        assertThat(groups(MAIN + "service/editor/RichDocuments.java")).contains("editor");
        assertThat(groups(MAIN + "service/board/ArticleService.java")).contains("board", "poll", "market", "qna", "attachment");
    }

    @Test
    void aChangedControllerRunsTheFeaturesItCalls() throws Exception {
        assertThat(groups(MAIN + "controller/board/PollController.java")).contains("board", "poll");
        assertThat(groups(MAIN + "controller/app/message/AppMessageController.java")).contains("app", "message");
        // The app's controllers are in feature folders; a service only they call still runs the app's tests.
        assertThat(groups(MAIN + "controller/app/board/AppPollController.java")).contains("app", "poll",
                "com.javaboard.config.ApiListTest");
        assertThat(groups("docs/API.md")).contains("com.javaboard.config.ApiListTest");
        assertThat(groups(MAIN + "controller/admin/member/MemberApiController.java"))
                .contains("member", "com.javaboard.controller.admin.Admin*").doesNotContain("admin");
        assertThat(groups("src/main/resources/templates/board/view.html")).contains("board", "poll", "attachment");
    }

    @Test
    void sharedGroundRunsEveryTest() throws Exception {
        assertThat(run(Path.of(""), SCRIPT, "--files", MAIN + "config/SecurityConfig.java")).contains("Every test: 1 change");
        assertThat(run(Path.of(""), SCRIPT, "--files", "src/test/java/com/javaboard/controller/board/BoardWebTest.java"))
                .contains("Every test: 1 change");
    }

    @Test
    void theVersionLineOfTheBuildAloneRunsNothingMore(@TempDir Path site) throws Exception {
        var script = repository(site);
        var build = site.resolve("build.gradle");

        Files.writeString(build, "group = 'a'\nversion = '0.1.02-beta'\n");
        assertThat(run(site, script, "--base", "HEAD", "--dry-run")).contains("only the version", "Groups: quick");

        Files.writeString(build, "group = 'b'\nversion = '0.1.02-beta'\n");
        assertThat(run(site, script, "--base", "HEAD", "--dry-run")).contains("Every test: 1 change");
    }

    /** The switch of support/BrowserTest reaches Gradle; without it the browser tests are skipped and the run still passes. */
    @Test
    void browserTestsRunWithWhateverElseTheChangeRuns(@TempDir Path site) throws Exception {
        repository(site);
        var all = "true test -Pgroups=browser";
        assertThat(ran(site, "--browser", EDITOR)).containsExactly("true test -Pgroups=browser,quick");
        assertThat(ran(site, "--browser", TEMPLATES + "board/view.html")).containsExactly("true test -Pgroups=board,browser,quick");
        // Shared ground: every test, then the browser tests in a run of their own.
        for (var shared : List.of(TEMPLATES + "admin/layout.html", TEMPLATES + "fragments/form.html", TEMPLATES + "home.html",
                MAIN + "config/SecurityConfig.java", "src/main/resources/db/migration/V1__first.sql",
                "src/testFixtures/java/com/javaboard/support/BrowserTestSupport.java")) {
            assertThat(ran(site, "--browser", shared)).as(shared).containsExactly("- test", all);
        }
        assertThat(ran(site, "--browser", TEMPLATES + "admin/layout.html", EDITOR)).containsExactly("- test", all);
    }

    @Test
    void aChangedBrowserTestRunsWithoutTheOthers(@TempDir Path site) throws Exception {
        repository(site);
        assertThat(ran(site, "--browser", EDITOR_TEST))
                .containsExactly("true test -Pgroups=com.javaboard.browser.EditorBrowserTest,quick");
        assertThat(ran(site, "--browser", EDITOR_TEST, "src/test/java/com/javaboard/support/SomeTest.java"))
                .containsExactly("- test", "true test -Pgroups=com.javaboard.browser.EditorBrowserTest");
    }

    @Test
    void withoutTheOptionItSaysTheBrowserTestsAreLeftOut(@TempDir Path site) throws Exception {
        var script = repository(site);
        for (var changed : List.of(EDITOR, TEMPLATES + "admin/layout.html", EDITOR_TEST)) {
            assertThat(ran(site, "--base=HEAD", changed)).as(changed).hasSize(1).first().asString().startsWith("- test");
            assertThat(run(site, script, "--files", changed)).as(changed).contains("Left out: the browser tests");
        }
        assertThat(ran(site, "--browser", MAIN + "service/board/ArticleService.java")).hasSize(1).first().asString().startsWith("- test");
        assertThat(run(site, script, "--files", MAIN + "service/board/ArticleService.java")).doesNotContain("Left out");
    }

    @Test
    void aFailureStopsBeforeTheBrowserTestsAndIsTheAnswer(@TempDir Path site) throws Exception {
        var script = repository(site);
        change(site, TEMPLATES + "admin/layout.html");
        Files.writeString(site.resolve("fails"), "");
        var process = process(site, List.of("python3", "-B", script.toString(), "--base", "HEAD", "--browser")).start();
        assertThat(new String(process.getInputStream().readAllBytes())).contains("The browser tests did not run");
        assertThat(process.waitFor()).isEqualTo(3);
        assertThat(Files.readAllLines(site.resolve("ran"))).containsExactly("- test");
    }

    /** What the script gives Gradle for these changes, a line for each run: the browser switch ("-" when not set) and the arguments. */
    private static List<String> ran(Path site, String option, String... changed) throws Exception {
        git(site, "clean", "-fdq");
        for (var file : changed) {
            change(site, file);
        }
        run(site, site.resolve("scripts/test-changed.py"), "--base", "HEAD", option);
        return Files.readAllLines(site.resolve("ran"));
    }

    private static void change(Path site, String file) throws IOException {
        Files.createDirectories(site.resolve(file).getParent());
        Files.writeString(site.resolve(file), "changed");
    }

    /** A small repository with the script and a gradlew that only writes down how it was called. */
    private static Path repository(Path site) throws Exception {
        Files.createDirectories(site.resolve("scripts"));
        Files.createDirectories(site.resolve("src/test/java/com/javaboard/board"));
        Files.writeString(site.resolve("src/test/java/com/javaboard/board/BoardTest.java"), "");
        Files.writeString(site.resolve("build.gradle"), "group = 'a'\nversion = '0.1.01-beta'\n");
        Files.writeString(site.resolve(".gitignore"), "fails\n");
        Files.writeString(site.resolve("gradlew"), """
                #!/bin/sh
                echo "${JAVABOARD_BROWSER_TESTS:--} $*" >> ran
                [ ! -e fails ] || exit 3
                """);
        assertThat(site.resolve("gradlew").toFile().setExecutable(true)).isTrue();
        var script = Files.copy(SCRIPT, site.resolve("scripts/test-changed.py"));
        git(site, "init", "-q");
        git(site, "add", ".");
        git(site, "-c", "user.name=test", "-c", "user.email=test@example.com", "commit", "-q", "-m", "first");
        return script;
    }

    /** The folder itself is for tests of the whole admin area; a menu's tests are in the folder of its controllers. */
    @Test
    void theTestsOfAnAdminMenuAreInItsFolder() throws IOException {
        assertThat(testsIn("controller/admin")).as("move it to controller/admin/<feature>").allMatch(name -> name.startsWith("Admin"));
    }

    /** A test in controller/board named after another feature belongs in that feature's folder. */
    @Test
    void theBoardFolderHoldsNoTestsOfOtherFeatures() throws IOException {
        // How the boards treat members (blocked ones, levels), and "Post" is an article here.
        var ofBoards = List.of("MemberBlockTest", "MemberLevelBoardTest");
        try (Stream<Path> features = Files.list(Path.of(MAIN, "service"))) {
            var others = features.filter(Files::isDirectory).map(each -> each.getFileName().toString())
                    .filter(each -> !List.of("board", "post", "admin").contains(each)).toList();
            assertThat(testsIn("controller/board")).filteredOn(name -> !ofBoards.contains(name))
                    .as("move it to controller/<feature>")
                    .noneMatch(name -> others.stream().anyMatch(name.replaceAll("(?<=[a-z])(?=[A-Z]).*", "").toLowerCase()::equals));
        }
    }

    private static List<String> testsIn(String folder) throws IOException {
        try (Stream<Path> files = Files.list(Path.of("src/test/java/com/javaboard", folder))) {
            return files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith("Test.java"))
                    .map(name -> name.substring(0, name.length() - ".java".length())).toList();
        }
    }

    /** What the script would run for a changed file. */
    private static List<String> groups(String file) throws Exception {
        var command = run(Path.of(""), SCRIPT, "--files", file).lines().filter(line -> line.startsWith("$ ")).findFirst().orElseThrow();
        assertThat(command).as(file).contains("-Pgroups=");
        return Arrays.asList(command.substring(command.indexOf("-Pgroups=") + "-Pgroups=".length()).split(","));
    }

    private static String run(Path folder, Path script, String... arguments) throws Exception {
        var command = new ArrayList<>(List.of("python3", "-B", script.toAbsolutePath().toString()));
        command.addAll(List.of(arguments));
        return output(folder, command);
    }

    private static void git(Path folder, String... arguments) throws Exception {
        var command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        output(folder, command);
    }

    private static String output(Path folder, List<String> command) throws Exception {
        var running = process(folder, command).start();
        var output = new String(running.getInputStream().readAllBytes());
        assertThat(running.waitFor()).as(output).isZero();
        return output;
    }

    private static ProcessBuilder process(Path folder, List<String> command) {
        var process = new ProcessBuilder(command).directory(folder.toAbsolutePath().toFile()).redirectErrorStream(true);
        // A git hook or a shell with these set would point git at another repository; the switch is the script's to set.
        process.environment().keySet().removeIf(name -> name.startsWith("GIT_") || name.startsWith("SPRING_DATASOURCE")
                || name.equals("JAVABOARD_BROWSER_TESTS"));
        return process;
    }
}
