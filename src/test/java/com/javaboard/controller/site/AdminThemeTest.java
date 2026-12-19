package com.javaboard.controller.site;

import com.javaboard.config.custom.AdminThemeVariables;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** The admin pages follow the site theme (site.theme): the same data-theme and the same colour variables as the site pages. */
class AdminThemeTest extends WebIntegrationTest {

    @Test
    void theAdminSignInPageCarriesTheSiteTheme() throws Exception {
        var response = get(browser(), "/admin/login");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("data-theme=\"javaboard\"", "admin-ink-bg");
    }

    @Test
    void theAdminStylesheetReadsTheThemesVariablesAndKnowsEveryTheme() throws Exception {
        var css = Files.readString(Path.of("src/main/resources/static/admin/common-ui/admin.css"));
        assertThat(css).contains("var(--brand-600)", "var(--jb-slate-", "[data-theme=dark]", ".admin-ink{");
    }

    @Test
    void theVariablesOfASitesOwnThemesAreServedToEveryone() throws Exception {
        var response = get(browser(), AdminThemeVariables.PATH);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("text/css"));
    }
}
