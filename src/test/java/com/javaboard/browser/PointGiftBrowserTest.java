package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * 포인트 선물하기 in headless Chromium on a phone (390px) and a desktop screen: a member opens another member's name
 * menu on a post, picks 포인트 선물하기, sees what leaves their points as they type (gift, fee and a message's cost),
 * sends it with a message and lands on 내 포인트 with the gift in the history. Screenshots go to
 * build/browser-screenshots. Opt-in, like every {@link BrowserTestSupport} test.
 */
@BrowserTest
class PointGiftBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!gift";

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private PointLedger ledger;

    @Autowired
    private TransactionTemplate transactions;

    @BeforeAll
    void seed() throws Exception {
        members().members(PASSWORD, Map.of("brg-give-mobile", "선물하는회원", "brg-give-desktop", "넉넉한회원",
                "brg-take", "글쓴회원"));
        siteSettings().set("point.enabled", "true");
        siteSettings().set("point.gift_enabled", "true");
        siteSettings().set("point.message_send", "-5");
        siteSettings().set("point.login", "0");
        var group = groupRepository.save(new BoardGroup("bpg_group", "선물 그룹", 0, true));
        var board = boardRepository.save(new Board(group, "bpg_free", new BoardSettings("자유게시판", null, 15,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(true, true, true), true)));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission,
                    AclSubjectType.LEVEL, "1"));
        }
        aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), AclPermission.WRITE,
                AclSubjectType.LEVEL, "2"));
        var writer = browser();
        loginMember(writer, "brg-take", PASSWORD);
        var path = "/boards/bpg_free/write";
        submitForm(writer, path, path, Map.of("title", "그래픽카드 수냉 개조 후기", "content", "사진과 함께 정리했습니다."));
        for (var giver : new String[]{"brg-give-mobile", "brg-give-desktop"}) {
            transactions.executeWithoutResult(status -> ledger.apply(new PointChange(members().id(giver),
                    PointEntryType.ADJUST, 32_450, PointReason.ADMIN_GRANT, "browser", null, "이벤트 당첨", false, false)));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberGivesPointsFromANamesMenuWithAMessage(String screen) {
        boolean mobile = screen.equals("mobile");
        openPage(mobile
                ? new Browser.NewContextOptions().setViewportSize(390, 844).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill("brg-give-" + screen);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));

        page.navigate("/my/points/gift");
        page.locator("[name=nickname]").fill("없는사람");
        page.keyboard().press("Enter");
        assertThat(page.locator("[name=nickname]")).hasAttribute("aria-invalid", "true");
        assertThat(page.locator(".name-box-status")).containsText("없는사람");

        page.navigate("/boards/bpg_free");
        page.locator("a:has-text('그래픽카드 수냉 개조 후기')").first().click();
        page.locator(".member-name:has-text('글쓴회원')").first().click();
        var gift = page.locator(".member-menu a:has-text('포인트 선물하기')");
        assertThat(gift).isVisible();
        screenshot("point-gift-" + screen + "-1-menu");

        gift.click();
        page.waitForURL("**/my/points/gift?to=*");
        assertThat(page.locator(".name-chip span")).hasText("글쓴회원");
        // What the gift costs is said on a wide screen, behind the question mark on a phone.
        var said = page.locator(".point-gift-rules ~ p");
        var ask = page.locator("[aria-controls=gift-notes]");
        if (mobile) {
            assertThat(said).isHidden();
            ask.click();
            assertThat(page.locator("#gift-notes")).containsText("수수료는 선물하는 사람이 더 냅니다.");
            ask.click();
            assertThat(page.locator("#gift-notes")).isHidden();
        } else {
            assertThat(said).isVisible();
            assertThat(ask).isHidden();
            org.assertj.core.api.Assertions.assertThat((String) page.evaluate("""
                    () => [...document.querySelectorAll('.name-box, #points, #message')].map(box => box.offsetHeight).join(' ')"""))
                    .as("the boxes are of one height").matches("(\\d+) \\1 \\1");
        }
        // Another nickname: refused beside the box, not by sending the form.
        page.locator("[data-remove]").click();
        page.locator("#nickname").fill("없는닉네임");
        screenshot("point-gift-" + screen + "-2-typing");
        page.locator("#nickname").press("Enter");
        assertThat(page.locator(".name-box-status")).hasText("없는닉네임: 포인트를 선물할 수 없는 회원입니다.");
        page.locator("#nickname").fill("글쓴회원");
        page.locator("#nickname").press("Enter");
        assertThat(page.locator("#points")).isFocused();
        assertThat(page.locator("#nickname")).hasValue("글쓴회원");
        page.locator("#points").fill("10000");
        page.locator("#message").fill("수냉 후기 잘 봤어요. 감사합니다!");
        assertThat(page.locator(".point-gift-total"))
                .hasText("받는 회원 +10,000점, 내 포인트 −11,005점 (수수료 1,000점, 쪽지 5점 포함)");
        screenshot("point-gift-" + screen + "-2-form");

        page.locator("#points").fill("30000");
        assertThat(page.locator(".point-gift-total")).containsText("모자랍니다");
        screenshot("point-gift-" + screen + "-3-short");

        page.locator("#points").fill("10000");
        page.locator(".point-gift-submit").click();
        page.waitForURL("**/my/points");
        assertThat(page.locator(".my-point-row:has-text('포인트 선물 → 글쓴회원 (수수료 1,000점)')")).isVisible();
        screenshot("point-gift-" + screen + "-4-points");
    }
}
