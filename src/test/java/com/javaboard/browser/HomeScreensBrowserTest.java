package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.BoundingBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The home page layout in headless Chromium: two columns with the sidebar on the right on a desktop,
 * where visitors get only the logo in the header (a phone's page is in
 * SidebarMenuBrowserTest), and one gap between all the boxes. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class HomeScreensBrowserTest extends BrowserTestSupport {

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @BeforeAll
    void seed() {
        // First in the menu so the home page widgets (first boards only) include these boards.
        var group = groupRepository.save(new BoardGroup("hgap_group", "간격 그룹", -100, true));
        for (var code : new String[]{"hgap_left", "hgap_right"}) {
            boardRepository.save(new Board(group, code, new BoardSettings("간격 " + code.substring(5), null, 15,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(false, false, false), false)));
        }
        aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), AclPermission.LIST,
                AclSubjectType.LEVEL, "1"));
    }

    @Test
    void theBoxesOfTheHomePageAreAllTheSameGapApart() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        var header = box("#site-header");
        var recent = box("#recent-posts");
        var widgets = page.locator(".board-group", new Page.LocatorOptions().setHasText("간격 left")).locator(".board-widget");
        var left = widgets.nth(0).boundingBox();
        var right = widgets.nth(1).boundingBox();
        var gap = right.x - left.x - left.width;
        assertThat(gap).as("between two boards").isBetween(12.0, 17.0);
        assertThat(recent.y - header.y - header.height).as("under the header").isCloseTo(gap, within(1.0));
        assertThat(box("#site-sidebar").x - recent.x - recent.width).as("beside the sidebar").isCloseTo(gap, within(1.0));
        assertThat(page.locator(".board-group").first().boundingBox().y - recent.y - recent.height)
                .as("under the newest posts").isCloseTo(gap, within(1.0));
    }

    private BoundingBox box(String selector) {
        return page.locator(selector).boundingBox();
    }

    @Test
    void onADesktopTheSidebarSitsRightOfTheContentAndTheHeaderHasOnlyTheLogo() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        screenshot("home-desktop");

        var content = page.locator("#content").boundingBox();
        var sidebar = page.locator("#site-sidebar").boundingBox();
        assertThat(sidebar.x).as("sidebar right of the content").isGreaterThan(content.x + content.width - 1);
        assertThat(sidebar.width / (content.width + sidebar.width)).as("sidebar share").isBetween(0.2, 0.27);
        assertThat(page.locator("#menu-toggle")).hasCount(0);
        assertThat(page.locator("#site-header a:visible")).hasCount(1);
        assertThat(page.locator("#site-header a[href='/']")).containsText("javaboard", new com.microsoft.playwright.assertions.LocatorAssertions.ContainsTextOptions().setIgnoreCase(true));
        // On a wide screen visitors sign in and sign up from the sidebar login card, not from the header (its icons are for phones).
        assertThat(page.locator("#site-header-actions")).isHidden();
        assertThat(page.locator("#login-card a[href='/register']")).isVisible();
        assertThat(page.locator("#site-footer")).isVisible();
    }
}
