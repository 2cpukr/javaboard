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
 * Ad blockers hide elements by their {@code id} and {@code class} (EasyList has {@code ##.ad-place}, its cookie list
 * {@code ###permission-bar}, its social list {@code ##.share-bar}): what the site shows must not have such a name.
 */
class TemplateBlockedNamesTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Pattern NAMES = Pattern.compile("(?<![\\w-])(?:id|class|th:id|th:classappend)=\"([^\"]*)\"");
    /** Whole words of a name: {@code ad-place}, but not {@code upload-boards} or {@code find-ads-setting}. */
    private static final Pattern BLOCKED = Pattern.compile("(?<![\\w-])(?:(?:ads?|advert\\w*|sponsor\\w*)(?:[-_][\\w-]+)?"
            + "|permission-bar|share-(?:bar|row))(?![\\w-])");

    @Test
    void nothingShownHasANameAdBlockersHide() throws IOException {
        var found = new ArrayList<String>();
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html")).sorted().toList()) {
                NAMES.matcher(Files.readString(file)).results().flatMap(names -> BLOCKED.matcher(names.group(1)).results())
                        .forEach(name -> found.add(TEMPLATES.relativize(file) + ": " + name.group()));
            }
        }
        assertThat(found).isEmpty();
    }
}
