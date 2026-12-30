package com.javaboard.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code update-build.sh} and {@code auto-build.sh} with {@code deploy/check-source.sh}: a git folder whose GitHub is a folder beside it, a curl
 * that answers what the test wrote as GitHub's API, and a Gradle that only notes that it ran.
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class CheckSourceTest {

    private static final String PULLS = "pulls?state=closed&base=main&sort=updated&direction=desc&per_page=100&page=1";

    @TempDir
    private Path temp;

    /** The repository on GitHub, and the folder that was cloned from it. */
    private Path github;
    private Path source;
    private final List<String> merged = new ArrayList<>();

    @BeforeEach
    void aSiteBuiltOnce() throws Exception {
        var tools = Files.createDirectory(temp.resolve("tools"));
        Files.createDirectory(temp.resolve("api"));
        executable(tools.resolve("curl"), """
                #!/bin/sh
                [ ! -f "$T/offline" ] || { printf 000; exit 6; }
                while [ $# -gt 1 ]; do [ "$1" != -o ] || out=$2; shift; done
                answer="$T/api/$(echo "${1#https://api.github.com/repos/owner/site/}" | tr '/?' '__')"
                if [ -f "$T/limit" ]; then echo '{}' > "$out"; printf 403
                elif [ -f "$answer" ]; then cp "$answer" "$out"; printf 200
                else echo '{}' > "$out"; printf 404; fi
                """);
        executable(tools.resolve("id"), "#!/bin/sh\necho 1000\n");
        github = Files.createDirectory(temp.resolve("github"));
        git(github, "init", "-q", "-b", "main");
        executable(github.resolve("gradlew"), """
                #!/bin/sh
                echo built >> "$T/builds"
                mkdir -p build/libs && echo jar > build/libs/site.jar
                """);
        Files.createDirectory(github.resolve("deploy"));
        for (var script : List.of("update-build.sh", "auto-build.sh", "deploy/build-lock.sh")) {
            executable(github.resolve(script), Files.readString(Path.of(script)));
        }
        executable(github.resolve("deploy/check-source.sh"), Files.readString(Path.of("deploy/check-source.sh")));
        Files.writeString(github.resolve(".gitignore"), "build/\n");
        Files.writeString(github.resolve("create-admin.sh"), "#!/bin/sh\n");
        git(github, "add", "-A");
        git(github, "commit", "-q", "-m", "first");
        merged.add(git(github, "rev-parse", "HEAD"));
        answerPulls();
        tests("success");

        source = temp.resolve("my site");
        git(temp, "clone", "-q", github.toString(), source.toString());
        git(source, "remote", "set-url", "origin", "https://github.com/owner/site.git");
        git(source, "config", "url." + github + ".insteadOf", "https://github.com/owner/site.git");
        assertThat(build(0)).contains("같은 코드이고, GitHub 테스트를 통과했습니다").doesNotContain("지난 빌드 뒤");
    }

    @Test
    void itListsThePullRequestsSinceTheLastBuild() throws Exception {
        mergePullRequest(7, "Good \u001b[2Jtitle");
        mergePullRequest(8, "Better title");
        pull();
        assertThat(build(0)).contains("#7 Good [2Jtitle", "GitHub 테스트를 통과했습니다")
                .satisfies(inOrder("지난 빌드 뒤 들어온 PR", "#8 Better title", "#7 Good"));
        assertThat(build(0)).as("nothing new").contains("같은 코드").doesNotContain("지난 빌드 뒤");

        mergePullRequest(9, "Not pulled yet");
        assertThat(build(0)).contains("최신 코드가 아닙니다", "새 코드가 1개", "git -C " + source + " pull",
                "지금 이 폴더의 코드: GitHub 테스트를 통과했습니다").doesNotContain("#9");
    }

    @Test
    void codeThatCameInWithoutAPullRequestStopsTheBuildUntilSomebodyLooked() throws Exception {
        mergePullRequest(7, "Good title");
        var hidden = commit("tidy up");
        answer("commits/" + hidden + "/pulls", "[]");
        tests("success");
        pull();
        assertThat(build(1)).contains("PR 없이 main에 들어온 코드가 있습니다", "tidy up", "/commit/" + hidden,
                "#7 Good title", "--anyway").doesNotContain("- tidy up");
        assertThat(builds()).as("Gradle did not run").isEqualTo(1);
        assertThat(source.resolve("build/update-ready")).as("update-switch.sh takes no older jar").doesNotExist();
        assertThat(build(1)).as("still not looked at").contains("tidy up");

        assertThat(build(0, "--anyway")).contains("tidy up", "통과하지 않은 코드일 수 있습니다", "새 jar를 만들었습니다");
        assertThat(build(0)).doesNotContain("tidy up");
    }

    @Test
    void aPullRequestMergedByRebaseIsAskedForCommitByCommit() throws Exception {
        var first = commit("part one");
        answer("commits/" + first + "/pulls", "[{\"merged_at\": \"2026-12-22T00:00:00Z\"}]");
        merged.add(commit("part two"));
        answerPulls();
        tests("success");
        pull();
        assertThat(build(0)).contains("part one", "part two");
    }

    @Test
    void codeOnlyInThisFolderStopsTheBuild() throws Exception {
        Files.writeString(source.resolve("gradlew"), "#!/bin/sh\n");
        Files.createDirectories(source.resolve("src"));
        Files.writeString(source.resolve("src/New.java"), "");
        Files.writeString(source.resolve("notes.txt"), "not part of a build");
        assertThat(build(1)).contains("이 폴더에서만 바뀐 파일", "gradlew", "src/New.java")
                .doesNotContain("notes.txt", "같은 코드");
        git(source, "checkout", "-q", "gradlew");
        git(source, "add", "src");
        git(source, "commit", "-q", "-m", "only here");
        assertThat(build(1)).contains("main에 없는 커밋이 있습니다", "only here").doesNotContain("같은 코드");
        assertThat(build(0, "--anyway")).contains("only here");
        assertThat(build(1)).as("not on GitHub is told each time").contains("only here");
    }

    /** INSTALL.md 6 says to delete it once there is an administrator. */
    @Test
    void theDeletedAdministratorScriptStopsNeitherTheBuildNorAPull() throws Exception {
        Files.delete(source.resolve("create-admin.sh"));
        assertThat(build(0)).contains("같은 코드");

        Files.writeString(github.resolve("create-admin.sh"), "#!/bin/sh\n# newer\n");
        git(github, "add", "-A");
        mergePullRequest(7, "Good title");
        pull();
        assertThat(build(0)).contains("#7 Good title");

        Files.writeString(source.resolve("create-admin.sh"), "#!/bin/sh\n# changed here\n");
        assertThat(build(1)).as("changed is not deleted").contains("이 폴더에서만 바뀐 파일", "create-admin.sh");
        Files.delete(source.resolve("create-admin.sh"));
        Files.delete(source.resolve("gradlew"));
        assertThat(build(1)).as("any other file that is gone").contains("gradlew").doesNotContain("create-admin.sh");
    }

    @Test
    void aHistoryThatWasRewrittenStopsTheBuild() throws Exception {
        mergePullRequest(7, "Good title");
        pull();
        build(0);
        git(github, "reset", "-q", "--hard", "HEAD~1");
        mergePullRequest(8, "In its place");
        git(source, "fetch", "-q", "origin");
        git(source, "reset", "-q", "--hard", "origin/main");
        assertThat(build(1)).contains("사라졌습니다", "#8 In its place");
    }

    @Test
    void failedTestsStopTheBuildAndRunningOnesAreSaid() throws Exception {
        tests("failure");
        assertThat(build(1)).contains("같은 코드이고, GitHub 테스트가 실패했습니다", "--anyway").doesNotContain("git pull");
        answer(testsOf(git(github, "rev-parse", "HEAD")), "{\"workflow_runs\": [{\"conclusion\": null}]}");
        assertThat(build(0)).contains("아직 끝나지 않았습니다");
        answer(testsOf(git(github, "rev-parse", "HEAD")), "{\"workflow_runs\": []}");
        assertThat(build(0)).contains("테스트 기록은 없습니다");
    }

    @Test
    void failedTestsOfOldCodeAskForAPullWhenNewerCodeIsThere() throws Exception {
        tests("failure");
        mergePullRequest(7, "The fix");
        assertThat(build(1)).satisfies(inOrder("최신 코드가 아닙니다", "git -C " + source + " pull",
                        "지금 이 폴더의 코드: GitHub 테스트가 실패했습니다", "최신 코드: GitHub 테스트를 통과했습니다",
                        "위의 git pull을 한 뒤 다시 실행하세요"))
                .doesNotContain("--anyway");
        assertThat(builds()).as("Gradle did not run").isEqualTo(1);

        tests("failure");
        assertThat(build(1)).as("a pull does not help").contains("최신 코드: GitHub 테스트가 실패했습니다", "--anyway")
                .doesNotContain("다시 실행하세요");

        tests("success");
        Files.writeString(source.resolve("gradlew"), "#!/bin/sh\n");
        assertThat(build(1)).as("somebody has to look first").contains("이 폴더에서만 바뀐 파일", "--anyway")
                .doesNotContain("다시 실행하세요");
        git(source, "checkout", "-q", "gradlew");
        pull();
        assertThat(build(0)).contains("같은 코드이고, GitHub 테스트를 통과했습니다", "#7 The fix");
    }

    @Test
    void withoutAnAnswerFromGitHubItStopsAndLooksAgainNextTime() throws Exception {
        mergePullRequest(7, "Good title");
        pull();
        Files.writeString(temp.resolve("limit"), "");
        assertThat(build(1)).contains("확인하지 못했습니다(응답 403)");
        Files.move(temp.resolve("limit"), temp.resolve("offline"));
        assertThat(build(1)).contains("확인하지 못했습니다(응답 000)");
        assertThat(build(0, "--anyway")).contains("새 jar를 만들었습니다");
        Files.delete(temp.resolve("offline"));
        assertThat(build(0)).as("not lost by the build that could not look").contains("#7 Good title");
    }

    @Test
    void othersMayWorkWithoutPullRequestsOrWithoutGitHub() throws Exception {
        // A repository that never merged a pull request: its commits are listed, not refused.
        answer(PULLS, "[]");
        commit("my own site");
        tests("success");
        pull();
        assertThat(build(0)).contains("PR을 쓰지 않는 저장소", "my own site");

        // Private: git still compares, GitHub's API says 404.
        Files.delete(temp.resolve("api").resolve(name(PULLS)));
        commit("still my own site");
        pull();
        assertThat(build(0)).contains("같은 코드", "비공개 저장소라");

        git(source, "remote", "set-url", "origin", "https://user:secret@example.com/site.git");
        assertThat(build(0)).contains("GitHub에서 받은 폴더가 아니라").doesNotContain("secret");
        assertThat(build(1, "--any")).contains("사용법");
    }

    @Test
    void theAutomaticBuildTakesNewCodeOnceAndIsSilentWithoutAny() throws Exception {
        assertThat(autoBuild(0)).as("built by hand before").contains("새 jar를 만들었습니다");
        assertThat(autoBuild(0)).isEmpty();
        assertThat(builds()).isEqualTo(2);

        mergePullRequest(7, "Good title");
        assertThat(autoBuild(0)).containsPattern("\\[\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d]")
                .satisfies(inOrder("#7 Good title", "새 jar를 만들었습니다", "update-switch.sh"));
        assertThat(git(source, "rev-parse", "HEAD")).isEqualTo(git(github, "rev-parse", "HEAD"));
        assertThat(autoBuild(0)).isEmpty();
        assertThat(builds()).isEqualTo(3);

        Files.delete(source.resolve("build/update-ready"));
        assertThat(autoBuild(0)).as("what was built is gone").contains("새 jar를 만들었습니다");
    }

    @Test
    void theAutomaticBuildWaitsForTheTestsAndSaysWhatStopsItOnce() throws Exception {
        autoBuild(0);
        mergePullRequest(7, "Good title");
        tests("failure");
        assertThat(autoBuild(1)).contains("GitHub 테스트가 실패했습니다");
        assertThat(autoBuild(1)).as("the same again").isEmpty();
        answer(testsOf(git(github, "rev-parse", "HEAD")), "{\"workflow_runs\": [{\"conclusion\": null}]}");
        assertThat(autoBuild(1)).contains("다음번에 만듭니다").doesNotContain("--anyway");
        assertThat(builds()).isEqualTo(2);
        assertThat(source.resolve("build/update-ready")).as("the version built before can still be switched to").exists();

        tests("success");
        assertThat(autoBuild(0)).contains("#7 Good title", "새 jar를 만들었습니다");

        git(source, "checkout", "-q", "HEAD~1");
        assertThat(autoBuild(1)).as("put back to an older version by hand").contains("새 코드를 받지 못했습니다", "git -C " + source + " pull");
        assertThat(autoBuild(1)).isEmpty();
        assertThat(builds()).isEqualTo(3);
    }

    @Test
    @EnabledOnOs(OS.LINUX)
    void onlyOneBuildAtATime() throws Exception {
        mergePullRequest(7, "Good title");
        var other = new ProcessBuilder("flock", source.resolve("build/update.lock").toString(), "sh", "-c", "echo held; read x").start();
        try {
            assertThat(other.getInputStream().read()).isPositive();
            assertThat(autoBuild(0)).isEmpty();
            assertThat(git(source, "log", "--format=%s")).as("no pull under a running build").doesNotContain("#7");
            assertThat(build(1)).contains("다른 빌드");
            assertThat(source.resolve("build/update-ready")).exists();
        } finally {
            other.getOutputStream().close();
            other.waitFor();
        }
        assertThat(autoBuild(0)).contains("#7 Good title");
    }

    private void mergePullRequest(int number, String title) throws Exception {
        git(github, "checkout", "-q", "-b", "pr" + number);
        commit("work of " + number);
        git(github, "checkout", "-q", "main");
        git(github, "merge", "-q", "--no-ff", "-m", "Merge pull request #" + number + " from owner/pr" + number,
                "-m", title, "pr" + number);
        merged.add(git(github, "rev-parse", "HEAD"));
        answerPulls();
        tests("success");
    }

    private String commit(String message) throws Exception {
        git(github, "commit", "-q", "--allow-empty", "-m", message);
        return git(github, "rev-parse", "HEAD");
    }

    private void pull() throws Exception {
        git(source, "pull", "-q", "origin", "main");
    }

    private void answerPulls() throws IOException {
        answer(PULLS, "[" + String.join(",", merged.stream().map(commit -> """
                {"body": "\\"merge_commit_sha\\": \\"no\\"", "merged_at": "2026-12-22T00:00:00Z", "merge_commit_sha": "%s"}
                """.formatted(commit)).toList()) + "]");
    }

    private void tests(String conclusion) throws Exception {
        answer(testsOf(git(github, "rev-parse", "HEAD")), "{\"workflow_runs\": [{\"conclusion\": \"" + conclusion + "\"}]}");
    }

    private static String testsOf(String commit) {
        return "actions/workflows/tests.yml/runs?event=push&branch=main&head_sha=" + commit + "&per_page=1";
    }

    private void answer(String address, String json) throws IOException {
        Files.writeString(temp.resolve("api").resolve(name(address)), json);
    }

    private static String name(String address) {
        return address.replace('/', '_').replace('?', '_');
    }

    private int builds() throws IOException {
        return Files.readAllLines(temp.resolve("builds")).size();
    }

    private static void executable(Path file, String content) throws IOException {
        Files.writeString(file, content);
        assertThat(file.toFile().setExecutable(true)).isTrue();
    }

    private String git(Path folder, String... arguments) throws Exception {
        var command = new ArrayList<>(List.of("git", "-c", "user.name=Tester", "-c", "user.email=tester@example.com"));
        command.addAll(List.of(arguments));
        return run(0, folder, command).strip();
    }

    private String build(int expectedExit, String... options) throws Exception {
        var command = new ArrayList<>(List.of("sh", source.resolve("update-build.sh").toString()));
        command.addAll(List.of(options));
        return run(expectedExit, temp, command);
    }

    /** As cron runs it: without a terminal. */
    private String autoBuild(int expectedExit) throws Exception {
        return run(expectedExit, temp, List.of("sh", source.resolve("auto-build.sh").toString()));
    }

    private String run(int expectedExit, Path folder, List<String> command) throws Exception {
        var process = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true);
        var environment = process.environment();
        environment.put("PATH", temp.resolve("tools") + ":" + environment.get("PATH"));
        environment.put("T", temp.toString());
        environment.put("JAVABOARD_HOME", temp.resolve("not installed").toString());
        // Not the settings of whoever runs the tests (signing, hooks).
        environment.put("GIT_CONFIG_GLOBAL", "/dev/null");
        environment.put("GIT_CONFIG_NOSYSTEM", "1");
        environment.remove("JAVABOARD_SITE_DIR");
        var running = process.start();
        var output = new String(running.getInputStream().readAllBytes());
        assertThat(running.waitFor()).as(output).isEqualTo(expectedExit);
        return output;
    }
}
