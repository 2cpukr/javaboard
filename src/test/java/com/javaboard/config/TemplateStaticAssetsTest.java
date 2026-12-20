package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every static file a template links with {@code th:src}/{@code th:href} exists under {@code static/}, so a renamed or
 * removed script or stylesheet fails here rather than as a 404 (and a page without its script) in the browser.
 */
class TemplateStaticAssetsTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Path STATIC = Path.of("src/main/resources/static");
    private static final Pattern LINKED = Pattern.compile(
            "th:(?:src|href)=\"@\\{(/[^}(\"'$]*?\\.(?:css|js|png|svg|ico|webp|jpe?g|gif|woff2?|json|txt))[}(]");
    /** Served by controllers, not files: the admin theme colours, robots.txt and the site's own custom/ files. */
    private static final Set<String> SERVED = Set.of("/site-ui/admin-theme.css", "/robots.txt",
            "/site-ui/custom.css", "/site-ui/custom.js");

    @Test
    void everyLinkedStaticFileExists() throws IOException {
        var missing = new ArrayList<String>();
        try (var files = Files.walk(TEMPLATES)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html")).toList()) {
                var matcher = LINKED.matcher(Files.readString(file));
                while (matcher.find()) {
                    var path = matcher.group(1);
                    if (!SERVED.contains(path) && !Files.isRegularFile(STATIC.resolve(path.substring(1)))) {
                        missing.add(TEMPLATES.relativize(file) + ": " + path);
                    }
                }
            }
        }
        assertThat(missing).isEmpty();
    }

    @Test
    void thePatternFindsLinkedFiles() {
        assertThat(LINKED.matcher("<script defer th:src=\"@{/site-ui/board.js}\"></script>").find()).isTrue();
        assertThat(LINKED.matcher("<link th:href=\"@{/site-ui/admin-theme.css(v=${x})}\">").find()).isTrue();
        assertThat(LINKED.matcher("<a th:href=\"@{/boards/{code}(code=${b.code})}\">").find()).isFalse();
    }
}
