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
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * 마이페이지: going from one page to another, the tabs and the first card under them stay at the same place, on a
 * laptop and on a phone, with every tab showing, and their text is as large as the text of the other pages
 * (0.875rem). Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class MyPagesBrowserTest extends CollectionBrowserTestSupport {

    private static final String PASSWORD = "Br0wser!pages";
    private static final List<String> PATHS = List.of("/my/profile", "/my/articles", "/my/comments", "/my/scraps",
            "/my/collection", "/my/site-collections", "/my/points", "/my/points/gift", "/my/blocks", "/my/reports",
            "/my/sign-ins", "/my/profile/edit", "/my/withdraw");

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
    }

    @AfterAll
    void switchBack() {
        siteSettings().put(SiteCollectionSwitch.KEY, "false");
        siteSettings().put("point.gift_enabled", "false");
        siteSettings().put("point.enabled", "false");
    }

    /** The tabs' x, y and height, and the y of what follows them. */
    private record Place(double x, double y, double height, double card) {
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"laptop, 1215, 640, 1", "phone, 390, 844, 3"})
    void theTabsAndTheCardStayWhereTheyAre(String screen, int width, int height, int lines) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        signInAs("brm-member", PASSWORD);
        Place first = null;
        for (var path : PATHS) {
            page.navigate(path);
            assertThat(page.locator(".my-tabs > a").count()).as(path + ": every tab").isEqualTo(9);
            assertThat(page.locator(".my-tabs > a[aria-current=page]").count()).as(path + ": one chosen").isEqualTo(1);
            var tabs = page.locator(".my-tabs").boundingBox();
            var place = new Place(tabs.x, tabs.y, tabs.height, page.locator(".my-tabs + *").boundingBox().y);
            first = first == null ? place : first;
            assertThat(place.x()).as(path + ": left").isCloseTo(first.x(), within(0.5));
            assertThat(place.y()).as(path + ": top").isCloseTo(first.y(), within(0.5));
            assertThat(place.height()).as(path + ": height").isCloseTo(first.height(), within(0.5));
            assertThat(place.card()).as(path + ": the card").isCloseTo(first.card(), within(0.5));
            assertThat((List<?>) page.evaluate("""
                    [...document.querySelectorAll('.my-tabs > a, .my-label, .my-line')]
                        .filter(text => Math.abs(parseFloat(getComputedStyle(text).fontSize)
                            - 0.875 * parseFloat(getComputedStyle(document.documentElement).fontSize)) > 0.1)
                        .map(text => text.textContent.trim())""")).as(path + ": text of another size").isEmpty();
            expectNoSidewaysScroll(path);
            screenshot("my-pages-" + screen + path.substring(3).replace('/', '-'));
        }
        assertThat(((Number) page.evaluate("new Set([...document.querySelectorAll('.my-tabs > a')]"
                + ".map(tab => Math.round(tab.getBoundingClientRect().y))).size")).intValue())
                .as("lines of tabs").isEqualTo(lines);
    }
}
