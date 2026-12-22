package com.javaboard.config;

import com.javaboard.JavaboardApplication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.aot.AbstractAotProcessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The jar's beans are worked out while it is built, so the code must not choose beans by the server's settings, nor ask
 * for a lazy proxy of a class (it cannot be made from the prepared classes and stopped the start). The jar itself is
 * started by scripts/check-jar.sh.
 */
class PreparedStartTest {

    private static final Pattern DECIDED_AT_THE_BUILD =
            Pattern.compile("@(ConditionalOn\\w+|Conditional|Profile|Lazy)\\b(?!})");

    @AfterEach
    void clear() {
        System.clearProperty(PreparedStart.PROPERTY);
        System.clearProperty(AbstractAotProcessor.AOT_PROCESSING);
    }

    @Test
    void beansAreNotChosenByTheServersSettings() throws IOException {
        try (var files = Files.walk(Path.of("src/main/java"))) {
            assertThat(files.filter(file -> file.toString().endsWith(".java")).filter(PreparedStartTest::decides))
                    .as("choose in a @Bean method (PresenceStoreConfig), or ask an ObjectProvider").isEmpty();
        }
    }

    private static boolean decides(Path file) {
        try {
            return Files.readAllLines(file).stream().filter(line -> !line.strip().startsWith("*") && !line.strip().startsWith("//"))
                    .anyMatch(line -> DECIDED_AT_THE_BUILD.matcher(line).find());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void theNameOfThePreparedBeansFollowsTheMainClass() {
        assertThat(PreparedStart.BEANS).isEqualTo(JavaboardApplication.class.getName() + "__ApplicationContextInitializer");
    }

    @Test
    void withoutPreparedBeansItStartsTheOrdinaryWay() {
        PreparedStart.useIfPresent();
        assertThat(System.getProperty(PreparedStart.PROPERTY)).isNull();
    }

    @Test
    void onlyTheBuildKeepsQuietAndStillShowsWarnings() {
        assertThat(PreparedStart.buildSettings()).isEmpty();
        System.setProperty(AbstractAotProcessor.AOT_PROCESSING, "true");
        assertThat(PreparedStart.buildSettings()).containsEntry("logging.level.root", "WARN");
    }
}
