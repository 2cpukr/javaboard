package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Site screens take their accent colour from the theme: a button or selected tab is filled with the brand colour
 * ({@code bg-indigo-600}, which reads {@code --brand-600}), never with a dark slate fill that looks black in every
 * theme. Translucent backdrops ({@code bg-slate-900/40}) are fine. Admin screens have their own stylesheet.
 * No button on either is red: deleting and the like ask first, so the button need not warn (the owner's decision).
 */
class TemplateThemeColorTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Pattern DARK_FILL = Pattern.compile("(?<![\\w:-])(?:hover:)?bg-slate-(?:700|800|900)(?![/\\d])");

    /** A whole button tag; a {@code >} inside an attribute value does not end it. */
    private static final Pattern BUTTON = Pattern.compile("<button\\b(?:\"[^\"]*\"|[^>\"])*>");
    private static final Pattern RED = Pattern.compile("[\\w:-]*(?:rose|red)-\\d+");

    @Test
    void siteTemplatesFillButtonsWithTheBrandColourNotADarkSlate() throws IOException {
        var found = new ArrayList<String>();
        for (var file : templates()) {
            if (!TEMPLATES.relativize(file).startsWith("admin")) {
                collect(found, file, DARK_FILL.matcher(Files.readString(file)));
            }
        }
        assertThat(found).as("use bg-indigo-600 / hover:bg-indigo-500 so the theme's brand colour applies").isEmpty();
    }

    @Test
    void noButtonIsRedOnTheSiteOrTheAdminScreens() throws IOException {
        var found = new ArrayList<String>();
        for (var file : templates()) {
            var buttons = BUTTON.matcher(Files.readString(file));
            while (buttons.find()) {
                collect(found, file, RED.matcher(buttons.group()));
            }
        }
        assertThat(found).as("deleting asks first, so its button looks like the ones beside it").isEmpty();
    }

    private static List<Path> templates() throws IOException {
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            return files.filter(path -> path.toString().endsWith(".html")).sorted().toList();
        }
    }

    private static void collect(List<String> found, Path file, Matcher match) {
        while (match.find()) {
            found.add(TEMPLATES.relativize(file) + ": " + match.group());
        }
    }
}
