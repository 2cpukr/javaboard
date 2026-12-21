package com.javaboard.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code deploy/javaboard-start.sh} with a stand-in for Java that unpacks a folder, writes the cache it is asked for and
 * notes how it was called: which start uses which cache, and that a cache prepared ahead is taken over by its own jar.
 */
@EnabledOnOs({OS.LINUX, OS.MAC})
class StartScriptTest {

    private static final String JAVA = """
            #!/bin/sh
            printf '%s\\n' "$*" >> "$CALLS"
            case "$*" in
                -version) echo 'openjdk version "25"' >&2; exit 0 ;;
                *jarmode=tools*)
                    while [ "$1" != --destination ]; do shift; done
                    mkdir -p "$2" && : > "$2/javaboard.jar"; exit 0 ;;
            esac
            [ -z "${FAIL:-}" ] || exit 1
            echo "$SPRING_DATASOURCE_URL" >> "$CALLS.db"
            for option in "$@"; do
                case "$option" in -XX:AOTCacheOutput=*) echo cache > "${option#*=}" ;; esac
            done
            """;

    @TempDir
    private Path site;

    private Path newJar;

    @BeforeEach
    void install() throws IOException {
        Files.copy(Path.of("deploy/javaboard-start.sh"), site.resolve("start.sh"));
        Files.writeString(site.resolve("java"), JAVA);
        assertThat(site.resolve("java").toFile().setExecutable(true)).isTrue();
        Files.writeString(site.resolve("javaboard.jar"), "old jar");
        newJar = Files.createDirectory(site.resolve("build")).resolve("javaboard.jar");
        Files.writeString(newJar, "new jar");
    }

    @Test
    void theSecondStartUsesTheCacheTheFirstOneWrote() throws Exception {
        assertThat(start("-Xmx2g")).contains("-Xmx2g -XX:AOTCacheOutput=" + site + "/app/app.aot");
        assertThat(start("-Xmx2g")).contains("-Xmx2g -XX:AOTCache=" + site + "/app/app.aot");
        assertThat(start("-Xmx4g")).as("other options: recorded again").contains("-XX:AOTCacheOutput=");
    }

    @Test
    void aPreparedJarStartsWithItsCacheAtOnce() throws Exception {
        start("-Xmx2g", "-XX:+UseCompactObjectHeaders");
        var prepared = prepare(0);
        assertThat(prepared).contains("-Xmx2g -XX:+UseCompactObjectHeaders -Xms256m -Xmx1g -XX:AOTCacheOutput=",
                "-Dspring.context.exit=onRefresh", "-Dserver.port=-1");
        assertThat(Files.readAllLines(site.resolve("calls.db")).getLast()).as("never the site's database").startsWith("jdbc:h2:mem:");

        assertThat(start("-Xmx2g", "-XX:+UseCompactObjectHeaders")).as("the old jar is still the running one")
                .contains("-XX:AOTCache=");
        Files.copy(newJar, site.resolve("javaboard.jar"), StandardCopyOption.REPLACE_EXISTING);
        assertThat(start("-Xmx2g", "-XX:+UseCompactObjectHeaders")).contains("-XX:AOTCache=" + site + "/app/app.aot")
                .doesNotContain("jarmode");
        assertThat(site.resolve("app.next")).doesNotExist();
    }

    @Test
    void aFailedPreparationLeavesTheSiteAsItWas() throws Exception {
        start("-Xmx2g");
        Files.writeString(site.resolve("fail"), "");
        prepare(1);
        Files.delete(site.resolve("fail"));
        assertThat(site.resolve("app.next")).doesNotExist();
        assertThat(site.resolve("app.next.new")).doesNotExist();
        assertThat(start("-Xmx2g")).contains("-XX:AOTCache=");
        Files.copy(newJar, site.resolve("javaboard.jar"), StandardCopyOption.REPLACE_EXISTING);
        assertThat(start("-Xmx2g")).as("the update works as before").contains("-XX:AOTCacheOutput=" + site + "/app/app.aot");
    }

    private String start(String... options) throws Exception {
        var command = new ArrayList<>(List.of(site.resolve("javaboard.jar").toString()));
        command.addAll(List.of(options));
        return run(0, command);
    }

    private String prepare(int expectedExit) throws Exception {
        return run(expectedExit, List.of("--prepare", newJar.toString()));
    }

    /** Runs the script; what it called Java with. */
    private String run(int expectedExit, List<String> arguments) throws Exception {
        var calls = site.resolve("calls");
        Files.deleteIfExists(calls);
        var command = new ArrayList<>(List.of("sh", site.resolve("start.sh").toString()));
        command.addAll(arguments);
        var process = new ProcessBuilder(command).redirectErrorStream(true);
        process.environment().put("JAVA", site.resolve("java").toString());
        process.environment().put("CALLS", calls.toString());
        process.environment().put("SPRING_DATASOURCE_URL", "jdbc:postgresql://site");
        if (Files.exists(site.resolve("fail"))) {
            process.environment().put("FAIL", "1");
        }
        var running = process.start();
        var output = new String(running.getInputStream().readAllBytes());
        assertThat(running.waitFor()).as(output).isEqualTo(expectedExit);
        return Files.readString(calls);
    }
}
