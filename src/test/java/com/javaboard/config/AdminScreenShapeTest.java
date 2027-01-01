package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Admin screens look alike (docs/common-code/admin-screens.md): what a screen is for stands behind the question mark
 * by its title, a list is searched with one button named "찾기", and the buttons at the end of a row share one shape.
 */
class AdminScreenShapeTest {

    private static final Path ADMIN_TEMPLATES = Path.of("src/main/resources/templates/admin");
    private static final Pattern HEAD = Pattern.compile("<header class=\"admin-head[\" ].*?</header>", Pattern.DOTALL);
    private static final Pattern FIND = Pattern.compile("<form\\b(?=[^>]*(?:method=\"(?:get|post)\"|role=\"search\"))(?=[^>]*class=\"admin-filter)"
            + ".*?</form>", Pattern.DOTALL);
    private static final Pattern PLAIN_SUBMIT = Pattern.compile("<button type=\"submit\">(.*?)</button>", Pattern.DOTALL);
    private static final Pattern PAGE_OF_PAGES = Pattern.compile("/ [^<]{0,80}페이지");
    /** A small bordered button of a table row, written out instead of {@code admin-row-button}. */
    private static final Pattern ROW_BUTTON = Pattern.compile("class=\"[^\"]*\\brounded border border-[a-z]+-\\d+ bg-white px-2\\b[^\"]*\"");

    @Test
    void everyAdminScreenHasTheSharedShape() throws IOException {
        var odd = new ArrayList<String>();
        try (var files = Files.walk(ADMIN_TEMPLATES)) {
            for (var file : files.filter(path -> path.toString().endsWith(".html")).sorted().toList()) {
                odd(Files.readString(file)).forEach(what -> odd.add(ADMIN_TEMPLATES.relativize(file) + ": " + what));
            }
        }
        assertThat(odd).isEmpty();
    }

    @Test
    void theCheckFindsWhatItDescribes() {
        assertThat(odd("<header class=\"admin-head\"><h1>가</h1><p class=\"admin-head-note\">나</p></header>")).hasSize(1);
        assertThat(odd("<header class=\"admin-head\"><button th:replace=\"~{admin/setting-rows :: ask('가')}\"></button>"
                + "<p class=\"admin-head-note\">나</p></header>")).isEmpty();
        assertThat(odd("<form method=\"get\" class=\"admin-filter\"><button type=\"submit\">조회</button></form>")).hasSize(1);
        assertThat(odd("<form method=\"get\" class=\"admin-filter\"><button type=\"submit\">찾기</button></form>")).isEmpty();
        assertThat(odd("<p>1 / 3 페이지</p>")).hasSize(1);
        assertThat(odd("<button class=\"edit rounded border border-sky-300 bg-white px-2 py-1\">수정</button>")).hasSize(1);
    }

    private static List<String> odd(String html) {
        var found = new ArrayList<String>();
        HEAD.matcher(html).results().map(head -> head.group())
                .filter(head -> head.contains("admin-head-note") && !head.contains("admin/setting-rows :: ask("))
                .forEach(head -> found.add("a note under the title without its question mark"));
        FIND.matcher(html).results().forEach(form -> {
            var names = PLAIN_SUBMIT.matcher(form.group()).results().map(button -> button.group(1).strip()).toList();
            if (!names.equals(List.of("찾기"))) {
                found.add("a search button named " + names);
            }
        });
        PAGE_OF_PAGES.matcher(html).results().forEach(words -> found.add("a page number beside the count: " + words.group()));
        ROW_BUTTON.matcher(html).results().forEach(button -> found.add("a row button of its own shape: " + button.group()));
        return found;
    }
}
