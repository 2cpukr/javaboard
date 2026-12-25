package com.javaboard.browser;

import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * 마이페이지: going from one page to another, all the words over them and the first card stay at the same place, on a laptop
 * and on a phone, in one line, and their text is as large as the text of the other pages (0.875rem). The first page
 * shows the newest of each list, 내 정보 changes a thing in its row, and the search of the scraps opens without moving
 * the list. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class MyPagesBrowserTest extends CollectionBrowserTestSupport {

    private static final String PASSWORD = "Br0wser!pages";
    private static final List<String> PATHS = List.of("/my", "/my/articles", "/my/comments", "/my/scraps", "/my/profile",
            "/my/profile?edit=nickname", "/my/collection", "/my/site-collections", "/my/points", "/my/points/gift",
            "/my/blocks", "/my/reports", "/my/sign-ins", "/my/withdraw");

    @Autowired
    private PostCollectionRepository looks;

    @Autowired
    private SiteCollectionRepository siteCollections;

    @BeforeAll
    void seed() {
        var member = members().member("brm-member", PASSWORD, "한줄메뉴");
        siteSettings().put("point.enabled", "true");
        siteSettings().put("point.gift_enabled", "true");
        siteSettings().put(CollectionSwitch.KEY, "true");
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        var site = new SiteCollection(looks.save(PostCollection.ofSite("brm-site")), "한 줄 모음", 90);
        site.assign(member.getId());
        siteCollections.save(site);
        boards("brm", "마이페이지 그룹");
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE code = 'brm_open'");
        openPage(new Browser.NewContextOptions());
        signInAs("brm-member", PASSWORD);
        for (int post = 1; post <= 4; post++) {
            write("brm_open", "마이페이지 글 " + post, null);
            page.locator("#scrap .scrap-button").click();
            assertThat(page.locator("#scrap .scrap-button")).hasAttribute("aria-pressed", "true");
        }
        closePageAndCheckTheConsole();
    }

    @AfterAll
    void switchBack() {
        siteSettings().put(SiteCollectionSwitch.KEY, "false");
        siteSettings().put("point.gift_enabled", "false");
        siteSettings().put("point.enabled", "false");
    }

    /** The line's x, y and height, the x of each word in sight, and the y of what follows them. */
    private record Place(double x, double y, double height, List<?> words, double card) {
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"laptop, 1215, 640", "phone, 390, 844", "small-phone, 320, 640"})
    void theWordsAndTheCardStayWhereTheyAre(String screen, int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        signInAs("brm-member", PASSWORD);
        Place first = null;
        for (var path : PATHS) {
            page.navigate(path);
            assertThat(page.locator(".my-tabs > a[aria-current=page]").count()).as(path + ": one chosen").isEqualTo(1);
            assertThat(((Number) page.evaluate("new Set([...document.querySelectorAll('.my-tabs > a:not([aria-current])')]"
                    + ".map(word => getComputedStyle(word).color)).size")).intValue()).as(path + ": tones of the others").isEqualTo(1);
            var tabs = page.locator(".my-tabs").boundingBox();
            var place = new Place(tabs.x, tabs.y, tabs.height, (List<?>) page.evaluate("""
                    [...document.querySelectorAll('.my-tabs > a')].filter(word => word.getClientRects().length)
                        .map(word => Math.round(word.getBoundingClientRect().x))"""), page.locator(".my-tabs + *").boundingBox().y);
            assertThat(place.words()).as(path + ": every word").hasSize(5);
            first = first == null ? place : first;
            assertThat(place.x()).as(path + ": left").isCloseTo(first.x(), within(0.5));
            assertThat(place.y()).as(path + ": top").isCloseTo(first.y(), within(0.5));
            assertThat(place.height()).as(path + ": height").isCloseTo(first.height(), within(0.5));
            assertThat(place.words()).as(path + ": each word").isEqualTo(first.words());
            assertThat(place.card()).as(path + ": the card").isCloseTo(first.card(), within(0.5));
            assertThat((List<?>) page.evaluate("""
                    [...document.querySelectorAll('.my-tabs > a, .my-fact, .my-row-form, .my-label, .my-line')]
                        .filter(text => innerWidth > 350 && Math.abs(parseFloat(getComputedStyle(text).fontSize)
                            - 0.875 * parseFloat(getComputedStyle(document.documentElement).fontSize)) > 0.1)
                        .map(text => text.textContent.trim())""")).as(path + ": text of another size").isEmpty();
            assertThat((List<?>) page.evaluate("""
                    [...document.querySelectorAll('.my-tabs ~ *')].filter(box => box.getClientRects().length)
                        .map(box => box.getBoundingClientRect())
                        .map((box, i, all) => i === 0 ? 0 : box.top - all[i - 1].bottom).slice(1)
                        .filter(gap => Math.abs(gap - parseFloat(getComputedStyle(document.documentElement).fontSize)) > 0.5)"""))
                    .as(path + ": boxes further apart or closer than elsewhere").isEmpty();
            expectNoSidewaysScroll(path);
            screenshot("my-pages-" + screen + path.substring(3).replaceAll("[/?=]", "-"));
        }
        assertThat(((Number) page.evaluate("new Set([...document.querySelectorAll('.my-tabs > a')]"
                + ".map(word => Math.round(word.getBoundingClientRect().y))).size")).intValue())
                .as("lines of words").isEqualTo(1);
    }

    /** A phone shows three rows of a list, so that every box is a flick away; a laptop shows the four boxes two by two. The
        name of a box opens its page, where a board's name and its count stay apart. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"laptop, 1215, 640, 4, 2", "phone, 390, 844, 3, 1"})
    void theFirstPageShowsTheNewestOfEachListInItsBox(String screen, int width, int height, int rows, int columns) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my");
        for (var box : List.of("#my-articles", "#my-scraps")) {
            assertThat(page.locator(box + " li:visible")).hasCount(rows);
            assertThat(page.locator(box + " li").first()).containsText("마이페이지 글 4");
        }
        assertThat(page.locator("#my-info .my-fact:visible")).hasCount(page.locator("#my-info .my-fact").count());
        assertThat(((Number) page.evaluate("new Set([...document.querySelectorAll('.my-boxes > section')]"
                + ".map(box => Math.round(box.getBoundingClientRect().x))).size")).intValue()).as("columns").isEqualTo(columns);
        page.locator("#my-articles-title a").click();
        page.waitForURL("**/my/articles");
        assertThat(((Number) page.evaluate("""
                Math.min(...[...document.querySelectorAll('.search-tabs > a')].map(tab => {
                    const count = tab.lastElementChild, name = count.previousElementSibling?.firstChild ?? tab.firstChild;
                    const word = document.createRange();
                    word.setStart(name, 0);
                    word.setEnd(name, name.data.trimEnd().length);
                    return count.getBoundingClientRect().left - word.getBoundingClientRect().right;
                }))""")).doubleValue()).as("between a board's name and its count").isGreaterThan(2);
    }

    /** A press puts the row's form in its place, one at a time, and 취소 puts back what is stored and the row. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 390})
    void aRowOpensItsFormInItsPlaceAndCancelClosesIt(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/profile");
        var nickname = page.locator("#row-nickname");
        var place = nickname.boundingBox();
        var value = nickname.locator(".my-fact-now").boundingBox().x;
        nickname.locator("summary").click();
        assertThat(page.locator("#nickname")).isFocused();
        var name = nickname.locator("label").first().boundingBox();
        assertThat(name.y + name.height / 2).as("on the line of the row").isBetween(place.y, place.y + place.height);
        assertThat(page.locator("#nickname").boundingBox().x).as("where the value was").isCloseTo(value, within(0.5));
        page.locator("#nickname").fill("안쓸닉네임");

        page.locator("#row-email > summary").click();
        assertThat(page.locator("#email")).isFocused();
        assertThat(page.locator("#nickname")).isHidden();
        page.locator("#row-email .my-row-close").click();
        assertThat(page.locator("#email")).isHidden();
        assertThat(page.locator("#row-email > summary")).isFocused();

        nickname.locator("summary").click();
        nickname.locator(".my-row-close").click();
        assertThat(nickname.boundingBox().height).as("as it was").isCloseTo(place.height, within(0.5));
        nickname.locator("summary").click();
        assertThat(page.locator("#nickname")).hasValue("한줄메뉴");
    }

    /** The magnifier stands at the end of the head row; its box opens there, at most half as wide on a laptop, and the list stays where it is. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 390})
    void theSearchOfTheScrapsOpensWithoutMovingTheList(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/scraps");
        var top = page.locator(".my-rows").boundingBox().y;
        assertThat(page.locator("#search-fold")).isHidden();
        var glass = page.locator(".search-open svg").boundingBox();
        var row = page.locator(".activity-row").first().boundingBox();
        assertThat(glass.x + glass.width).as("over the ends of the rows").isCloseTo(row.x + row.width, within(2.0));
        page.locator(".search-open").click();
        assertThat(page.locator("#search-query")).isFocused();
        assertThat(page.locator(".search-close svg").boundingBox().x).as("closes where it opened").isCloseTo(glass.x, within(0.5));
        assertThat(page.locator(".my-rows").boundingBox().y).as("the list").isCloseTo(top, within(0.5));
        var share = page.locator("#search-fold").boundingBox().width / page.locator(".search-bar").boundingBox().width;
        assertThat(share).as("share of the row").isBetween(width < 640 ? 0.85 : 0.4, width < 640 ? 1.05 : 0.51);
        expectNoSidewaysScroll("search " + width);
        page.locator("#search-query").fill("글 2");
        page.keyboard().press("Enter");
        page.waitForURL("**/my/scraps?q=*");
        assertThat(page.locator(".activity-row")).hasCount(1);
        assertThat(page.locator(".search-result")).containsText("검색 결과");
        assertThat(page.locator(".my-rows").boundingBox().y).as("the list of what was found").isCloseTo(top, within(0.5));
        screenshot("my-pages-search-" + width);
    }
}
