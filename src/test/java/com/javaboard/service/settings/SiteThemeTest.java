package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The site themes: built in, a site's own from javaboard.site.themes, and every site page writing data-theme. */
class SiteThemeTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Path SITE_CSS = Path.of("src/main/resources/static/site-ui/site.css");
    private static final Pattern HTML_TAG = Pattern.compile("<html\\b[^>]*>", Pattern.DOTALL);

    @Test
    void builtInThemesComeFirstAndASiteAddsItsOwn() {
        var choices = SiteTheme.withSiteThemes(" flowbite-2cpu | Flowbite 2cpu , plain");
        assertThat(choices).extracting(SiteSettingDefinition.Choice::value)
                .startsWith("javaboard").endsWith("merakiui", "flowbite-2cpu", "plain");
        assertThat(choices.get(choices.size() - 2).label()).isEqualTo("Flowbite 2cpu (사이트 테마)");
        assertThat(choices.get(choices.size() - 1).label()).isEqualTo("plain (사이트 테마)");
        assertThat(SiteTheme.withSiteThemes("")).hasSize(SiteTheme.BUILT_IN.size());
    }

    @Test
    void aMalformedSiteThemeIdStopsStartUp() {
        assertThatThrownBy(() -> SiteTheme.withSiteThemes("Bad Theme|x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SiteTheme.withSiteThemes("a\"b")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void everyBuiltInThemeIsInTheSiteStylesheet() throws IOException {
        var css = Files.readString(SITE_CSS);
        for (var choice : SiteTheme.BUILT_IN) {
            assertThat(css).as(choice.value()).contains("[data-theme=" + choice.value() + "]");
        }
    }

    @Test
    void everySitePageTemplateWritesTheTheme() throws IOException {
        int pages = 0;
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html"))
                    .filter(path -> !TEMPLATES.relativize(path).startsWith("admin")).sorted().toList()) {
                var html = Files.readString(file);
                var tag = HTML_TAG.matcher(html);
                if (!tag.find() || tag.group().contains("th:replace=") || !html.contains("<head>")) {
                    continue;
                }
                assertThat(tag.group()).as(file.toString()).contains("th:with=\"siteThemeName=${@siteTheme.current()}\" th:data-theme=\"${siteThemeName}\"");
                pages++;
            }
        }
        assertThat(pages).as("layouts/default, layouts/narrow and the other whole pages").isGreaterThanOrEqualTo(2);
    }
}
