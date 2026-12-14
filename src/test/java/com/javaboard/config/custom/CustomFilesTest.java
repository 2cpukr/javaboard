package com.javaboard.config.custom;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The custom folder (JAVABOARD_CUSTOM_DIR) replaces site templates and {@code /site-ui/} files, adds custom.css and
 * custom.js to site pages, falls back to the shipped files for everything it does not hold, and never changes an
 * admin screen (admin templates, the fragments they share, the site files they load).
 */
class CustomFilesTest extends WebIntegrationTest {

    private static final Path CUSTOM = createCustomFolder();
    private static final Pattern STYLE_LINK = Pattern.compile("href=\"(/site-ui/custom-[0-9a-f]+\\.css)\"");

    @DynamicPropertySource
    static void customFolder(DynamicPropertyRegistry registry) {
        registry.add("javaboard.custom.dir", CUSTOM::toString);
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
            write(root.resolve("templates/admin/login.html"), "<p>CUSTOM-ADMIN</p>");
            write(root.resolve("templates/fragments/form.html"), "<div th:fragment=\"field(name, label, type, autocomplete, required, hint)\">CUSTOM-FORM</div>");
            write(root.resolve("static/site-ui/custom.css"), ".custom-marker{color:red}");
            write(root.resolve("static/site-ui/extra.txt"), "CUSTOM-EXTRA");
            write(root.resolve("static/site-ui/editor.js"), "CUSTOM-EDITOR");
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
            assertThat(home.body()).contains("CUSTOM-HOME");

            var login = get(client, MEMBER_LOGIN);
            assertThat(login.statusCode()).isEqualTo(200);
            assertThat(login.body()).contains("name=\"username\"").doesNotContain("CUSTOM-FORM");
        }
    }

    @Test
    void customCssIsLinkedOnSitePagesUnderAHashedUrl() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var login = get(client, MEMBER_LOGIN);
            var link = STYLE_LINK.matcher(login.body());
            assertThat(link.find()).as("custom.css link").isTrue();
            assertThat(login.body()).as("no custom.js link without the file").doesNotContainPattern("/site-ui/custom-[0-9a-f]+\\.js");

            var css = get(client, link.group(1));
            assertThat(css.statusCode()).isEqualTo(200);
            assertThat(css.body()).contains("custom-marker");
            assertThat(css.headers().firstValue("cache-control").orElse("")).contains("public", "max-age=31536000");

            assertThat(get(client, "/site-ui/extra.txt").body()).isEqualTo("CUSTOM-EXTRA");
            assertThat(get(client, "/site-ui/site.css").statusCode()).isEqualTo(200);
        }
    }

    @Test
    void adminScreensAlwaysUseTheShippedFiles() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var adminLogin = get(client, ADMIN_LOGIN);
            assertThat(adminLogin.statusCode()).isEqualTo(200);
            assertThat(adminLogin.body()).contains("name=\"username\"").doesNotContain("CUSTOM-ADMIN").doesNotContain("CUSTOM-FORM");

            var editor = get(client, "/site-ui/editor.js");
            assertThat(editor.statusCode()).isEqualTo(200);
            assertThat(editor.body()).doesNotContain("CUSTOM-EDITOR");
        }
    }

    @Test
    void theFragmentsAndFilesAdminScreensShareAreFoundFromTheShippedTemplates() {
        var files = new CustomFiles(CUSTOM.toString());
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
        assertThat(files.hasScript()).isFalse();
    }
}
