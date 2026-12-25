package com.javaboard.config.custom;

import com.javaboard.service.settings.siteicon.SiteIcon;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.exceptions.TemplateInputException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The custom folder (JAVABOARD_CUSTOM_DIR) and the custom files a site build packaged in the jar (here
 * {@code src/test/resources/custom-packaged-test}) replace site templates and {@code /site-ui/} files, the folder
 * first, add custom.css and custom.js to site pages, fall back to the shipped files for everything they do not hold,
 * and never change an admin screen (admin templates, the fragments they share, the site files they load); only the
 * jar may add an admin screen javaboard does not ship (a site's own admin menu).
 */
class CustomFilesTest extends WebIntegrationTest {

    private static final Path CUSTOM = createCustomFolder();
    @Autowired
    private ITemplateEngine templates;

    @Autowired
    private SiteIcon siteIcon;

    private static final String PACKAGED = "custom-packaged-test";
    private static final Pattern SCRIPT_LINK = Pattern.compile("src=\"(/site-ui/custom-[0-9a-f]+\\.js)\"");
    private static final Pattern STYLE_LINK = Pattern.compile("href=\"(/site-ui/custom-[0-9a-f]+\\.css)\"");

    @DynamicPropertySource
    static void customFolder(DynamicPropertyRegistry registry) {
        registry.add("javaboard.custom.dir", CUSTOM::toString);
        registry.add("javaboard.custom.packaged", () -> PACKAGED);
    }

    private static Path createCustomFolder() {
        try {
            var root = Files.createTempDirectory("javaboard-custom-test");
            write(root.resolve("templates/index.html"), """
                    <!doctype html>
                    <html lang="ko" th:lang="${@siteLanguage.tag()}" xmlns:th="http://www.thymeleaf.org">
                    <head th:replace="~{fragments/head :: head(~{::title}, ~{})}"><title>Home</title></head>
                    <body><p id="custom-home">CUSTOM-HOME</p></body>
                    </html>
                    """);
            // A page that fails after more than a response buffer of output (a bad expression near the end).
            write(root.resolve("templates/register.html"), "<!doctype html><html lang=\"ko\" xmlns:th=\"http://www.thymeleaf.org\"><body>"
                    + "<p>BEFORE-THE-ERROR</p>".repeat(2000) + "<p th:text=\"${#strings.substring('abc', 10)}\"></p></body></html>");
            write(root.resolve("templates/admin/login.html"), "<p>CUSTOM-ADMIN</p>");
            write(root.resolve("templates/admin/folder-new.html"), "<p>CUSTOM-NEW-ADMIN</p>");
            write(root.resolve("templates/admin/site-brand.html"), "<span th:fragment=\"brand(dark)\">CUSTOM-BRAND</span>");
            write(root.resolve("templates/fragments/form.html"), "<div th:fragment=\"field(name, label, type, autocomplete, required, hint)\">CUSTOM-FORM</div>");
            write(root.resolve("static/site-ui/custom.css"), ".custom-marker{color:red}");
            write(root.resolve("static/site-ui/extra.txt"), "CUSTOM-EXTRA");
            write(root.resolve("static/site-ui/editor.js"), "CUSTOM-EDITOR");
            write(root.resolve("static/site-ui/icons/favicon.ico"), "CUSTOM-ICON");
            write(root.resolve("static/site-ui/icons/favicon-192.png"), "CUSTOM-ICON-192");
            write(root.resolve("templates/fragments/site-icon.html"), "<th:block th:fragment=\"links\">CUSTOM-ICON-LINKS</th:block>");
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @Test
    void aCustomTemplateReplacesTheShippedOneAndOthersFallBack() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var home = get(client, "/");
            assertThat(home.statusCode()).isEqualTo(200);
            assertThat(home.body()).as("the folder wins over the jar").contains("CUSTOM-HOME").doesNotContain("PACKAGED-HOME");

            var login = get(client, MEMBER_LOGIN);
            assertThat(login.statusCode()).isEqualTo(200);
            assertThat(login.body()).contains("name=\"username\"").doesNotContain("CUSTOM-FORM");
            assertThat(login.body()).as("the jar's footer replaces the shipped one").contains("PACKAGED-FOOTER");
        }
    }

    @Test
    void customCssIsLinkedOnSitePagesUnderAHashedUrl() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var login = get(client, MEMBER_LOGIN);
            var link = STYLE_LINK.matcher(login.body());
            assertThat(link.find()).as("custom.css link").isTrue();

            var css = get(client, link.group(1));
            assertThat(css.statusCode()).isEqualTo(200);
            assertThat(css.body()).contains("custom-marker");
            assertThat(css.headers().firstValue("cache-control").orElse("")).contains("public", "max-age=31536000");

            var script = SCRIPT_LINK.matcher(login.body());
            assertThat(script.find()).as("custom.js link from the jar").isTrue();
            assertThat(get(client, script.group(1)).body()).contains("packaged");

            assertThat(get(client, "/site-ui/extra.txt").body()).as("the folder wins over the jar").isEqualTo("CUSTOM-EXTRA");
            assertThat(get(client, "/site-ui/packaged.txt").body()).isEqualTo("PACKAGED-ONLY");
            assertThat(get(client, "/site-ui/site.css").statusCode()).isEqualTo(200);
        }
    }

    @Test
    void adminScreensAlwaysUseTheShippedFiles() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var adminLogin = get(client, ADMIN_LOGIN);
            assertThat(adminLogin.statusCode()).isEqualTo(200);
            assertThat(adminLogin.body()).contains("name=\"username\"").doesNotContain("CUSTOM-ADMIN").doesNotContain("CUSTOM-FORM")
                    .doesNotContain("PACKAGED-ADMIN");

            var editor = get(client, "/site-ui/editor.js");
            assertThat(editor.statusCode()).isEqualTo(200);
            assertThat(editor.body()).doesNotContain("CUSTOM-EDITOR");

            var rich = get(client, "/site-ui/rich.css");
            assertThat(rich.statusCode()).isEqualTo(200);
            assertThat(rich.body()).doesNotContain("PACKAGED-RICH");
        }
    }

    /** The tab icons are pictures: a site may replace them though admin pages show them too, but nothing else there. */
    @Test
    void theTabIconsCanBeReplacedButNotTheFragmentThatLinksThem() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            assertThat(get(client, "/site-ui/icons/favicon.ico").body()).isEqualTo("CUSTOM-ICON");
            assertThat(get(client, "/site-ui/icons/favicon-32.png").statusCode()).as("the shipped one").isEqualTo(200);
            assertThat(get(client, ADMIN_LOGIN).body()).contains("/site-ui/icons/favicon").doesNotContain("CUSTOM-ICON-LINKS");
        }
        var files = new CustomFiles(CUSTOM.toString(), PACKAGED);
        for (var icon : List.of("favicon.ico", "favicon-32.png", "favicon-192.png", "apple-touch-icon.png")) {
            assertThat(files.isProtectedAsset("icons/" + icon)).as(icon).isFalse();
        }
        assertThat(files.isProtected("fragments/site-icon")).isTrue();
    }

    /** What the message window shows as the site's mark: the site's own file, never one javaboard shipped. */
    @Test
    void theSitesOwnFilesAreToldFromTheShippedOnes() {
        assertThat(siteIcon.ownUrl()).isEqualTo("/site-ui/icons/favicon-192.png");

        var files = new CustomFiles(CUSTOM.toString(), PACKAGED);
        assertThat(files.hasOwn("icons/favicon-192.png")).as("in the folder").isTrue();
        assertThat(files.hasOwn("packaged.txt")).as("in the jar").isTrue();
        assertThat(files.hasOwn("icons/favicon-32.png")).as("shipped only").isFalse();
        assertThat(files.hasOwn("editor.js")).as("there, but admin screens load it: the shipped one is used").isFalse();
    }

    @Test
    void theJarsBrandReplacesJavaboardsOnTheAdminPagesButTheFoldersNever() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var adminLogin = get(client, ADMIN_LOGIN).body();
            assertThat(adminLogin).contains("PACKAGED-BRAND-DARK").doesNotContain("CUSTOM-BRAND")
                    .doesNotContain("javaboard <span");
        }
        assertThat(new AdminBrand(new CustomFiles(CUSTOM.toString(), PACKAGED)).custom()).isTrue();
        assertThat(new AdminBrand(new CustomFiles(CUSTOM.toString(), "custom-none")).custom())
                .as("the folder's site-brand never counts").isFalse();
    }

    @Test
    void onlyTheJarMayAddAdminScreensJavaboardDoesNotShip() {
        assertThat(templates.process("admin/packaged-test/hello", new Context())).contains("PACKAGED-NEW-ADMIN");
        assertThatThrownBy(() -> templates.process("admin/folder-new", new Context()))
                .as("the folder never adds an admin screen").isInstanceOf(TemplateInputException.class);

        var files = new CustomFiles(CUSTOM.toString(), PACKAGED);
        assertThat(files.isNewAdmin("admin/packaged-test/hello")).isTrue();
        assertThat(files.isNewAdmin("admin/login")).as("shipped admin screens are never replaced").isFalse();
        assertThat(files.isNewAdmin("admin/../index")).isFalse();
        assertThat(files.isNewAdmin("fragments/form")).isFalse();
    }

    @Test
    void theFragmentsAndFilesAdminScreensShareAreFoundFromTheShippedTemplates() {
        var files = new CustomFiles(CUSTOM.toString(), PACKAGED);
        assertThat(files.isProtected("admin/login")).isTrue();
        assertThat(files.isProtected("fragments/form")).isTrue();
        assertThat(files.isProtected("fragments/editor")).isTrue();
        assertThat(files.isProtected("fragments/policy")).isTrue();
        assertThat(files.isProtected("index")).isFalse();
        assertThat(files.isProtected("fragments/head")).isFalse();
        assertThat(files.isProtectedAsset("editor.js")).isTrue();
        assertThat(files.isProtectedAsset("rich.css")).isTrue();
        assertThat(files.isProtectedAsset("site.css")).isFalse();
        assertThat(files.hasStyle()).isTrue();
        assertThat(files.hasScript()).as("custom.js packaged in the jar").isTrue();
        assertThat(new CustomFiles(CUSTOM.toString(), "no-such-folder").hasScript()).isFalse();
    }

    @Test
    void aPageThatFailsHalfwayIsAnErrorNotACutOffPage() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var page = get(client, "/register");
            assertThat(page.statusCode()).as("drawn whole before it is sent (produce-partial-output-while-processing)").isEqualTo(500);
            assertThat(page.body()).doesNotContain("BEFORE-THE-ERROR");
        }
    }
}
