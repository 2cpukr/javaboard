package com.javaboard.config;

import org.junit.jupiter.api.AfterEach;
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
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code update-build.sh} and {@code update-switch.sh} on an installed site made of stand-ins: Gradle writes a jar with
 * what the file "version" says, sudo notes the command and does what it would do to the site, and curl finds the site
 * up after a start, unless its jar says "broken" (then it is only running) or the file "slow" is there. Without an installed site it runs in the source folder
 * (deploy/run-here.sh): there java is a process that lives until it is stopped, and notes the settings it was given.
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
                "-jar "*/run/javaboard.jar)
                    if grep -q broken "$2"; then
                        printf 'Caused by: org.springframework.X: a\\nCaused by: org.postgresql.X: no password\\n'
                        exit 1
                    fi
                    if grep -q hangs "$2"; then trap 'exit 143' TERM; while :; do /bin/sleep 0.05; done; fi
                    env > "$T/env"
                    trap 'rm -f "$T/up"; echo stopped >> "$T/calls"; exit 143' TERM
                    : > "$T/up"
                    while :; do /bin/sleep 0.05; done ;;
                *) for o in "$@"; do case "$o" in -XX:AOTCacheOutput=*) echo "$*" > "${o#*=}" ;; esac; done ;;
            esac
            """;

    private static final String SUDO = """
            #!/bin/sh
            if [ "$1" = -l ]; then [ ! -f "$T/not-allowed" ]; exit; fi
            echo "$*" >> "$T/calls"
            case "$*" in
                *"systemctl stop"*) rm -f "$T/up" "$T/running" ;;
                *"systemctl start"*) : > "$T/running"; grep -q broken "$JAVABOARD_HOME/javaboard.jar" || : > "$T/up" ;;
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

    /** The scripts under test, away from this checkout: update-build.sh looks at the code of the folder it is in. */
    private Path core;
    private Path source;
    private Path home;
    private Path pages;

    @BeforeEach
    void install() throws IOException {
        core = Files.createDirectory(temp.resolve("core"));
        for (var script : List.of("update-build.sh", "update-switch.sh", "create-admin.sh")) {
            Files.copy(Path.of(script), core.resolve(script), StandardCopyOption.COPY_ATTRIBUTES);
        }
        FileSystemUtils.copyRecursively(Path.of("deploy"), core.resolve("deploy"));
        try (var scripts = Files.newDirectoryStream(core.resolve("deploy"), "*.sh")) {
            scripts.forEach(script -> assertThat(script.toFile().setExecutable(true)).isTrue());
        }
        source = Files.createDirectory(temp.resolve("my site"));
        home = Files.createDirectory(temp.resolve("home"));
        pages = Files.createDirectory(temp.resolve("pages"));
        var tools = Files.createDirectory(temp.resolve("tools"));
        executable(source.resolve("gradlew"), GRADLE);
        executable(tools.resolve("java"), JAVA);
        executable(tools.resolve("sudo"), SUDO);
        executable(tools.resolve("id"), "#!/bin/sh\necho 1000\n");
        executable(tools.resolve("systemctl"), "#!/bin/sh\nif [ -f \"$T/running\" ]; then echo active; else echo inactive; exit 3; fi\n");
        executable(tools.resolve("sleep"), "#!/bin/sh\nexec /bin/sleep 0.05\n");
        executable(tools.resolve("curl"), """
                #!/bin/sh
                case "$*" in *:8123/*) ;; *) exit 1 ;; esac
                [ -f "$T/up" ] || exit 7
                if [ -f "$T/slow" ]; then printf 503; else printf 200; fi
                """);
        executable(tools.resolve("pg_dump"), """
                #!/bin/sh
                echo "pg_dump $* as $PGPASSWORD" >> "$T/calls"
                for file in "$@"; do :; done
                echo dump > "$file"
                [ ! -f "$T/no-backup" ]
                """);
        executable(tools.resolve("pg_restore"), "#!/bin/sh\n");
        executable(tools.resolve("psql"), """
                #!/bin/sh
                [ ! -f "$T/no-database" ] || exit 2
                if [ -f "$T/tables" ]; then echo yes; else echo no; fi
                """);
        Files.writeString(source.resolve("version"), "new");
        Files.writeString(home.resolve(".env"), "SERVER_PORT=8123\n");
        Files.writeString(home.resolve("javaboard.jar"), "old");
        Files.writeString(home.resolve("javaboard-start.sh"), "old script");
        Files.writeString(Files.createDirectory(home.resolve("app")).resolve(".source"), "1 2 | Java | -Xmx2g");
        Files.writeString(temp.resolve("up"), "");
        Files.writeString(temp.resolve("running"), "");
    }

    @Test
    void theNewVersionIsBuiltBesideTheRunningSiteAndThenPutInItsPlace() throws Exception {
        assertThat(run(0, "update-build.sh")).contains("새 jar와 기동 캐시를 만들었습니다", source + "/update-switch.sh");
        assertThat(home.resolve("app.next/app.aot")).content().startsWith("-Xmx2g -Xms256m");
        assertThat(home.resolve("javaboard.jar")).as("untouched").hasContent("old");
        assertThat(calls()).containsExactly("gradlew --no-configuration-cache bootJar");

        assertThat(run(0, "update-switch.sh")).contains("끝났습니다");
        assertThat(calls()).containsExactly("gradlew --no-configuration-cache bootJar",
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
    void afterTwoFailuresTheOldVersionAndItsOwnBackupAreNamed() throws Exception {
        update("broken 1", 1);
        var kept = home.resolve("javaboard.jar.prev");
        // The backup of the second try has what the first broken version made of the database.
        Files.setLastModifiedTime(kept, FileTime.from(Instant.now().minus(Duration.ofDays(400))));
        var day = LocalDate.ofInstant(Files.getLastModifiedTime(kept).toInstant(), ZoneId.of("UTC"));
        assertThat(update("broken 2", 1)).contains("그 jar와 맞는 백업: " + day).doesNotContain("방금 만든");
        assertThat(kept).hasContent("old");
    }

    @Test
    void aSiteThatIsSlowAtThatMomentIsStillTheVersionToGoBackTo() throws Exception {
        update("good", 0);
        Files.writeString(temp.resolve("slow"), "");
        update("broken", 1);
        assertThat(home.resolve("javaboard.jar.prev")).as("not the one before it").hasContent("good");
    }

    @Test
    void withoutABackupTheSiteIsLeftAsItWas() throws Exception {
        Files.writeString(temp.resolve("no-backup"), "");
        Files.writeString(temp.resolve("slow"), "");
        assertThat(update("new", 1)).contains("이전 버전을 다시 켰습니다");
        assertThat(temp.resolve("running")).as("it comes back with its database").exists();
        assertThat(pages.resolve("maintenance.on")).doesNotExist();

        // Off, with the page on since an update that failed.
        Files.delete(temp.resolve("running"));
        Files.delete(temp.resolve("up"));
        Files.writeString(pages.resolve("maintenance.on"), "");
        assertThat(update("newer", 1)).contains("전처럼 꺼져 있습니다");
        assertThat(temp.resolve("running")).doesNotExist();
        assertThat(pages.resolve("maintenance.on")).exists();
        assertThat(home.resolve("javaboard.jar")).hasContent("old");
    }

    @Test
    @EnabledOnOs(OS.LINUX)
    void itDoesNotSwitchWhileANewVersionIsBeingBuiltAndTheSiteKeepsNoLock() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\n");
        run(0, "update-build.sh");
        var lock = source.resolve("build/update.lock").toString();
        var build = new ProcessBuilder("flock", lock, "sh", "-c", "echo held; read x").start();
        try {
            assertThat(build.getInputStream().read()).isPositive();
            assertThat(run(1, "update-switch.sh")).contains("새 버전을 만드는 중입니다");
        } finally {
            build.getOutputStream().close();
            build.waitFor();
        }
        run(0, "update-switch.sh");
        assertThat(new ProcessBuilder("flock", "-n", lock, "true").start().waitFor()).as("free while the site runs").isZero();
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
        assertThat(calls()).containsExactly("gradlew --no-configuration-cache bootJar");
        assertThat(home.resolve("javaboard.jar")).hasContent("old");
    }

    @Test
    void theBuildSaysWhatTakesLongAndStopsAtTheFirstFailure() throws Exception {
        notInstalled();
        assertThat(run(0, "update-build.sh")).satisfies(inOrder("새 jar를 만듭니다", "새 jar를 만들었습니다"));
        assertThat(calls()).as("no tests: GitHub ran them").containsExactly("gradlew --no-configuration-cache bootJar");

        Files.writeString(source.resolve("fail"), "");
        assertThat(run(1, "update-build.sh")).contains("새 jar를 만듭니다").doesNotContain("새 jar를 만들었습니다");
    }

    @Test
    void withoutAnInstalledSiteItRunsInItsOwnFolderAsThisAccount() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), "# db\r\n" + DATABASE.replace("USERNAME=", "USERNAME = ")
                + "SERVER_PORT=8123\r\nX_ODD='$HOME \\ \"q\"\r\n");
        assertThat(run(0, "update-build.sh")).contains("이 버전으로 켜려면(켜져 있으면 바꿔 켬): " + source + "/update-switch.sh");
        assertThat(run(0, "update-switch.sh")).contains("http://localhost:8123", "./create-admin.sh").doesNotContain("secret", "백업");

        var run = source.resolve("run");
        assertThat(run.resolve("javaboard.jar")).hasContent("new");
        assertThat(run.resolve(".gitignore")).hasContent("*");
        assertThat(Files.getPosixFilePermissions(run)).as("logs and backups, for this account only").hasSize(3);
        assertThat(Files.getPosixFilePermissions(source.resolve(".env"))).noneMatch(p -> p.name().startsWith("OTHERS"));
        assertThat(Files.readAllLines(temp.resolve("env"))).as("as bootRun reads them")
                .contains("SPRING_DATASOURCE_USERNAME=app_user", "SPRING_DATASOURCE_PASSWORD=secret", "X_ODD='$HOME \\ \"q\"",
                        "JAVABOARD_CUSTOM_DIR=" + run + "/custom", "PWD=" + source);
        var first = pid();

        Files.writeString(source.resolve("version"), "newer");
        run(0, "update-build.sh");
        assertThat(run.resolve("javaboard.jar")).as("a build leaves the running jar alone").hasContent("new");
        assertThat(run(0, "update-switch.sh")).contains("백업: " + run + "/backup/app_db-").doesNotContain("secret");
        assertThat(run.resolve("javaboard.jar")).hasContent("newer");
        assertThat(run.resolve("javaboard.jar.prev")).hasContent("new");
        assertThat(pid()).isNotEqualTo(first);
        assertThat(calls()).as("no sudo").noneMatch(call -> call.startsWith("/usr")).contains("stopped")
                .anyMatch(call -> call.contains("-h 127.0.0.1 -p 5432 -U app_user -d app_db") && call.endsWith("as secret"));

        assertThat(run(0, "update-switch.sh")).as("again: a restart").doesNotContain("백업");
        run(0, "update-switch.sh", "--stop");
        assertThat(temp.resolve("up")).doesNotExist();
        assertThat(run(1, "update-switch.sh", "--stop")).contains("켠 사이트가 없습니다");
        run(0, "update-switch.sh", "--start");
        assertThat(run(1, "update-switch.sh", "--start")).contains("이미 켜져 있습니다");
    }

    @Test
    void inItsOwnFolderTheOldVersionStaysWithoutABackup() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\n");
        run(0, "update-build.sh");
        run(0, "update-switch.sh");
        Files.writeString(source.resolve("version"), "newer");
        run(0, "update-build.sh");
        Files.writeString(temp.resolve("no-backup"), "");
        assertThat(run(1, "update-switch.sh")).contains("새 버전으로 바꾸지 않았습니다", "http://localhost:8123");
        assertThat(source.resolve("run/javaboard.jar")).hasContent("new");
        assertThat(source.resolve("run/backup")).isEmptyDirectory();
        assertThat(temp.resolve("up")).exists();
        run(0, "update-switch.sh", "--no-backup");
        assertThat(source.resolve("run/javaboard.jar")).hasContent("newer");
    }

    @Test
    void inItsOwnFolderAVersionThatHangsIsNotTheOneToGoBackTo() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\n");
        update("good", 0);
        assertThat(update("hangs 1", 1)).contains("이전 버전과 맞는 DB 백업: ");
        var backup = source.resolve("run/javaboard.jar.prev.backup");
        var first = Files.readString(backup).strip();
        assertThat(update("hangs 2", 1)).contains("이전 버전과 맞는 DB 백업: " + first);
        assertThat(source.resolve("run/javaboard.jar.prev")).hasContent("good");

        assertThat(run(0, "update-switch.sh", "--stop")).contains("껐습니다");
        Files.copy(source.resolve("run/javaboard.jar.prev"), source.resolve("run/javaboard.jar"), StandardCopyOption.REPLACE_EXISTING);
        run(0, "update-switch.sh", "--start");
        run(0, "update-switch.sh", "--stop");
        Files.writeString(source.resolve("version"), "broken");
        run(0, "update-build.sh");
        assertThat(run(1, "update-switch.sh", "--no-backup")).contains("DB 백업의 기록이 없습니다");
        assertThat(source.resolve("run/javaboard.jar.prev")).as("it ran, though it was off now").hasContent("good");
    }

    @Test
    void inItsOwnFolderTheSiteIsNotStoppedWhileItsDatabaseIsDown() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\n");
        update("good", 0);
        var running = pid();
        Files.writeString(temp.resolve("no-database"), "");
        assertThat(update("new", 1)).contains("켜져 있는 사이트는 그대로입니다", "--no-backup").doesNotContain("멈춥니다");
        assertThat(pid()).isEqualTo(running);
        assertThat(temp.resolve("up")).exists();
        assertThat(source.resolve("run/javaboard.jar")).hasContent("good");
    }

    @Test
    void theFirstStartBacksUpADatabaseAlreadyInUse() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\n");
        run(0, "update-build.sh");
        Files.writeString(temp.resolve("no-database"), "");
        assertThat(run(1, "update-switch.sh")).contains("켜지 않았습니다", "--no-backup");
        assertThat(source.resolve("run")).as("nothing changed so far").doesNotExist();
        Files.delete(temp.resolve("no-database"));

        // Used with bootRun until now.
        Files.writeString(temp.resolve("tables"), "");
        Files.writeString(temp.resolve("no-backup"), "");
        assertThat(run(1, "update-switch.sh")).contains("새 버전으로 바꾸지 않았습니다");
        assertThat(source.resolve("run/javaboard.jar")).doesNotExist();
        assertThat(temp.resolve("up")).doesNotExist();
        Files.delete(temp.resolve("no-backup"));

        assertThat(run(0, "update-switch.sh")).contains("백업: " + source + "/run/backup/app_db-", "사이트가 켜졌습니다");
        assertThat(source.resolve("run/javaboard.jar")).hasContent("new");
        assertThat(source.resolve("run/javaboard.jar.prev")).doesNotExist();
    }

    @Test
    void theDailyBackupTakesTheDatabaseAndTheUploadedFilesWhileTheSiteRuns() throws Exception {
        notInstalled();
        var icons = Files.createDirectory(temp.resolve("icons"));
        Files.writeString(icons.resolve("level.png"), "x");
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\nJAVABOARD_LEVEL_ICON_DIR=" + icons + "\n");
        var uploads = Files.createDirectories(source.resolve("data/attachments"));
        Files.writeString(uploads.resolve("photo"), "x");
        Files.writeString(uploads.resolve("upload-1.part"), "x");
        run(0, "update-build.sh");
        run(0, "update-switch.sh");
        var running = pid();
        var backups = Files.createDirectories(source.resolve("run/backup"));
        var old = old(backups.resolve("files-old.tar.gz"), 8);
        var oldDump = old(backups.resolve("app_db-old.dump"), 30);
        var dump = old(backups.resolve("app_db-week.dump"), 8);

        assertThat(run(0, "update-switch.sh", "--backup")).contains("/run/backup/app_db-", "/run/backup/files-")
                .doesNotContain("secret");
        assertThat(pid()).as("the site goes on").isEqualTo(running);
        assertThat(temp.resolve("up")).exists();
        assertThat(old).doesNotExist();
        assertThat(oldDump).doesNotExist();
        assertThat(dump).exists();
        Path files;
        try (var made = Files.newDirectoryStream(backups, "files-*.tar.gz")) {
            files = made.iterator().next();
        }
        assertThat(Files.getPosixFilePermissions(files)).as("for this account only").hasSize(2);
        var list = new ProcessBuilder("tar", "-tzf", files.toString()).start();
        assertThat(new String(list.getInputStream().readAllBytes())).contains("data/attachments/photo", "icons/level.png")
                .doesNotContain(".part");

        // Put back as INSTALL.md 8.0 says: what is in the folder there, what is elsewhere from the root.
        var back = Files.createDirectory(temp.resolve("back"));
        for (var name : List.of("data", icons.toString().substring(1))) {
            assertThat(new ProcessBuilder("tar", "-C", back.toString(), "-xzf", files.toString(), name).start().waitFor()).isZero();
        }
        assertThat(back.resolve("data/attachments/photo")).hasContent("x");
        assertThat(back.resolve(icons.toString().substring(1)).resolve("level.png")).hasContent("x");

        Files.writeString(temp.resolve("no-backup"), "");
        assertThat(run(1, "update-switch.sh", "--backup")).contains("백업하지 못했습니다");
    }

    @Test
    void aStartStillReadingTheSettingsIsNotTakenForAFailedOne() throws Exception {
        notInstalled();
        Files.writeString(source.resolve(".env"), DATABASE + "SERVER_PORT=8123\n" + "not a setting\n".repeat(20_000));
        run(0, "update-build.sh");
        assertThat(run(0, "update-switch.sh")).contains("사이트가 켜졌습니다");
    }

    private static Path old(Path file, int days) throws IOException {
        Files.writeString(file, "x");
        return Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(Duration.ofDays(days))));
    }

    @Test
    void inItsOwnFolderAVersionThatDoesNotStartSaysWhy() throws Exception {
        notInstalled();
        run(0, "update-build.sh");
        assertThat(run(1, "update-switch.sh")).contains(source + "/.env", "INSTALL.md 3");
        var env = source.resolve(".env");
        Files.writeString(env, "SPRING_DATASOURCE_PASSWORD=secret\n");
        assertThat(run(1, "update-switch.sh")).contains("SPRING_DATASOURCE_URL 값이 없습니다");
        Files.copy(Path.of(".env.bak"), env, StandardCopyOption.REPLACE_EXISTING);
        assertThat(run(1, "update-switch.sh")).contains("샘플 값 그대로");

        Files.writeString(env, DATABASE + "SERVER_PORT=8123\n");
        Files.writeString(temp.resolve("up"), "");
        assertThat(run(1, "update-switch.sh")).contains("8123 포트를 이미");
        Files.delete(temp.resolve("up"));
        assertThat(source.resolve("run")).as("nothing changed so far").doesNotExist();

        Files.writeString(source.resolve("version"), "broken");
        run(0, "update-build.sh");
        assertThat(run(1, "update-switch.sh")).contains("org.postgresql.X: no password", ".env").doesNotContain("org.springframework");
        Files.writeString(source.resolve("version"), "fixed");
        run(0, "update-build.sh");
        assertThat(run(0, "update-switch.sh")).contains("사이트가 켜졌습니다");
    }

    @Test
    void theFirstAdministratorIsAskedForByJavaItselfAfterGradleHasEnded() throws Exception {
        executable(source.resolve("gradlew"), """
                #!/bin/sh
                echo "gradlew $*" >> "$T/calls"
                mkdir -p build && printf '%s\\n' "$T/tools/java" "my classes:a.jar" > build/run-command
                """);
        executable(temp.resolve("tools/java"), "#!/bin/sh\nenv > \"$T/env\"; for o in \"$@\"; do echo \"java $o\" >> \"$T/calls\"; done; exit 3\n");

        assertThat(run(1, "create-admin.sh")).contains(".env가 없습니다");
        assertThat(calls()).isEmpty();

        Files.writeString(source.resolve(".env"), DATABASE);
        assertThat(run(3, "create-admin.sh")).as("the exit code of the command").contains("준비합니다").doesNotContain("secret", "지우세요");
        assertThat(calls()).first().asString().endsWith("run-command.gradle writeRunCommand");
        assertThat(calls()).endsWith("java -cp", "java my classes:a.jar", "java com.javaboard.JavaboardApplication", "java --create-admin");
        assertThat(Files.readAllLines(temp.resolve("env"))).contains("SPRING_DATASOURCE_PASSWORD=secret", "PWD=" + source);
        assertThat(run(1, "create-admin.sh", "admin1")).contains("사용법");

        executable(temp.resolve("tools/java"), "#!/bin/sh\n");
        assertThat(run(0, "create-admin.sh")).as("not needed any more")
                .contains("지우세요", "rm " + source + "/create-admin.sh", "rm " + core + "/create-admin.sh");
    }

    /** Ends what a test left running in the source folder. */
    @AfterEach
    void stop() throws IOException {
        if (Files.exists(source.resolve("run/site.pid"))) {
            ProcessHandle.of(pid()).ifPresent(ProcessHandle::destroyForcibly);
        }
    }

    private long pid() throws IOException {
        return Long.parseLong(Files.readString(source.resolve("run/site.pid")).strip());
    }

    private void notInstalled() throws IOException {
        FileSystemUtils.deleteRecursively(home);
        Files.delete(temp.resolve("up"));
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

    /** Builds a version with that content and switches to it; what the switch printed. */
    private String update(String version, int expectedExit) throws Exception {
        Files.writeString(source.resolve("version"), version);
        run(0, "update-build.sh");
        return run(expectedExit, "update-switch.sh");
    }

    /** Runs the core's script for that folder, as the site's own script of the same name does; what it printed. */
    private String run(int expectedExit, String script, String... options) throws Exception {
        var command = new ArrayList<>(List.of("sh", core.resolve(script).toString()));
        command.addAll(List.of(options));
        var process = new ProcessBuilder(command).redirectErrorStream(true);
        var environment = process.environment();
        environment.put("PATH", temp.resolve("tools") + ":" + environment.get("PATH"));
        environment.put("T", temp.toString());
        environment.put("JAVABOARD_SITE_DIR", source.toString());
        environment.put("JAVABOARD_HOME", home.toString());
        environment.put("JAVABOARD_PAGES_DIR", pages.toString());
        environment.put("JAVABOARD_START_WAIT", "60");
        environment.put("TZ", "UTC");
        environment.remove("JAVA");
        var running = process.start();
        var output = new String(running.getInputStream().readAllBytes());
        assertThat(running.waitFor()).as(output).isEqualTo(expectedExit);
        return output;
    }
}
