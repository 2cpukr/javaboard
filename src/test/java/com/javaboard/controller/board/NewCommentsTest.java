package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.comment.CommentOrder;
import com.javaboard.service.board.comment.CommentPageSize;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a post's page gives the browser to tell its reader's new comments by (site-ui/read-posts.js), and "새 댓글 3" on to
 * the first of them ({@code ?after=}) and from one to the next ({@code &from=}) on whichever comment page it is. Usernames
 * start with "nwc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NewCommentsTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    private Board board;
    private Board members;

    @BeforeAll
    void seed() {
        members(Map.of("nwc-writer", "새댓글쓴이", "nwc-reader", "새댓글독자"));
        board = board(openGroup("nwc_group", "새 댓글 그룹"), "nwc_board", "새 댓글 게시판", true);
        var closed = groupRepository.save(new BoardGroup("nwc_members", "새 댓글 회원 그룹", 0, true));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE, AclPermission.COMMENT}) {
            allow("BOARD_GROUP", closed.getId(), permission, AclSubjectType.LEVEL, "2");
        }
        members = board(closed, "nwc_members", "새 댓글 회원 전용", true);
    }

    @AfterEach
    void restoreSettings() {
        siteSettings().restore();
    }

    private long comment(HttpClient client, String post, String content, Long parent) throws Exception {
        var fields = new LinkedHashMap<String, String>();
        fields.put("content", content);
        if (parent != null) {
            fields.put("parentId", String.valueOf(parent));
        }
        var matcher = COMMENT_ID.matcher(location(submitForm(client, post, post + "/comments", fields)));
        assertThat(matcher.find()).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    @Test
    void theFirstNewCommentIsTheFirstAsThePagesOrderThem() throws Exception {
        var writer = member("nwc-writer");
        var reader = member("nwc-reader");
        var post = "/boards/nwc_board/" + write(writer, board, "댓글이 이어지는 글", "본문");
        long first = comment(writer, post, "첫 번째 댓글", null);
        long second = comment(writer, post, "두 번째 댓글", null);
        assertThat(location(get(reader, post + "?after=" + second))).as("nothing new").isEqualTo(post + "#comments");

        long own = comment(reader, post, "읽는 사람의 댓글", null);
        assertThat(location(get(reader, post + "?after=" + second))).as("one's own is not new").isEqualTo(post + "#comments");
        assertThat(location(get(browser(), post + "?after=" + second))).as("to anyone else it is").isEqualTo(post + "?c=" + own);

        long third = comment(writer, post, "세 번째 댓글", null);
        long reply = comment(writer, post, "첫 댓글에 달린 답글", first);
        assertThat(location(get(reader, post + "?after=" + second))).as("the reply stands above the third comment")
                .isEqualTo(post + "?c=" + reply);
        assertThat(location(get(reader, post + "?after=" + second + "&from=" + reply))).as("on from there")
                .isEqualTo(post + "?c=" + third);
        assertThat(location(get(reader, post + "?after=" + second + "&from=" + third))).as("none after the last")
                .isEqualTo(post + "#comments");
        assertThat(location(get(reader, post + "?after=" + second + "&from=999999999"))).as("from one that is gone")
                .isEqualTo(post + "?c=" + reply);
        siteSettings().set(CommentOrder.KEY, "newest");
        assertThat(location(get(reader, post + "?after=" + second))).as("the newest comments first")
                .isEqualTo(post + "?c=" + third);
        assertThat(location(get(reader, post + "?after=" + second + "&from=" + third))).isEqualTo(post + "?c=" + reply);
        assertThat(location(get(reader, post + "?after=" + second + "&from=" + reply))).isEqualTo(post + "#comments");
        submitForm(writer, post, post + "/comments/" + third + "/delete", Map.of());
        assertThat(location(get(reader, post + "?after=" + second))).as("a deleted one is not new").isEqualTo(post + "?c=" + reply);
    }

    @Test
    void thePageSaysHowManyCommentsThereAreAndTheLast() throws Exception {
        var writer = member("nwc-writer");
        long id = write(writer, board, "댓글을 세는 글", "본문");
        var post = "/boards/nwc_board/" + id;
        assertThat(page(browser(), post)).contains("data-post=\"" + id + "\" data-count=\"0\" data-last=\"0\"", "hidden data-new-comments");

        long first = comment(writer, post, "하나뿐인 댓글", null);
        long last = first;
        for (int i = 0; i < 5; i++) {
            last = comment(writer, post, "이어지는 댓글 " + i, null);
        }
        var shown = "data-post=\"" + id + "\" data-count=\"6\" data-last=\"" + last + "\"";
        assertThat(page(member("nwc-reader"), post)).contains(shown).doesNotContain("data-known");
        assertThat(page(writer, post)).as("one's own are known").contains("data-known=\"true\"");
        siteSettings().set(CommentPageSize.KEY, 5);
        assertThat(page(member("nwc-reader"), post)).as("on a page that does not hold it, too")
                .contains(shown, "id=\"comment-" + first + "\"").doesNotContain("id=\"comment-" + last + "\"");
    }

    @Test
    void onlyThoseWhoMayReadThePostAreTold() throws Exception {
        var writer = member("nwc-writer");
        var post = "/boards/nwc_members/" + write(writer, members, "회원만 보는 글", "본문");
        long comment = comment(writer, post, "회원만 보는 댓글", null);
        assertThat(location(get(member("nwc-reader"), post + "?after=0"))).isEqualTo(post + "?c=" + comment);
        assertThat(get(browser(), post + "?after=0").statusCode()).isEqualTo(403);
        assertThat(get(browser(), "/boards/nwc_board/999999999?after=0").statusCode()).isEqualTo(404);
        assertThat(get(browser(), "/boards/nwc_board/999999999?after=x").statusCode()).isEqualTo(404);
        // Another post's comment is no place on this one.
        var other = "/boards/nwc_board/" + write(writer, board, "다른 게시판 글", "본문");
        long there = comment(writer, other, "다른 게시판의 댓글", null);
        assertThat(location(get(browser(), other + "?after=0&from=" + comment))).isEqualTo(other + "?c=" + there);
    }
}
