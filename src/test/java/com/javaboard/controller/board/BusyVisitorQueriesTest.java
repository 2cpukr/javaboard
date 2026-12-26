package com.javaboard.controller.board;

import com.javaboard.service.traffic.BusyTimes;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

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

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("busyv-writer", "바쁜글쓴이"));
        var group = openGroup("busyv_group", "바쁜 그룹");
        var board = board(group, "busyv_board", "바쁜 게시판", true);
        board(group, "busyv_other", "다른 게시판", true);
        list = "/boards/busyv_board";
        post = list + "/" + write(member("busyv-writer"), board, "몰리는 글", "모두가 보는 본문");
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
