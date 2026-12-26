package com.javaboard.controller.board;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleSummaryRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The ids-first query of deep list pages (BoardListPages) gives the same posts in the same order as the plain one. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardListIndexTest extends BoardWebTest {

    @Autowired
    private ArticleSummaryRepository summaries;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("bli-writer", "목록글쓴이"));
        board = board(openGroup("bli_group", "목록 그룹"), "bli_free", "목록 자유", true);
    }

    @Test
    void theIdsComeInListOrderWithNoticesInTheirPlace() throws Exception {
        var writer = member("bli-writer");
        long first = write(writer, board, "첫 글", "본문");
        write(writer, board, "둘째 글", "본문");
        reply(writer, board, first, "첫 글의 답글");
        long notice = write(writer, board, "공지", "본문");
        jdbcTemplate.update("UPDATE articles SET is_notice = TRUE WHERE id = ?", notice);
        write(writer, board, "공지 다음 글", "본문");
        assertThat(summaries.findPlainListIds(board, PageRequest.of(0, 10))).hasSize(5).element(1).isEqualTo(notice);
        for (int size : new int[]{2, 10}) {
            for (int index = 0; index < 2; index++) {
                var plain = summaries.findByBoard(board, PageRequest.of(index, size, Sort.by("threadNo", "replyPath")))
                        .stream().map(ArticleSummary::getId).toList();
                assertThat(summaries.findPlainListIds(board, PageRequest.of(index, size))).as(size + "/" + index)
                        .isEqualTo(plain);
            }
        }
    }
}
