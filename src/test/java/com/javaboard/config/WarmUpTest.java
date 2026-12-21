package com.javaboard.config;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.visitor.VisitorAgent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The pages opened after a start: found from the home page, and not counted as anyone's visit. Usernames start with "warm-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WarmUpTest extends BoardWebTest {

    private long post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("warm-writer", "예열쓴이"));
        Board board = board(openGroup("warm_group", "예열 그룹"), "warm_open", "예열 공개", true);
        // The newest post, so the home page's recent posts name its board among the first links.
        post = write(member("warm-writer"), board, "예열 글", "본문");
    }

    @Test
    void homeBoardsAndPostsOpenWithoutCountingAView() throws Exception {
        assertThat(page(browser(), "/boards/warm_open")).contains("/boards/warm_open/" + post);
        assertThat(WarmUp.open(URI.create("http://localhost:" + port)))
                .as("home twice, sign-in, and at least one board").isGreaterThanOrEqualTo(4);
        assertThat(jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, post)).isZero();
        assertThat(VisitorAgent.isRobot(WarmUp.USER_AGENT)).isTrue();
    }

    @Test
    void aServerThatDoesNotAnswerIsLeftAlone() throws IOException {
        int free;
        try (var socket = new ServerSocket(0)) {
            free = socket.getLocalPort();
        }
        assertThat(WarmUp.open(URI.create("http://127.0.0.1:" + free))).isZero();
    }
}
