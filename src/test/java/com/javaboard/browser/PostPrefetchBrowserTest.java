package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chrome reads the rules file the pages name (allowed by the page policy), fetches a post while the pointer rests on its
 * link, opens it from that, and the shown page counts its view; a post only pointed at counts nothing.
 */
@BrowserTest
class PostPrefetchBrowserTest extends BrowserTestSupport {

    /** Views of a "HeadlessChrome" are not counted, so the test reads as a person's browser. */
    private static final String READER = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/140.0.0.0 Safari/537.36";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    private long clicked;
    private long passedOver;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            var writer = new User("browser-prefetch", null);
            entityManager.persist(writer);
            entityManager.persist(new UserProfile(writer, "미리받기"));
            var group = new BoardGroup("brw_pre_group", "미리 받기 그룹", 0, true);
            entityManager.persist(group);
            var board = new Board(group, "brw_pre", new BoardSettings("미리 받기", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true));
            entityManager.persist(board);
            for (var permission : new AclPermission[] {AclPermission.LIST, AclPermission.READ}) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                        AclSubjectType.LEVEL, "1"));
            }
            clicked = post(board, writer, "누를 글");
            passedOver = post(board, writer, "지나칠 글");
        });
    }

    private long post(Board board, User writer, String title) {
        var article = Article.post(board, writer, title, "본문", false);
        entityManager.persist(article);
        return article.getId();
    }

    @Test
    void aPostUnderThePointerIsFetchedAheadAndCountsOnlyWhenShown() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900).setUserAgent(READER));
        page.navigate("/boards/brw_pre");
        pointAt(passedOver);
        pointAt(clicked);
        assertThat(views(passedOver) + views(clicked)).isZero();

        var report = page.waitForRequest(request -> request.url().endsWith("/boards/brw_pre/" + clicked + "/seen"),
                () -> link(clicked).click());
        assertThat(report.method()).isEqualTo("POST");
        assertThat(report.response().status()).isEqualTo(204);
        assertThat(page.evaluate("performance.getEntriesByType('navigation')[0].deliveryType")).isEqualTo("navigational-prefetch");
        assertThat(views(clicked)).isEqualTo(1);
        assertThat(views(passedOver)).isZero();
    }

    /** Rests the pointer on the link longer than Chrome waits (200 ms); a click then uses the fetch, done or under way. */
    private void pointAt(long id) {
        link(id).hover();
        page.waitForTimeout(600);
    }

    private Locator link(long id) {
        return page.locator("main a[href^='/boards/brw_pre/" + id + "']").first();
    }

    private int views(long id) {
        return jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, id);
    }
}
