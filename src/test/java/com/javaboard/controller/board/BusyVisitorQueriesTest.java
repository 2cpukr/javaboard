package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.service.board.skin.JobBoardSkin;
import com.javaboard.service.market.MarketBoardSkin;
import com.javaboard.service.qna.QnaBoardSkin;
import com.javaboard.service.traffic.BusyTimes;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * While the site is busy a visitor's page that is kept asks nothing of the database, so it shows even when no connection
 * is left; members go on reading afresh. Usernames start with "busyv-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.board.visitor-cache=true"})
class BusyVisitorQueriesTest extends BoardWebTest {

    @MockitoSpyBean
    private BusyTimes times;

    private String list;
    private String post;
    private String picture;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("busyv-writer", "바쁜글쓴이"));
        var group = openGroup("busyv_group", "바쁜 그룹");
        var board = board(group, "busyv_board", "바쁜 게시판", true);
        board(group, "busyv_other", "다른 게시판", true);
        list = "/boards/busyv_board";
        post = list + "/" + write(member("busyv-writer"), board, "몰리는 글", "모두가 보는 본문");
        var writer = member("busyv-writer");
        mark(writer, skin(group, MarketBoardSkin.ID), "extra_1 = 'HOLD'");
        mark(writer, skin(group, JobBoardSkin.ID), "extra_1 = 'CLOSED'");
        mark(writer, skin(group, QnaBoardSkin.ID), "extra_num_2 = 1");
        var gallery = skin(group, "gallery");
        jdbcTemplate.update("UPDATE boards SET content_editor = 'RICH', editor_image_max_kb = 100 WHERE id = ?", gallery.getId());
        long image = editorImage(writer, gallery, png(4, 3));
        submitForm(writer, "/boards/busyv_gallery/write", "/boards/busyv_gallery/write", pictureFields("사진 글", image));
        picture = "/boards/busyv_gallery/images/" + image;
    }

    private Board skin(BoardGroup group, String skin) {
        var board = board(group, "busyv_" + skin, "바쁜 " + skin, true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", skin, board.getId());
        return board;
    }

    private void mark(HttpClient writer, Board board, String state) throws Exception {
        var path = "/boards/" + board.getCode() + "/write";
        var fields = fields("표시가 붙는 글", "본문", false);
        fields.put("extras[deadline]", LocalDate.now(ZoneOffset.UTC).plusDays(9).toString());
        jdbcTemplate.update("UPDATE articles SET " + state + " WHERE id = ?", postId(submitForm(writer, path, path, fields)));
    }

    @ParameterizedTest
    @CsvSource({"market, 보류", "jobs, 마감", "qna, 채택됨"})
    void aKeptListHasItsMarks(String skin, String mark) throws Exception {
        when(times.busy()).thenReturn(true);
        assertKept("/boards/busyv_" + skin, mark);
    }

    @Test
    void aKeptGalleryHasItsPictures() throws Exception {
        when(times.busy()).thenReturn(true);
        assertKept("/boards/busyv_gallery", picture);
    }

    private void assertKept(String path, String shown) throws Exception {
        page(browser(), path);
        assertThat(SqlLog.during(() -> assertThat(page(browser(), path)).contains(shown)))
                .filteredOn(sql -> sql.contains(" from article") || sql.contains(" from editor_images")).isEmpty();
    }

    @Test
    void aMemberSeesAMarkChangeAtOnceWithoutReadingThePostsAgain() throws Exception {
        var list = "/boards/busyv_market";
        var writer = member("busyv-writer");
        assertThat(page(writer, list)).contains("보류");
        jdbcTemplate.update("UPDATE articles SET extra_1 = 'SOLD' WHERE title = '표시가 붙는 글' AND extra_1 = 'HOLD'");
        try {
            assertThat(SqlLog.during(() -> assertThat(page(writer, list)).contains("완료").doesNotContain("보류")))
                    .filteredOn(sql -> sql.contains(" from articles ")).isNotEmpty()
                    .noneMatch(sql -> sql.contains("id in ("));
        } finally {
            jdbcTemplate.update("UPDATE articles SET extra_1 = 'HOLD' WHERE title = '표시가 붙는 글' AND extra_1 = 'SOLD'");
        }
    }

    @Test
    void aKeptPostAndListAskNothingOfTheDatabase() throws Exception {
        when(times.busy()).thenReturn(true);
        page(browser(), post);
        page(browser(), list);
        var statements = SqlLog.during(() -> {
            assertThat(page(browser(), post)).contains("모두가 보는 본문");
            assertThat(page(browser(), list)).contains("몰리는 글");
        });
        assertThat(statements).filteredOn(sql -> sql.contains("article")).isEmpty();
    }

    @Test
    void aKeptPostIsNotShownUnderAnotherBoard() throws Exception {
        when(times.busy()).thenReturn(true);
        page(browser(), post);
        assertThat(get(browser(), post.replace("busyv_board", "busyv_other")).statusCode()).isEqualTo(404);
    }

    @Test
    void aMembersPageIsReadAfresh() throws Exception {
        when(times.busy()).thenReturn(true);
        var writer = member("busyv-writer");
        page(writer, post);
        assertThat(SqlLog.during(() -> page(writer, post))).anyMatch(sql -> sql.contains(" from articles "));
    }
}
