package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The menu (fragments/sidebar-parts :: menuNav) on a phone and a desktop: folded on phones, together with the sidebar's
 * cards and 사이트 정보, until 게시판 on the bar at the bottom (fragments/phone-bar) opens it (site-ui/common.js), always shown on wide screens, also after closing it on a phone and widening the window.
 * Board codes start with "sbm_".
 */
@BrowserTest
class SidebarMenuBrowserTest extends BrowserTestSupport {

    @Autowired
    private BoardGroupRepository boardGroups;

    @Autowired
    private BoardRepository boards;

    @BeforeAll
    void seed() {
        if (boards.findByCode("sbm_free").isPresent()) {
            return;
        }
        var group = boardGroups.save(new BoardGroup("sbm_group", "메뉴 그룹", 0, true));
        var board = boards.save(new Board(group, "sbm_free",
                new BoardSettings("메뉴 자유게시판", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission, AclSubjectType.LEVEL, "1"));
        }
    }

    @Test
    void onAPhoneTheMenuStartsFoldedAndTheButtonOpensAndClosesIt() {
        openPage(new Browser.NewContextOptions().setViewportSize(390, 800).setIsMobile(true).setHasTouch(true));
        page.navigate("/");
        var toggle = page.locator("#board-menu-toggle");
        var menu = page.locator("#board-menu");
        assertThat(toggle).isVisible();
        assertThat(toggle).hasAttribute("aria-expanded", "false");
        assertThat(menu).isHidden();
        screenshot("sidebar-menu-phone-folded");

        toggle.click();
        assertThat(toggle).hasAttribute("aria-expanded", "true");
        assertThat(menu.locator("a[href='/boards/sbm_free']")).isVisible();
        screenshot("sidebar-menu-phone-open");
        expectNoSidewaysScroll("sidebar-menu-phone-open");

        // The keyboard works too (a real button): Enter closes it again.
        toggle.focus();
        page.keyboard().press("Enter");
        assertThat(toggle).hasAttribute("aria-expanded", "false");
        assertThat(menu).isHidden();

        // Closed on a phone, then the window gets wide: the menu shows and the button goes away.
        for (var width : new int[]{1023, 1024, 1280}) {
            page.setViewportSize(width, 800);
            if (width < 1024) {
                assertThat(menu).isHidden();
                assertThat(toggle).isVisible();
            } else {
                assertThat(menu).isVisible();
                assertThat(toggle).isHidden();
            }
        }
    }

    @Test
    void onAPhoneThePageStartsUnderTheHeaderAndTheMenuHoldsTheSiteInformation() {
        // A phone's browser says so in its user agent (PhoneRequest): its pages come without the footer.
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                .setUserAgent("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"));
        page.navigate("/");
        screenshot("home-mobile");

        // The bar at the bottom carries 로그인 and 게시판, which opens the menu; 사이트 정보 is folded into the menu
        // and a phone's page has no footer.
        assertThat(page.locator("#phone-bar a[href^='/login']")).isVisible();
        assertThat(page.locator("#login-card")).isHidden();
        assertThat(page.locator("#site-info")).isHidden();
        assertThat(page.locator("#site-footer")).hasCount(0);
        var names = page.locator("#board-strip").boundingBox();
        var content = page.locator("#content").boundingBox();
        assertThat(content.y - (names.y + names.height)).as("content right under the names of the boards").isLessThan(16);
        expectNoSidewaysScroll("home-mobile");
        assertThat(page.locator("#menu-toggle, #mobile-menu")).hasCount(0);

        // Open: the boards alone under their page's name (로그인 is on the bar), with 사이트 정보 below, which unfolds the footer's contents in place.
        page.locator("#board-menu-toggle").click();
        assertThat(page.locator("#login-card")).isHidden();
        assertThat(page.locator("#board-menu > .menu-name")).hasText("게시판");
        assertThat(page.locator("#board-menu a[href='/boards/sbm_free']")).isVisible();
        assertThat(page.locator("#content")).isHidden();
        // A group's name is on a line of its own over its boards, not beside them (user request 2026-12-28).
        var group = page.locator("#board-menu > div", new Page.LocatorOptions().setHas(page.locator("a[href='/boards/sbm_free']")));
        var name = group.locator("p").boundingBox();
        var boardsOfIt = group.locator("ul").boundingBox();
        assertThat(name.y + name.height).as("the name over the boards").isLessThanOrEqualTo(boardsOfIt.y + 1);
        assertThat(name.x).as("at the same edge").isCloseTo(boardsOfIt.x, within(1.0));
        page.locator("#site-info button").click();
        assertThat(page.locator("#site-info-body")).containsText("All rights reserved");
        assertThat(page.locator("#board-menu")).isVisible();
        screenshot("home-mobile-menu");
        expectNoSidewaysScroll("home-mobile-menu");

        page.locator("#phone-bar a[href^='/login']").click();
        page.locator("#content a[href='/register']").first().click();
        page.waitForURL("**/register");
        assertThat(page.locator("h1")).hasText("회원가입");
    }

    @Test
    void onADesktopTheMenuIsAlwaysShownWithoutTheButton() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        assertThat(page.locator("#board-menu a[href='/boards/sbm_free']")).isVisible();
        assertThat(page.locator("#board-menu-toggle")).isHidden();
        assertThat(page.locator("[id='board-menu']").count()).isEqualTo(1);
    }

    @Test
    void theCurrentBoardsTabIsInSightAndAPhoneHasNoTabs() {
        if (boards.findByCode("sbm_tab1").isEmpty()) {
            var group = boardGroups.save(new BoardGroup("sbm_tabs", "탭 그룹", 1, true));
            for (var number = 1; number <= 8; number++) {
                var code = "sbm_tab" + number;
                var board = boards.save(new Board(group, code,
                        new BoardSettings("탭 게시판 " + number, null, 15, DeletedCommentDisplay.SHOW_TEXT, number, true)));
                for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
                    aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission, AclSubjectType.LEVEL, "1"));
                }
            }
        }
        openPage(new Browser.NewContextOptions().setViewportSize(1024, 800));
        for (var number : new int[]{1, 5, 8}) {
            page.navigate("/boards/sbm_tab" + number);
            var current = page.locator(".board-tabs a[aria-current='page']");
            assertThat(current).hasText("탭 게시판 " + number);
            assertThat((Boolean) current.evaluate("""
                    tab => { const a = tab.getBoundingClientRect(), row = tab.parentElement.getBoundingClientRect();
                             return a.left >= row.left && a.right <= row.right; }""")).as("tab " + number + " in sight").isTrue();
            assertThat(((Number) page.evaluate("window.scrollY")).intValue()).isZero();
        }
        screenshot("board-tabs");
        page.setViewportSize(390, 800);
        assertThat(page.locator(".board-tabs")).isHidden();
    }
}
