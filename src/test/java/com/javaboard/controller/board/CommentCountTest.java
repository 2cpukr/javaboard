package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The comment count kept on each post (V57): writing a comment adds 1, deleting one takes 1 away (also when it stays as
 * "삭제된 댓글입니다." for its replies), and a copied post counts its copied comments and the copy note. Usernames start
 * with "ccount-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CommentCountTest extends BoardWebTest {

    private Board board;
    private Board target;

    @BeforeAll
    void seed() {
        members(Map.of("ccount-writer", "댓글수쓴이", "ccount-other", "댓글수남"));
        var group = openGroup("ccount_group", "댓글 수 그룹");
        board = board(group, "ccount_board", "댓글 수 게시판", true);
        target = board(group, "ccount_target", "댓글 수 옮길 곳", true);
    }

    @Test
    void writingAndDeletingCommentsKeepsTheCount() throws Exception {
        var writer = member("ccount-writer");
        var other = member("ccount-other");
        long post = write(writer, board, "댓글 셀 글", "본문");
        var path = "/boards/ccount_board/" + post;
        submitForm(other, path, path + "/comments", Map.of("content", "댓글수 첫 댓글"));
        submitForm(other, path, path + "/comments", Map.of("content", "댓글수 둘째 댓글"));
        long first = commentId("댓글수 첫 댓글");
        submitForm(writer, path, path + "/comments", Map.of("content", "댓글수 첫 댓글의 답글", "parentId", String.valueOf(first)));
        assertThat(count(post)).isEqualTo(3);

        submitForm(other, path, path + "/comments/" + first + "/delete", Map.of());
        assertThat(count(post)).as("kept for its reply but not counted").isEqualTo(2);
        submitForm(writer, path, path + "/comments/" + commentId("댓글수 첫 댓글의 답글") + "/delete", Map.of());
        assertThat(count(post)).as("the reply goes, and its deleted parent with it").isEqualTo(1);
        assertThat(page(writer, "/boards/ccount_board")).contains("댓글 셀 글");
        assertThat(count(post)).isEqualTo(liveComments(post));
    }

    @Test
    void aCopiedPostCountsItsCopiedComments() throws Exception {
        var writer = member("ccount-writer");
        long post = write(writer, board, "복사할 글", "본문");
        var path = "/boards/ccount_board/" + post;
        submitForm(writer, path, path + "/comments", Map.of("content", "복사될 댓글"));
        var manage = com.javaboard.dto.board.BoardPermissions.of(java.util.EnumSet.allOf(com.javaboard.domain.security.AclPermission.class));
        long copy = copies.copy(board, post, target, writerId(), manage, manage, false);
        assertThat(count(copy)).isEqualTo(liveComments(copy)).isPositive();
        assertThat(count(post)).isEqualTo(1);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.javaboard.service.board.ArticleCopyService copies;

    private Long writerId() {
        return Long.valueOf(userId("ccount-writer"));
    }

    private long commentId(String content) {
        return jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE content = ?", Long.class, content);
    }

    private int count(long post) {
        return jdbcTemplate.queryForObject("SELECT comment_count FROM articles WHERE id = ?", Integer.class, post);
    }

    private int liveComments(long post) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ? AND is_deleted = false",
                Integer.class, post);
    }
}
