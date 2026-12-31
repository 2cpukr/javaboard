package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 내 게시판 in headless Chromium (user decision 2026-12-30): the star, the three shapes a member chooses from on a wide screen, and
 * the one of a phone. Usernames start with "browser-mine-", board codes with "bmb_".
 */
@BrowserTest
class MyBoardsBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!mine";
    private static final String TAB = "/my/boards";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeAll
    void seed() {
        members().member("browser-mine-wide", PASSWORD, "넓은별회원");
        members().member("browser-mine-phone", PASSWORD, "폰별회원");
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("bmb_group", "별 고르는 그룹", 0, true);
            entityManager.persist(group);
            for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission, AclSubjectType.LEVEL, "1"));
            }
            for (var name : List.of("하드웨어", "네트워크", "가상화")) {
                entityManager.persist(new Board(group, code(name), new BoardSettings(name, null, 20, DeletedCommentDisplay.SHOW_TEXT,
                        0, true, new BoardVoting(true, false, false))));
            }
        });
    }

    private static String code(String name) {
        return "bmb_" + switch (name) {
            case "하드웨어" -> "hw";
            case "네트워크" -> "net";
            default -> "vm";
        };
    }

    private void open(int width, String username) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 740).setIsMobile(width < 1024).setHasTouch(width < 1024));
        signInAs(username, PASSWORD);
    }

    private Locator star() {
        return page.locator(".my-board-star:visible");
    }

    private void pick(String name) {
        page.navigate("/boards/" + code(name));
        assertThat(star()).hasAttribute("aria-pressed", "false");
        star().click();
        assertThat(star()).hasAttribute("aria-pressed", "true");
    }

    private Locator below(String name) {
        return page.locator("#board-menu > div:not(#my-boards)").getByText(name);
    }

    private void choose(String shape) {
        page.navigate(TAB);
        page.locator("#my-shape-" + shape).check();
        // The menu or the bar changes at once, without loading the page.
        assertThat(page.locator(shape.equals("row") ? "#my-boards-row" : "#all-boards")).isVisible();
        page.navigate("/boards/" + code("하드웨어"));
    }

    @Test
    void aWideScreenShowsThemInTheChosenShape() {
        open(1280, "browser-mine-wide");
        pick("하드웨어");
        pick("가상화");
        var mine = page.locator("#my-boards");
        assertThat(mine.locator("a")).hasText(new String[]{"하드웨어", "가상화"});
        assertThat(below("네트워크")).isVisible();
        screenshot("my-boards-top");

        page.navigate(TAB);
        page.locator("button[aria-label='가상화 위로']").click();
        assertThat(mine.locator("a")).hasText(new String[]{"가상화", "하드웨어"});
        assertThat(page.locator("button[aria-label='가상화 위로']")).isDisabled();
        assertThat(page.locator(".my-tabs > a[aria-current=page]")).hasText("내 게시판");
        assertThat(page.locator(".my-order").boundingBox().x).as("beside the menu it changes")
                .isGreaterThan(page.locator(".my-picks").boundingBox().x + page.locator(".my-picks").boundingBox().width);
        screenshot("my-boards-tab");

        page.evaluate("window.here = true");
        page.locator("button[role=switch][aria-label='네트워크']").click();
        assertThat(mine.locator("a")).hasText(new String[]{"가상화", "하드웨어", "네트워크"});
        assertThat(page.locator("button[role=switch][aria-label='네트워크']")).hasAttribute("aria-checked", "true");
        assertThat(page.locator("button[role=switch][aria-label='네트워크']")).isFocused();
        page.locator("button[role=switch][aria-label='네트워크']").click();
        assertThat(mine.locator("a")).hasCount(2);
        assertThat((Boolean) page.evaluate("window.here")).as("the page is not loaded anew").isTrue();

        choose("fold");
        assertThat(mine).isVisible();
        assertThat(below("네트워크")).isHidden();
        page.locator("#all-boards > summary").click();
        assertThat(below("네트워크")).isVisible();
        screenshot("my-boards-fold");

        choose("row");
        assertThat(mine).hasCount(0);
        assertThat(below("네트워크")).isVisible();
        assertThat(page.locator("#my-boards-row > a:not(.my-boards-edit)")).hasText(new String[]{"가상화", "하드웨어"});
        assertThat(page.locator("#my-boards-row [aria-current]")).hasText("하드웨어");
        screenshot("my-boards-row");

        page.locator("#my-boards-row").getByLabel("내 게시판").click();
        assertThat(page.locator(".my-tabs > a[aria-current=page]")).hasText("내 게시판");
    }

    /** Its row of names is short, its menu whole, and there is no shape to choose. */
    @Test
    void aPhoneShowsThemInTheRowOfNames() {
        open(360, "browser-mine-phone");
        pick("가상화");
        page.navigate("/");
        var row = page.locator("#board-strip");
        assertThat(row).containsText("가상화");
        assertThat(row).not().containsText("하드웨어");
        openPhoneMenu();
        assertThat(below("하드웨어")).isVisible();
        assertThat(page.locator("#my-boards, #all-boards").filter(new Locator.FilterOptions().setVisible(true))).hasCount(0);

        page.navigate(TAB);
        assertThat(page.locator("button[aria-label='가상화 빼기']")).isVisible();
        assertThat(page.locator("#my-shape-top")).isHidden();
        assertThat(page.locator("button[aria-label='가상화 빼기']").boundingBox().height).as("a finger's size").isGreaterThanOrEqualTo(44);
        expectNoSidewaysScroll("my boards on my page");
        screenshot("my-boards-phone-tab");
        page.locator(".my-order-name").click();
        page.waitForURL("**/boards/" + code("가상화"));
        page.navigate(TAB);
        page.locator("button[aria-label='가상화 빼기']").click();
        assertThat(page.locator(".my-order-name")).hasCount(0);
        assertThat(page.locator(".my-order-none")).isVisible();
    }
}
