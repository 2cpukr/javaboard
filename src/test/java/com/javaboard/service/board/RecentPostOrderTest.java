package com.javaboard.service.board;

import com.javaboard.dto.board.ArticleRow;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.board.ArticleQueryService.RecentPost;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The home page's newest posts merged from each board's kept posts keep the list's order (design review 03, C2):
 * newest first by when they were written (not the shown date), and the higher id first when two boards got a post at
 * the same instant.
 */
class RecentPostOrderTest {

    private static RecentPost post(long boardId, long id, Instant at) {
        var row = new ArticleRow(id, null, "글" + id, "글쓴이", 1, "12-20", 0, 0, false, false, 0, 0, 0, false, false,
                null, null, false, null, false);
        return new RecentPost(at, new RecentArticle(boardId, "b" + boardId, "게시판" + boardId, row));
    }

    @Test
    void newestFirstThenTheHigherId() {
        var at = Instant.parse("2026-12-20T00:00:00Z");
        var older = post(1, 9, at.minusSeconds(1));
        var sameA = post(1, 3, at);
        var sameB = post(2, 4, at);
        var newest = post(2, 1, at.plusSeconds(1));

        assertThat(List.of(older, sameA, sameB, newest).stream().sorted(RecentPost.NEWEST_FIRST).toList())
                .containsExactly(newest, sameB, sameA, older);
    }
}
