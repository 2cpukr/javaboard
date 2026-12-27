package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** The site themes: built in, a site's own from javaboard.site.themes, and every site page writing data-theme. */
class SiteThemeTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Path SITE_CSS = Path.of("src/main/resources/static/site-ui/site.css");
    private static final Path THEMES_CSS = Path.of("src/main/resources/static/site-ui/themes.css");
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

    /** A visitor does not download the themes the site does not use, so all but the default are in a file of their own. */
    @Test
    void everyBuiltInThemeIsInTheFileAPageInItLoads() throws IOException {
        var siteTheme = new SiteTheme(mock(SettingCache.class), "plain|Plain", SiteTheme.DEFAULT);
        var site = Files.readString(SITE_CSS);
        var themes = Files.readString(THEMES_CSS);
        for (var choice : SiteTheme.BUILT_IN) {
            var theme = choice.value();
            assertThat(siteTheme.inThemesFile(theme)).as(theme).isEqualTo(!theme.equals(SiteTheme.DEFAULT));
            assertThat(siteTheme.inThemesFile(theme) ? themes : site).as(theme).contains("[data-theme=" + theme + "]");
            assertThat(siteTheme.inThemesFile(theme) ? site : themes).as(theme).doesNotContain("[data-theme=" + theme + "]");
        }
        assertThat(siteTheme.inThemesFile("plain")).as("a site's own is in its custom.css").isFalse();
        assertThat(siteTheme.inThemesFile(null)).isFalse();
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
