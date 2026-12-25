package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import java.util.Map;
import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The board's list under a post (게시판 설정 "글 아래 목록", boards.list_under_post): shown only on boards that ask for
 * it and to those who may list the board, at the page and search the post was opened from. Usernames start with "lup-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardListUnderPostTest extends BoardWebTest {

    private Board listed;
    private Board plain;
    private Board readOnly;

    @BeforeAll
    void seed() {
        members(Map.of("lup-writer", "목록아래글쓴이"));
        var group = openGroup("lup_group", "목록 아래 그룹");
        listed = listUnderPost(board(group, "lup_listed", "목록 아래 게시판", true));
        grantDefaults("BOARD", listed.getId());
        plain = board(group, "lup_plain", "보통 게시판", true);
        grantDefaults("BOARD", plain.getId());
        // Visitors may read but not list.
        readOnly = listUnderPost(board(group, "lup_read", "읽기만 게시판", true));
        allow("BOARD", readOnly.getId(), AclPermission.READ, AclSubjectType.LEVEL, "1");
        allow("BOARD", readOnly.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
    }

    private Board listUnderPost(Board board) {
        return transactionTemplate.execute(status -> {
            var found = boardRepository.findById(board.getId()).orElseThrow();
            found.changeListUnderPost(true);
            return boardRepository.save(found);
        });
    }

    @Test
    void aPostShowsItsBoardsListUnderItWhenTheBoardAsksForIt() throws Exception {
        var writer = member("lup-writer");
        long first = write(writer, listed, "사과나무 이야기", "본문 하나");
        long second = write(writer, listed, "배나무 이야기", "본문 둘");

        var page = pageAsVisitor("Mozilla/5.0", "/boards/" + listed.getCode() + "/" + first);
        assertThat(page).contains("board-list-box", "id=\"board-list-title\"")
                .satisfies(inOrder("본문 하나", "board-list-box", "배나무 이야기", "사과나무 이야기"))
                .doesNotContain("본문 둘", "이전 글과 다음 글");

        var searched = pageAsVisitor("Mozilla/5.0", "/boards/" + listed.getCode() + "/" + second + "?field=TITLE&q="
                + java.net.URLEncoder.encode("사과나무", java.nio.charset.StandardCharsets.UTF_8));
        var box = searched.substring(searched.indexOf("board-list-box"));
        assertThat(box).contains("사과나무 이야기").doesNotContain("배나무 이야기");
        var search = "\\?field=TITLE&amp;q=[^\"]+\"";
        assertThat(searched).as("its rows and 목록 carry the search, which the list under the next post goes on with; the "
                        + "browser remembers only 최근 게시글 there")
                .containsPattern("href=\"/boards/lup_listed/" + first + search)
                .containsPattern("href=\"/boards/lup_listed" + search + "[^>]*class=\"list-button ")
                .contains("data-list-button=\"under\"");

        long other = write(writer, plain, "보통 글", "보통 본문");
        assertThat(pageAsVisitor("Mozilla/5.0", "/boards/" + plain.getCode() + "/" + other))
                .contains("이전 글과 다음 글", "data-list-button=\"true\"").doesNotContain("board-list-box");
        long hiddenList = write(writer, readOnly, "읽기만 글", "읽기만 본문");
        assertThat(pageAsVisitor("Mozilla/5.0", "/boards/" + readOnly.getCode() + "/" + hiddenList))
                .contains("읽기만 본문", "이전 글과 다음 글").doesNotContain("board-list-box");
    }
}
