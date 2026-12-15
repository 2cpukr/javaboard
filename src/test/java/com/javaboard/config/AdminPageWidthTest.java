package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every admin screen follows one width rule (user decision 2026-12-15): the content beside the menu starts at the left,
 * never centered, and grows up to a fixed width — {@code admin-page} (1400px) for screens with tables, which fill it,
 * or {@code admin-page-form} (900px) for screens that are only a form. Both are defined once in
 * {@code src/main/tailwind/admin.css}.
 */
class AdminPageWidthTest {

    private static final Path ADMIN = Path.of("src/main/resources/templates/admin");
    private static final Pattern MAIN = Pattern.compile("<main id=\"content\" class=\"min-w-0[^>]*>");
    private static final Pattern FIRST_DIV = Pattern.compile("<div class=\"([^\"]*)\"");

    @Test
    void everyAdminScreenStartsAtTheLeftWithTheSharedWidth() throws IOException {
        int screens = 0;
        try (Stream<Path> files = Files.list(ADMIN)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html")).sorted().toList()) {
                var html = Files.readString(file);
                var main = MAIN.matcher(html);
                if (!main.find()) {
                    continue;
                }
                var div = FIRST_DIV.matcher(html);
                assertThat(div.find(main.end())).as(file + " wraps its content in a div").isTrue();
                var classes = div.group(1).split(" ");
                assertThat(classes[0]).as(file + " uses a shared page width").isIn("admin-page", "admin-page-form");
                assertThat(div.group(1)).as(file + " is not centered and sets no width of its own")
                        .doesNotContain("mx-auto").doesNotContain("max-w-");
                if (html.contains("<table")) {
                    assertThat(classes[0]).as(file + " has a table, so it takes the full page width").isEqualTo("admin-page");
                }
                screens++;
            }
        }
        assertThat(screens).isGreaterThan(30);
    }
}
