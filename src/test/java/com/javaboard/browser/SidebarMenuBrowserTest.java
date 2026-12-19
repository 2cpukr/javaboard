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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The sidebar menu (fragments/sidebar-parts :: menu) on a phone and a desktop: folded on phones until the 메뉴 button
 * opens it (site-ui/common.js), always shown on wide screens, also after closing it on a phone and widening the window.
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
    void onADesktopTheMenuIsAlwaysShownWithoutTheButton() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        assertThat(page.locator("#board-menu a[href='/boards/sbm_free']")).isVisible();
        assertThat(page.locator("#board-menu-toggle")).isHidden();
        assertThat(page.locator("[id='board-menu']").count()).isEqualTo(1);
    }
}
