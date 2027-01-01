package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A post confirmed as an advertisement in a list in headless Chromium: "광고" before its title, which is struck through,
 * and why it does not open where it is pressed. Usernames start with "browser-ad-".
 */
@BrowserTest
class ConfirmedAdBrowserTest extends BrowserTestSupport {

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeAll
    void seed() {
        var writer = members().member("browser-ad-writer", null, "광고쓴이");
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("bad_group", "광고 표시 그룹", 0, true);
            entityManager.persist(group);
            for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission, AclSubjectType.LEVEL, "1"));
            }
            var board = new Board(group, "bad_list", new BoardSettings("광고 표시", null, 20, DeletedCommentDisplay.SHOW_TEXT, 0, true));
            entityManager.persist(board);
            for (var title : List.of("보통 비밀글", "재택 부업 광고")) {
                var article = Article.post(board, writer, title, "본문", false);
                entityManager.persist(article);
                article.startThread();
                article.markSecret(true);
                if (title.endsWith("광고")) {
                    entityManager.persist(BoardReport.byAi(article, "광고 의심 95점", "부업 홍보", true));
                }
            }
        });
        jdbcTemplate.update("UPDATE board_reports SET status = 'DONE' WHERE target_summary = '재택 부업 광고'");
        jdbcTemplate.update("UPDATE articles SET comment_count = 3 WHERE title = '재택 부업 광고'");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"desktop, 1280, 800", "phone, 360, 740"})
    void itIsMarkedStruckThroughAndSaysWhyItDoesNotOpen(String screen, int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        page.navigate("/boards/bad_list");
        var row = page.locator(".article-row").filter(new Locator.FilterOptions().setHasText("재택 부업 광고"));
        var title = row.locator(".post-title");
        assertThat(row.locator(".confirmed-mark")).hasText("광고");
        assertThat(title).hasCSS("text-decoration-line", "line-through");
        // The mark, the title and its line are the one faint tone, which the grey of an opened post does not darken.
        var faint = String.valueOf(page.evaluate("() => { const probe = document.body.appendChild(document.createElement('i'));"
                + " probe.className = 'text-faint'; return getComputedStyle(probe).color; }"));
        assertThat(row.locator(".confirmed-mark")).hasCSS("color", faint);
        assertThat(title).hasCSS("color", faint);
        title.evaluate("title => title.closest('a').classList.add('read-post')");
        assertThat(title).hasCSS("color", faint);
        assertThat(title).hasCSS("text-decoration-color", faint);
        assertThat(row.locator(".comment-mark")).not().hasCSS("text-decoration-line", "line-through");
        assertThat(row.locator(".secret-mark")).hasCount(0);
        // Beside each other, with a small gap on either side of the title that is not struck.
        var mark = row.locator(".confirmed-mark").boundingBox();
        var words = title.boundingBox();
        var count = row.locator(".comment-mark").boundingBox();
        assertThat(words.x - mark.x - mark.width).isBetween(2.0, 7.0);
        assertThat(count.x - words.x - words.width).isBetween(2.0, 7.0);
        screenshot("confirmed-ad-" + screen);

        title.click();
        assertThat(page.getByText("관리자가 광고로 확인한 글입니다. 글쓴이와 관리자만 볼 수 있습니다.")).isVisible();
        assertThat(page).hasURL(Pattern.compile("/boards/bad_list$"));
        assertThat(page.locator(".article-row").filter(new Locator.FilterOptions().setHasText("보통 비밀글"))
                .locator(".post-title")).not().hasCSS("text-decoration-line", "line-through");
    }
}
