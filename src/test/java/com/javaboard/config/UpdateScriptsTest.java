package com.javaboard.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code update-build.sh} and {@code update-switch.sh} on an installed site made of stand-ins: Gradle writes a jar with
 * what the file "version" says, sudo notes the command and does what it would do to the site, and curl finds the site
 * up after a start, unless its jar says "broken".
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class UpdateScriptsTest {

    private static final String GRADLE = """
            #!/bin/sh
            [ ! -f fail ] || exit 1
            echo "gradlew $*" >> "$T/calls"
            mkdir -p build/libs && cp version build/libs/site.jar && echo plain > build/libs/site-plain.jar
            """;

    private static final String JAVA = """
            #!/bin/sh
            case "$*" in
                -version) printf 'Picked up JAVA_TOOL_OPTIONS: -Da=x|y\\nopenjdk version "25"\\n' >&2 ;;
                *jarmode=tools*) while [ "$1" != --destination ]; do shift; done; mkdir -p "$2" && : > "$2/javaboard.jar" ;;
                *) for o in "$@"; do case "$o" in -XX:AOTCacheOutput=*) echo "$*" > "${o#*=}" ;; esac; done ;;
            esac
            """;

    private static final String SUDO = """
            #!/bin/sh
            if [ "$1" = -l ]; then [ ! -f "$T/not-allowed" ]; exit; fi
            echo "$*" >> "$T/calls"
            case "$*" in
                *"systemctl stop"*) rm -f "$T/up" ;;
                *"systemctl start"*) grep -q broken "$JAVABOARD_HOME/javaboard.jar" || : > "$T/up" ;;
                *backup*) [ ! -f "$T/no-backup" ] ;;
                *touch*) : > "$2" ;;
                *"rm -f"*) rm -f "$3" ;;
            esac
            """;

    @TempDir
    private Path temp;

    private Path source;
    private Path home;
    private Path pages;

    @BeforeEach
    void install() throws IOException {
        source = Files.createDirectory(temp.resolve("my site"));
        home = Files.createDirectory(temp.resolve("home"));
        pages = Files.createDirectory(temp.resolve("pages"));
        var tools = Files.createDirectory(temp.resolve("tools"));
        executable(source.resolve("gradlew"), GRADLE);
        executable(tools.resolve("java"), JAVA);
        executable(tools.resolve("sudo"), SUDO);
        executable(tools.resolve("id"), "#!/bin/sh\necho 1000\n");
        executable(tools.resolve("sleep"), "#!/bin/sh\n");
        executable(tools.resolve("curl"), """
                #!/bin/sh
                case "$*" in *:8123/healthz) ;; *) exit 1 ;; esac
                [ -f "$T/up" ] && printf 200 || printf 000
                """);
        Files.writeString(source.resolve("version"), "new");
        Files.writeString(home.resolve(".env"), "SERVER_PORT=8123\n");
        Files.writeString(home.resolve("javaboard.jar"), "old");
        Files.writeString(home.resolve("javaboard-start.sh"), "old script");
        Files.writeString(Files.createDirectory(home.resolve("app")).resolve(".source"), "1 2 | Java | -Xmx2g");
        Files.writeString(temp.resolve("up"), "");
    }

    @Test
    void theNewVersionIsBuiltBesideTheRunningSiteAndThenPutInItsPlace() throws Exception {
        assertThat(run(0, "update-build.sh")).contains("새 jar와 기동 캐시를 만들었습니다", source + "/update-switch.sh");
        assertThat(home.resolve("app.next/app.aot")).content().startsWith("-Xmx2g -Xms256m");
        assertThat(home.resolve("javaboard.jar")).as("untouched").hasContent("old");
        assertThat(calls()).containsExactly("gradlew bootJar");

        assertThat(run(0, "update-switch.sh")).contains("끝났습니다");
        assertThat(calls()).containsExactly("gradlew bootJar",
                "/usr/bin/touch " + pages + "/maintenance.on",
                "/usr/bin/systemctl stop javaboard",
                "/usr/local/bin/javaboard-backup.sh",
                "/usr/bin/systemctl start javaboard",
                "/usr/bin/rm -f " + pages + "/maintenance.on");
        assertThat(home.resolve("javaboard.jar")).hasContent("new");
        assertThat(home.resolve("javaboard.jar.prev")).hasContent("old");
        assertThat(home.resolve("javaboard-start.sh")).hasSameTextualContentAs(Path.of("deploy/javaboard-start.sh")).isExecutable();
        assertThat(home.resolve("app.next/.source")).content().as("the start finds the cache made for this jar")
                .isEqualTo(sourceLine());

        assertThat(run(1, "update-switch.sh")).contains("이미 이 버전입니다");
        assertThat(run(0, "update-build.sh")).contains("같은 버전입니다");
    }

    @Test
    void withoutABackupNothingIsReplaced() throws Exception {
        run(0, "update-build.sh");
        Files.writeString(temp.resolve("no-backup"), "");
        assertThat(run(1, "update-switch.sh")).contains("백업이 실패했습니다", "이전 버전을 다시 켰습니다");
        assertThat(home.resolve("javaboard.jar")).hasContent("old");
        assertThat(home.resolve("javaboard.jar.new")).doesNotExist();
        assertThat(temp.resolve("up")).exists();
        assertThat(pages.resolve("maintenance.on")).doesNotExist();
    }

    @Test
    void aVersionThatDoesNotStartIsLeftForTheAdministrator() throws Exception {
        Files.writeString(source.resolve("version"), "broken");
        run(0, "update-build.sh");
        assertThat(run(1, "update-switch.sh")).contains("10.3대로 되돌리세요");
        assertThat(home.resolve("javaboard.jar")).as("its migrations may have run").hasContent("broken");
        assertThat(pages.resolve("maintenance.on")).exists();

        Files.writeString(source.resolve("version"), "fixed");
        run(0, "update-build.sh");
        run(0, "update-switch.sh");
        assertThat(home.resolve("javaboard.jar")).hasContent("fixed");
        assertThat(home.resolve("javaboard.jar.prev")).as("the last one that ran").hasContent("old");
        assertThat(pages.resolve("maintenance.on")).doesNotExist();
    }

    @Test
    void itStopsBeforeTouchingTheSiteWhenSomethingIsMissing() throws Exception {
        assertThat(run(1, "update-switch.sh")).contains("먼저 ./update-build.sh");

        run(0, "update-build.sh");
        Files.writeString(temp.resolve("not-allowed"), "");
        assertThat(run(1, "update-switch.sh")).contains("/etc/sudoers.d/javaboard");
        Files.delete(temp.resolve("not-allowed"));

        Files.writeString(source.resolve("fail"), "");
        run(1, "update-build.sh");
        assertThat(run(1, "update-switch.sh")).as("the jar of a failed build").contains("먼저 ./update-build.sh");

        executable(temp.resolve("tools/id"), "#!/bin/sh\necho 0\n");
        assertThat(run(1, "update-switch.sh")).contains("sudo로 실행하지 마세요");
        assertThat(calls()).containsExactly("gradlew bootJar");
        assertThat(home.resolve("javaboard.jar")).hasContent("old");
    }

    private String sourceLine() throws Exception {
        var sum = new ProcessBuilder("sh", "-c", "cksum < \"$0\"", home.resolve("javaboard.jar").toString()).start();
        return new String(sum.getInputStream().readAllBytes()).strip() + " | openjdk version \"25\" | -Xmx2g\n";
    }

    private List<String> calls() throws IOException {
        return Files.exists(temp.resolve("calls")) ? Files.readAllLines(temp.resolve("calls")) : List.of();
    }

    private static void executable(Path file, String content) throws IOException {
        Files.writeString(file, content);
        assertThat(file.toFile().setExecutable(true)).isTrue();
    }

    /** Runs the core's script for that folder, as the site's own script of the same name does; what it printed. */
    private String run(int expectedExit, String script) throws Exception {
        var process = new ProcessBuilder("sh", Path.of(script).toAbsolutePath().toString()).redirectErrorStream(true);
        var environment = process.environment();
        environment.put("PATH", temp.resolve("tools") + ":" + environment.get("PATH"));
        environment.put("T", temp.toString());
        environment.put("JAVABOARD_SITE_DIR", source.toString());
        environment.put("JAVABOARD_HOME", home.toString());
        environment.put("JAVABOARD_PAGES_DIR", pages.toString());
        environment.put("JAVABOARD_START_WAIT", "4");
        environment.remove("JAVA");
        var running = process.start();
        var output = new String(running.getInputStream().readAllBytes());
        assertThat(running.waitFor()).as(output).isEqualTo(expectedExit);
        return output;
    }
}
