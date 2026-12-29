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
import com.javaboard.service.minigame.commentbot.CommentBotSettings;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Pressing the comment bot's name in headless Chromium on a phone (390px) and a desktop screen, as a visitor: a small box
 * says how the bot works, inside the screen, and closes on Escape and on a press elsewhere. Screenshots go to
 * build/browser-screenshots.
 */
@BrowserTest
class CommentBotBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!cbot";

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @BeforeAll
    void seed() throws Exception {
        members().members(PASSWORD, Map.of("brc-writer", "수냉장인"));
        siteSettings().set("point.enabled", "true");
        siteSettings().set("point.login", "0");
        siteSettings().set(CommentBotSettings.PERCENT_KEY, "100");
        siteSettings().set(CommentBotSettings.BOARDS_KEY, "brc_free");
        siteSettings().set(CommentBotSettings.ENABLED_KEY, "true");
        var group = groupRepository.save(new BoardGroup("brc_group", "봇 그룹", 0, true));
        var board = boardRepository.save(new Board(group, "brc_free", new BoardSettings("자유게시판", null, 15,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(true, true, true), true)));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission,
                    AclSubjectType.LEVEL, "1"));
        }
        for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.COMMENT}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission,
                    AclSubjectType.LEVEL, "2"));
        }
        var writer = browser();
        loginMember(writer, "brc-writer", PASSWORD);
        var path = "/boards/brc_free/write";
        submitForm(writer, path, path, Map.of("title", "그래픽카드 수냉 개조 후기", "content", "사진과 함께 정리했습니다."));
    }

    @AfterAll
    void off() {
        siteSettings().set(CommentBotSettings.ENABLED_KEY, "false");
        siteSettings().set(CommentBotSettings.PERCENT_KEY, "10");
        siteSettings().set(CommentBotSettings.BOARDS_KEY, "");
        siteSettings().set("point.enabled", "false");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void theBotsNameTellsHowItWorks(String screen) {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(390, 844).setIsMobile(true).setHasTouch(true).setDeviceScaleFactor(2)
                : new Browser.NewContextOptions().setViewportSize(1280, 800).setDeviceScaleFactor(2));
        page.navigate("/boards/brc_free");
        page.locator("a:has-text('그래픽카드 수냉 개조 후기')").first().click();
        var name = page.locator(".comment-author .member-name:has-text('댓글봇')");
        name.click();
        var box = page.locator(".member-menu");
        assertThat(box).isVisible();
        assertThat(box).containsText("100% 확률로 축하 댓글을 달고 10점~100점 중 무작위로 드립니다.");
        screenshot("comment-bot-" + screen);
        assertThat(box).isInViewport(new com.microsoft.playwright.assertions.LocatorAssertions.IsInViewportOptions().setRatio(1));
        page.keyboard().press("Escape");
        assertThat(box).hasCount(0);
        assertThat(name).isFocused();
        name.click();
        page.locator("#comments-title").click();
        assertThat(box).hasCount(0);
    }
}
