package com.javaboard.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code update-build.sh} and {@code update-switch.sh} on an installed site made of stand-ins: Gradle writes a jar with
 * what the file "version" says, sudo notes the command and does what it would do to the site, and curl finds the site
 * up after a start, unless its jar says "broken". Without an installed site, update-switch.sh installs it
 * (deploy/first-install.sh), into a folder that stands for the root of the computer.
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
            [ "$1" != /usr/bin/systemctl ] || [ "$2" != disable ] || rm -f "$T/restarts"
            echo "$*" >> "$T/calls"
            case "$*" in
                *"systemctl stop"*) rm -f "$T/up" ;;
                *"systemctl start"*) if grep -q broken "$JAVABOARD_HOME/javaboard.jar"; then echo 1 > "$T/restarts"; else : > "$T/up"; fi ;;
                *"install -d"*) for folder in "$@"; do :; done; mkdir "$folder" ;;
                *"install -m"*) cp "$4" "$5" ;;
                *journalctl*) printf 'Caused by: org.springframework.X: a\\nCaused by: org.postgresql.X: no password\\n' ;;
                *backup*) [ ! -f "$T/no-backup" ] ;;
                *touch*) : > "$2" ;;
                *"rm -f"*) rm -f "$3" ;;
            esac
            """;

    private static final String DATABASE = """
            SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/app_db
            SPRING_DATASOURCE_USERNAME=app_user
            SPRING_DATASOURCE_PASSWORD=secret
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
                case "$*" in *:8123/*) ;; *) exit 1 ;; esac
                [ -f "$T/up" ] && printf 200 || exit 7
                """);
        executable(tools.resolve("systemctl"), """
                #!/bin/sh
                case "$1" in
                    show) cat "$T/restarts" 2> /dev/null || echo 0 ;;
                    *) [ -f "$T/no-systemd" ] && echo offline || echo running ;;
                esac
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

    @Test
    void theFirstSwitchInstallsTheSiteWithTheSettingsOfTheSourceFolder() throws Exception {
        var root = notInstalled();
        Files.writeString(source.resolve(".env"), "# db\r\n" + DATABASE.replace("USERNAME=", "USERNAME = ") + "SERVER_PORT=8123\r\n");
        Files.writeString(Files.createDirectories(source.resolve("data/banners")).resolve("a"), "picture");
        assertThat(run(0, "update-build.sh")).contains("처음 설치하고 켜려면: " + source + "/update-switch.sh");

        assertThat(run(1, "update-switch.sh")).as("no answer").contains("바뀐 것은 없습니다");
        assertThat(home).doesNotExist();
        assertThat(answer("y", 0)).contains("끝났습니다", "http://localhost:8123", "--create-admin").doesNotContain("secret");

        assertThat(home.resolve("javaboard.jar")).hasContent("new");
        assertThat(home.resolve(".env")).content().isEqualTo("# db\n" + DATABASE + "SERVER_PORT=8123\n");
        assertThat(Files.getPosixFilePermissions(home.resolve(".env"))).as("for this account only").hasSize(2);
        assertThat(home.resolve("data/banners/a")).hasContent("picture");
        assertThat(home.resolve("javaboard-start.sh")).hasSameTextualContentAs(Path.of("deploy/javaboard-start.sh")).isExecutable();
        assertThat(root.resolve("etc/systemd/system/javaboard.service")).content()
                .contains("User=tester\n", "WorkingDirectory=" + home + "\n", "EnvironmentFile=" + home + "/.env\n",
                        "Environment=JAVA=" + temp.resolve("tools/java") + "\n",
                        "ExecStart=" + home + "/javaboard-start.sh " + home + "/javaboard.jar -Xms")
                .doesNotContain("/opt/javaboard", "-Xmx2g");
        assertThat(root.resolve("usr/local/bin/javaboard-backup.sh")).content().contains("\nAPP=" + home + "\n");
        assertThat(calls()).endsWith("/usr/bin/systemctl start javaboard");

        Files.writeString(source.resolve("version"), "newer");
        run(0, "update-build.sh");
        assertThat(run(0, "update-switch.sh")).as("from then on an update").contains("2/4 백업합니다");
        assertThat(home.resolve("javaboard.jar.prev")).hasContent("new");
    }

    @Test
    void aFirstInstallThatDoesNotStartSaysWhyAndCanBeRepeated() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\n");
        Files.writeString(source.resolve("version"), "broken");
        run(0, "update-build.sh");
        assertThat(answer("y", 1)).contains("org.postgresql.X: no password", home + "/.env").doesNotContain("org.springframework");
        assertThat(home.resolve("javaboard.jar")).as("counts as not installed").doesNotExist();
        assertThat(calls()).endsWith("/usr/bin/systemctl disable --now javaboard");

        Files.writeString(home.resolve(".env"), DATABASE + "SERVER_PORT=8123\n# corrected\n");
        Files.writeString(source.resolve("version"), "fixed");
        run(0, "update-build.sh");
        assertThat(answer("y", 0)).contains("이미 있는 파일을 그대로 씀");
        assertThat(home.resolve(".env")).content().contains("# corrected");
    }

    @Test
    void theFirstInstallChangesNothingUntilEverythingItNeedsIsThere() throws Exception {
        var root = notInstalled();
        run(0, "update-build.sh");
        assertThat(answer("y", 1)).contains(source + "/.env", "INSTALL.md 3");
        var env = source.resolve(".env");
        Files.writeString(env, "SPRING_DATASOURCE_PASSWORD=secret\n");
        assertThat(answer("y", 1)).contains("SPRING_DATASOURCE_URL 값이 없습니다");
        Files.copy(Path.of(".env.bak"), env, StandardCopyOption.REPLACE_EXISTING);
        assertThat(answer("y", 1)).contains("샘플 값 그대로");
        Files.writeString(env, DATABASE.replace("secret", "\"secret\"") + "SERVER_PORT=8123\n");
        assertThat(answer("y", 1)).contains("다르게 읽힙니다: SPRING_DATASOURCE_PASSWORD").doesNotContain("secret");

        Files.writeString(env, DATABASE + "SERVER_PORT=8123\n");
        Files.writeString(temp.resolve("up"), "");
        assertThat(answer("y", 1)).contains("8123 포트를 이미");
        Files.delete(temp.resolve("up"));
        Files.writeString(temp.resolve("no-systemd"), "");
        assertThat(answer("y", 1)).contains("systemd=true", "wsl --shutdown");
        Files.delete(temp.resolve("no-systemd"));
        Files.writeString(temp.resolve("not-allowed"), "");
        assertThat(answer("y", 1)).contains("sudo를 쓸 수 없습니다");
        Files.delete(temp.resolve("not-allowed"));
        Files.writeString(root.resolve("etc/systemd/system/javaboard.service"), "User=other\n");
        assertThat(answer("y", 1)).contains("이미 있는데");

        assertThat(home).doesNotExist();
        assertThat(calls()).containsExactly("gradlew bootJar");
    }

    /** Takes the installed site away; the folder that stands for the root of the computer. */
    private Path notInstalled() throws IOException {
        FileSystemUtils.deleteRecursively(home);
        Files.delete(temp.resolve("up"));
        var root = temp.resolve("root");
        Files.createDirectories(root.resolve("etc/systemd/system"));
        Files.createDirectories(root.resolve("usr/local/bin"));
        executable(temp.resolve("tools/id"), """
                #!/bin/sh
                case "$1" in -u) echo 1000 ;; *) echo tester ;; esac
                """);
        return root;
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
        return run(expectedExit, script, "");
    }

    /** update-switch.sh with that answer to its question. */
    private String answer(String answer, int expectedExit) throws Exception {
        return run(expectedExit, "update-switch.sh", answer + "\n");
    }

    private String run(int expectedExit, String script, String input) throws Exception {
        var process = new ProcessBuilder("sh", Path.of(script).toAbsolutePath().toString()).redirectErrorStream(true);
        var environment = process.environment();
        environment.put("PATH", temp.resolve("tools") + ":" + environment.get("PATH"));
        environment.put("T", temp.toString());
        environment.put("JAVABOARD_SITE_DIR", source.toString());
        environment.put("JAVABOARD_HOME", home.toString());
        environment.put("JAVABOARD_PAGES_DIR", pages.toString());
        environment.put("JAVABOARD_SYSTEM_ROOT", temp.resolve("root").toString());
        environment.put("JAVABOARD_START_WAIT", "4");
        environment.remove("JAVA");
        var typed = Files.writeString(temp.resolve("typed"), input);
        var running = process.redirectInput(typed.toFile()).start();
        var output = new String(running.getInputStream().readAllBytes());
        assertThat(running.waitFor()).as(output).isEqualTo(expectedExit);
        return output;
    }
}
