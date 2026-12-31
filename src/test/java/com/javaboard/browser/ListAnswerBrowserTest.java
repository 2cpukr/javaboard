package com.javaboard.browser;

import com.javaboard.domain.answer.AnswerBoard;
import com.javaboard.domain.answer.ListAnswers;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.answer.AnswerBoardRepository;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.market.MarketBoardSkin;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Route;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** "AI 답 보기" over a searched market in headless Chromium: it says that it reads, that it failed, and then what it found. */
@BrowserTest
class ListAnswerBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Answer!pass1";
    private static final String SEARCH = "/boards/blan_market?q=%EA%B7%B8%EB%9E%98%ED%94%BD%EC%B9%B4%EB%93%9C";

    @MockitoBean
    private AiChat ai;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private AnswerBoardRepository answerBoards;

    @Autowired
    private EntityManager entityManager;

    @BeforeAll
    void seed() {
        var seller = members().member("browser-answer-seller", null, "화면답판매자");
        members().member("browser-answer-reader", PASSWORD, "화면답구경꾼");
        var board = transactionTemplate.execute(status -> {
            var group = new BoardGroup("blan_group", "화면 답 그룹", 0, true);
            entityManager.persist(group);
            for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission, AclSubjectType.LEVEL, "1"));
            }
            var made = new Board(group, "blan_market", new BoardSettings("화면 답 장터", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true));
            entityManager.persist(made);
            for (var title : List.of("그래픽카드 <b>팝니다</b>", "그래픽카드 두 장을 상자와 설명서까지 모두 갖추어 한꺼번에 내놓습니다 직거래만")) {
                var article = Article.post(made, seller, title, "삼십만원입니다.", false);
                entityManager.persist(article);
                article.startThread();
            }
            return made.getId();
        });
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", MarketBoardSkin.ID, board);
        answerBoards.save(new AnswerBoard(board, ListAnswers.MEMBERS));
    }

    @BeforeEach
    void answers() {
        // Another text each time: an answer to the same posts is kept for a while.
        jdbcTemplate.update("UPDATE articles SET content = content || '.' WHERE title LIKE '그래픽카드 두 장%'");
        jdbcTemplate.update("DELETE FROM answer_uses");
        when(ai.configured(any())).thenReturn(true);
        when(ai.ask(any(), any(), anyString(), anyInt())).thenReturn(JsonMapper.builder().build().readTree("""
                {"sentences":[{"text":"파는 글은 두 개이고 값은 모두 <i>삼십만원</i>입니다.","posts":[1,2]},
                {"text":"두 장을 함께 파는 글은 직거래만 받는다고 적었습니다.","posts":[1]}]}"""));
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void thePostsFoundAreReadAndNamed(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 900));
        signInAs("browser-answer-reader", PASSWORD);
        page.navigate(SEARCH);
        var held = new ArrayList<Route>();
        page.route("**/answer?*", held::add);
        var button = page.locator(".list-answer-button");
        assertThat(page.locator(".list-answer")).containsText("오늘 5번 남음");
        var about = page.locator("#answer-about");
        if (width < 640) {
            assertThat(about).isHidden();
            page.locator("[aria-controls=answer-about]").click();
            assertThat(about).isVisible();
            screenshot("list-answer-note-" + width);
            page.keyboard().press("Escape");
        } else {
            assertThat(about).isVisible();
        }
        screenshot("list-answer-before-" + width);

        button.click();
        var wait = page.locator("[data-answer-wait]");
        assertThat(wait).hasText("찾은 글을 읽고 있습니다…");
        button.click();
        expectBrokenRequest();
        held.getFirst().abort();
        assertThat(wait).hasText("지금은 답을 만들지 못했습니다. 잠시 뒤 다시 눌러 주세요.");
        assertThat(held).as("a second press waits").hasSize(1);

        button.click();
        page.waitForCondition(() -> held.size() == 2);
        held.getLast().resume();
        assertThat(page.locator(".list-answer-text > p")).hasCount(2);
        assertThat(button).isHidden();
        assertThat(page.locator(".list-answer-text")).containsText("<i>삼십만원</i>");
        assertThat(page.locator(".list-answer-sources a")).hasCount(2);
        assertThat(page.locator(".list-answer-sources")).containsText("그래픽카드 <b>팝니다</b>");
        assertThat(page.locator(".list-answer")).containsText("오늘 4번 남음");
        assertThat(style(page.locator(".list-answer-text"), "fontSize")).isEqualTo("14px");
        expectNoSidewaysScroll("an answer, " + width);
        screenshot("list-answer-" + width);
        page.locator(".list-answer-sources a").first().click();
        page.waitForURL("**/boards/blan_market/*");
    }
}
