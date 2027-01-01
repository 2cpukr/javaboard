package com.javaboard.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code deploy/javaboard-backup.sh} (the daily backup of a site in {@code /opt/javaboard}) with its folders moved to a
 * temporary one and stand-ins for the database's tools; tar is the real one, its exit code changed by the file
 * "tar-code" as when a file changes while it is read.
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class BackupScriptTest {

    @TempDir
    private Path temp;

    private Path app;
    private Path backups;

    @BeforeEach
    void install() throws IOException {
        app = Files.createDirectory(temp.resolve("app"));
        backups = Files.createDirectory(temp.resolve("backups"));
        var script = Files.readString(Path.of("deploy/javaboard-backup.sh"))
                .replace("/opt/javaboard", app.toString())
                .replace("/var/backups/javaboard", backups.toString())
                .replace("/etc/javaboard-backup.conf", temp.resolve("backup.conf").toString());
        Files.writeString(temp.resolve("backup.sh"), script);
        Files.writeString(temp.resolve("backup.conf"), "MAIL_URL=smtps://mail.example.test\nMAIL_USER='sender:secret-key'\nMAIL_FROM=a@example.test\nMAIL_TO=b@example.test\n");
        var tools = Files.createDirectory(temp.resolve("tools"));
        executable(tools.resolve("sudo"), "#!/bin/sh\nshift 2\nexec \"$@\"\n");
        executable(tools.resolve("pg_dump"), "#!/bin/sh\necho dump\n[ ! -f \"$T/no-database\" ]\n");
        executable(tools.resolve("pg_restore"), "#!/bin/sh\n");
        executable(tools.resolve("curl"), "#!/bin/sh\n{ echo \"$@\"; cat; } > \"$T/told\"\n");
        executable(tools.resolve("tar"), """
                #!/bin/sh
                /usr/bin/env PATH=/usr/bin:/bin tar "$@" || exit
                case $1 in -c*) [ ! -f "$T/tar-code" ] || exit "$(cat "$T/tar-code")" ;; esac
                """);
        env("");
        write(app.resolve("data/attachments/photo"));
        write(app.resolve("custom/templates/index.html"));
    }

    @Test
    void aFileUploadedMeanwhileIsNoFailure() throws Exception {
        write(app.resolve("data/attachments/upload-1.part"));
        Files.writeString(temp.resolve("tar-code"), "1");
        var old = old("files-old.tar.gz", 30);
        var recent = old("files-recent.tar.gz", 29);

        run(0);

        assertThat(temp.resolve("told")).as("no alert").doesNotExist();
        assertThat(old).as("gone on the 30th day, as the record of withdrawn members is").doesNotExist();
        assertThat(recent).exists();
        assertThat(made("app_db-*.dump")).hasSize(1);
        assertThat(made("app_db-*.dump").getFirst().getFileName().toString()).as("two in one minute both stay")
                .matches("app_db-\\d{8}-\\d{6}\\.dump");
        assertThat(packed()).contains("data/attachments/photo", "custom/templates/index.html")
                .noneMatch(name -> name.endsWith(".part"));
    }

    @Test
    void aRealFailureIsToldAndLeavesNoHalfBackup() throws Exception {
        var old = old("files-old.tar.gz", 31);
        Files.writeString(temp.resolve("tar-code"), "2");
        run(2);
        assertThat(Files.readString(temp.resolve("told"))).contains("--mail-rcpt b@example.test", "smtps://mail.example.test",
                "From: a@example.test\nTo: b@example.test\nSubject: =?UTF-8?B?", "종료 코드 2")
                .as("arguments can be read by every account of the server").doesNotContain("secret-key");
        assertThat(made("files-2*")).isEmpty();
        assertThat(old).as("nothing is thrown away without a new one").exists();

        Files.delete(temp.resolve("told"));
        for (var dump : made("app_db-*")) {
            Files.delete(dump);
        }
        Files.writeString(temp.resolve("no-database"), "");
        run(1);
        assertThat(temp.resolve("told")).exists();
        assertThat(made("app_db-*")).as("half a dump would look like a backup").isEmpty();
    }

    @Test
    void foldersTheSiteKeepsElsewhereAreTakenToo() throws Exception {
        var uploads = temp.resolve("disk/my uploads");
        write(uploads.resolve("picture"));
        write(app.resolve("icons/level.png"));
        env("JAVABOARD_ATTACHMENT_UPLOAD_DIR=\"" + uploads + "\"\nJAVABOARD_LEVEL_ICON_DIR=./icons\n"
                + "JAVABOARD_BANNER_UPLOAD_DIR=" + app + "/data/banners\nJAVABOARD_CUSTOM_DIR=" + temp + "/gone\n");

        assertThat(run(0)).contains("JAVABOARD_CUSTOM_DIR 폴더가 없어").doesNotContain("JAVABOARD_BANNER_UPLOAD_DIR");

        assertThat(packed()).contains(uploads.toString().substring(1) + "/picture", "icons/level.png",
                "data/attachments/photo").doesNotHaveDuplicates();
    }

    private void env(String more) throws IOException {
        Files.writeString(app.resolve(".env"), "SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/app_db\n" + more);
    }

    private static void write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, "x");
    }

    private static void executable(Path file, String content) throws IOException {
        Files.writeString(file, content);
        assertThat(file.toFile().setExecutable(true)).isTrue();
    }

    private Path old(String name, int days) throws IOException {
        return Files.setLastModifiedTime(Files.writeString(backups.resolve(name), "x"),
                FileTime.from(Instant.now().minus(Duration.ofDays(days))));
    }

    private List<Path> made(String pattern) throws IOException {
        try (var files = Files.newDirectoryStream(backups, pattern)) {
            var found = new java.util.ArrayList<Path>();
            files.forEach(found::add);
            return found;
        }
    }

    /** What is in the one bundle of files just made. */
    private List<String> packed() throws IOException {
        var files = made("files-2*");
        assertThat(files).hasSize(1);
        assertThat(files.getFirst().toString()).endsWith(".tar.gz");
        var list = new ProcessBuilder("tar", "-tzf", files.getFirst().toString()).start();
        return new String(list.getInputStream().readAllBytes()).lines().toList();
    }

    private String run(int expectedExit) throws Exception {
        var process = new ProcessBuilder("sh", temp.resolve("backup.sh").toString()).redirectErrorStream(true);
        process.environment().put("PATH", temp.resolve("tools") + ":" + process.environment().get("PATH"));
        process.environment().put("T", temp.toString());
        var running = process.start();
        var output = new String(running.getInputStream().readAllBytes());
        assertThat(running.waitFor()).as(output).isEqualTo(expectedExit);
        return output;
    }
}
