package com.javaboard.controller.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 마이페이지 ({@code /my}) with its boxes of the newest, and 내 글·내 댓글 ({@code /my/articles}, {@code /my/comments}): only
 * the member's own, newest first, tabs per board, deleted comments and boards that are no longer open left out, members
 * only. Usernames start with "myact-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MyBoardActivityTest extends BoardWebTest {

    private Board first;
    private Board second;
    private Board closed;
    private long older;
    private long newer;
    private long onSecond;
    private long onClosed;
    private long othersPost;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("myact-writer", "내활동쓴이", "myact-other", "내활동남", "myact-new", "내활동새이"));
        var group = openGroup("myact_group", "내 활동 그룹");
        first = board(group, "myact_first", "첫 게시판", true);
        second = board(group, "myact_second", "둘째 게시판", true);
        closed = board(group, "myact_closed", "닫힐 게시판", true);
        var writer = member("myact-writer");
        var other = member("myact-other");
        older = write(writer, first, "먼저 쓴 글", "내용");
        newer = write(writer, first, "나중에 쓴 글", "내용");
        onSecond = write(writer, second, "둘째 게시판 글", "내용");
        onClosed = write(writer, closed, "닫힐 게시판 글", "내용");
        othersPost = write(other, first, "남이 쓴 글", "내용");

        comment(writer, "myact_first", othersPost, "남의 글에 단 댓글");
        comment(writer, "myact_second", onSecond, "지울 댓글");
        comment(other, "myact_first", older, "남이 단 댓글");
        comment(writer, "myact_closed", onClosed, "닫힐 게시판 댓글");
        var path = "/boards/myact_second/" + onSecond;
        submitForm(writer, path, path + "/comments/" + commentId("지울 댓글") + "/delete", Map.of());
        jdbcTemplate.update("UPDATE boards SET is_active = false WHERE id = ?", closed.getId());
    }

    private void comment(HttpClient client, String code, long post, String content) throws Exception {
        var path = "/boards/" + code + "/" + post;
        submitForm(client, path, path + "/comments", Map.of("content", content));
    }

    private long commentId(String content) {
        return jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE content = ?", Long.class, content);
    }

    @Test
    void theFirstPageHasTheNewestOfEachListAndTheAccountInFourBoxes() throws Exception {
        var writer = member("myact-writer");
        var home = page(writer, "/my");
        assertThat(home).satisfies(inOrder("id=\"my-articles\"", "id=\"my-comments\"", "id=\"my-scraps\"", "id=\"my-info\""))
                .as("the menu always shows the same names").doesNotContain("더보기");
        assertThat(box(home, "articles")).contains("href=\"/my/articles\"")
                .satisfies(inOrder("둘째 게시판 글", "나중에 쓴 글", "먼저 쓴 글"))
                .doesNotContain("남이 쓴 글", "닫힐 게시판 글", "쓴 글이 없습니다.");
        assertThat(box(home, "comments")).contains("/boards/myact_first/" + othersPost + "?c=" + commentId("남의 글에 단 댓글") + "\"",
                "href=\"/my/comments\"", "남의 글에 단 댓글").doesNotContain("지울 댓글", "남이 단 댓글", "닫힐 게시판 댓글");
        assertThat(box(home, "scraps")).contains("href=\"/my/scraps\"", "스크랩한 글이 없습니다.");
        assertThat(box(home, "info")).contains("내활동쓴이", "id=\"my-account-link\" href=\"/my/profile\"",
                "id=\"my-joined\"", "id=\"my-sign-ins-link\"").doesNotContain("edit=email", "edit=password");

        var fresh = page(member("myact-new"), "/my");
        assertThat(box(fresh, "articles")).contains("href=\"/my/articles\"", "쓴 글이 없습니다.");
        assertThat(box(fresh, "comments")).contains("href=\"/my/comments\"", "쓴 댓글이 없습니다.");
        assertThat(location(get(browser(), "/my"))).isEqualTo("/login?next=/my");
    }

    /** One of the four boxes of 마이페이지. */
    private static String box(String page, String kind) {
        var box = page.substring(page.indexOf("id=\"my-" + kind + "\""));
        return box.substring(0, box.indexOf("</section>"));
    }

    @Test
    void theMemberSeesTheirOwnPostsNewestFirstWithTabsPerBoard() throws Exception {
        var writer = member("myact-writer");
        var all = page(writer, "/my/articles");
        assertThat(all).contains(">3건<")
                .satisfies(inOrder("/boards/myact_second/" + onSecond + "\"", "/boards/myact_first/" + newer + "\"",
                        "/boards/myact_first/" + older + "\""))
                .satisfies(inOrder("search-tab", "첫 게시판", "2", "search-tab", "둘째 게시판", "1"))
                .doesNotContain("/boards/myact_first/" + othersPost + "\"", "/boards/myact_closed/" + onClosed + "\"", "닫힐 게시판");

        var onFirst = page(writer, "/my/articles?board=" + first.getId());
        assertThat(onFirst).contains("/boards/myact_first/" + newer + "\"", "/boards/myact_first/" + older + "\"")
                .doesNotContain("/boards/myact_second/" + onSecond + "\"");
        assertThat(page(writer, "/my/articles?board=" + closed.getId())).as("a board that is not open shows all")
                .contains(">3건<", "/boards/myact_second/" + onSecond + "\"");
        assertThat(page(member("myact-other"), "/my/articles")).contains(">1건<", "/boards/myact_first/" + othersPost + "\"")
                .doesNotContain("/boards/myact_first/" + older + "\"");
    }

    @Test
    void theMemberSeesTheirOwnCommentsLinkedOnTheirPosts() throws Exception {
        var mine = page(member("myact-writer"), "/my/comments");
        assertThat(mine).contains(">1건<", "/boards/myact_first/" + othersPost + "?c=" + commentId("남의 글에 단 댓글") + "\"",
                        "남이 쓴 글")
                .satisfies(inOrder("activity-comment", "남이 쓴 글", "첫 게시판</span>", "남의 글에 단 댓글</span>"))
                .doesNotContain("지울 댓글", "남이 단 댓글", "닫힐 게시판 댓글");
        assertThat(page(member("myact-other"), "/my/comments")).contains(">1건<", "남이 단 댓글");
    }

    @Test
    void theListsAreForMembersAndLinkedFromTheMyPage() throws Exception {
        assertThat(location(get(browser(), "/my/articles"))).startsWith("/login");
        assertThat(location(get(browser(), "/my/comments"))).startsWith("/login");
        assertThat(page(member("myact-writer"), "/my/profile")).contains("id=\"my-home-link\"", "id=\"my-articles-link\"",
                "id=\"my-comments-link\"", "id=\"my-scraps-link\"", "id=\"my-info-link\"");
        assertThat(page(member("myact-other"), "/my/comments?board=" + second.getId() + "&page=9")).contains(">1건<");
    }
}
