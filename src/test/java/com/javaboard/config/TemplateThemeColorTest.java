package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Site screens take their accent colour from the theme: a button or selected tab is filled with the brand colour
 * ({@code bg-indigo-600}, which reads {@code --brand-600}), never with a dark slate fill that looks black in every
 * theme. Translucent backdrops ({@code bg-slate-900/40}) are fine. Admin screens have their own stylesheet.
 */
class TemplateThemeColorTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Pattern DARK_FILL = Pattern.compile("(?<![\\w:-])(?:hover:)?bg-slate-(?:700|800|900)(?![/\\d])");

    @Test
    void siteTemplatesFillButtonsWithTheBrandColourNotADarkSlate() throws IOException {
        var found = new ArrayList<String>();
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html")).sorted().toList()) {
                if (TEMPLATES.relativize(file).startsWith("admin")) {
                    continue;
                }
                var match = DARK_FILL.matcher(Files.readString(file));
                while (match.find()) {
                    found.add(TEMPLATES.relativize(file) + ": " + match.group());
                }
            }
        }
        assertThat(found).as("use bg-indigo-600 / hover:bg-indigo-500 so the theme's brand colour applies").isEmpty();
    }
}
