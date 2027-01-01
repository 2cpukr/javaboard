package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The page of a post that is gone ({@code board/deleted}) against a number no post ever had ({@code board/message}). */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DeletedPostTest extends BoardWebTest {

    private static final String DELETED = "없는 글입니다";
    private static final String NOT_FOUND = "글을 찾을 수 없습니다.";

    private Board open;
    private Board other;
    private Board members;

    @BeforeAll
    void seed() {
        members(Map.of("gone-writer", "지운이"));
        var group = openGroup("gone_open", "지운 글 그룹");
        open = board(group, "gone_free", "지운 글 자유", true);
        other = board(group, "gone_other", "지운 글 다른 곳", true);
        var closed = groupRepository.save(new BoardGroup("gone_members", "지운 글 회원 그룹", 0, true));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE}) {
            allow("BOARD_GROUP", closed.getId(), permission, AclSubjectType.LEVEL, "2");
        }
        members = board(closed, "gone_members", "지운 글 회원 전용", true);
    }

    @Test
    void aDeletedPostSaysSoAndLeadsToItsBoardAndANumberNeverGivenDoesNot() throws Exception {
        long id = deletedPost(open);
        // Nothing newer was written: the last post's own number is remembered too.
        var gone = get(browser(), path(open, id));
        assertThat(gone.statusCode()).isEqualTo(404);
        assertThat(gone.body()).contains(DELETED, "<title>" + DELETED, "aria-label=\"404 오류\"", "href=\"/boards/gone_free\"", "목록으로",
                "홈으로").doesNotContain(NOT_FOUND, "지울 글");

        for (var number : new String[]{String.valueOf(Long.MAX_VALUE), "0", "-1", "abc"}) {
            var never = get(browser(), "/boards/gone_free/" + number);
            assertThat(never.statusCode()).as(number).isEqualTo(404);
            assertThat(never.body()).as(number).contains(NOT_FOUND).doesNotContain(DELETED);
        }
        var noBoard = get(browser(), "/boards/gone_nowhere/" + id);
        assertThat(noBoard.statusCode()).isEqualTo(404);
        assertThat(noBoard.body()).contains("게시판을 찾을 수 없습니다.").doesNotContain(DELETED);
    }

    @Test
    void aPostOnAnotherBoardAnswersLikeADeletedOneSoItsBeingThereIsNotTold() throws Exception {
        long elsewhere = write(member("gone-writer"), members, "회원만 볼 제목", "회원만 볼 내용");
        long id = deletedPost(other);

        var there = get(browser(), path(open, elsewhere));
        var gone = get(browser(), path(open, id));
        assertThat(there.statusCode()).isEqualTo(gone.statusCode()).isEqualTo(404);
        assertThat(main(there.body())).isEqualTo(main(gone.body())).contains(DELETED).doesNotContain("회원만 볼");
    }

    @Test
    void aBoardTheVisitorMayNotReadRefusesADeletedPostLikeAnyOther() throws Exception {
        long kept = write(member("gone-writer"), members, "남은 회원 글", "내용");
        long id = deletedPost(members);

        var there = get(browser(), path(members, kept));
        var gone = get(browser(), path(members, id));
        assertThat(there.statusCode()).isEqualTo(gone.statusCode()).isEqualTo(403);
        assertThat(main(there.body())).isEqualTo(main(gone.body())).doesNotContain(DELETED);
        assertThat(get(member("gone-writer"), path(members, id)).body()).contains(DELETED, "href=\"/boards/gone_members\"");
    }

    /** What the page is made of besides the message: a refusal must not look as if the member were signed out. */
    @Test
    void aMemberStaysSignedInOnThePageThatRefuses() throws Exception {
        var writer = member("gone-writer");
        long id = deletedPost(open);
        for (var address : new String[]{path(open, id), path(open, Long.MAX_VALUE), "/boards/gone_free/abc", "/boards/gone_nowhere"}) {
            assertThat(get(writer, address).body()).as(address).contains("지운이", "/boards/gone_other").doesNotContain("href=\"/login");
            assertThat(get(browser(), address).body()).as(address).contains("href=\"/login", "/boards/gone_other")
                    .doesNotContain("지운이", "/boards/gone_members");
        }
        assertThat(get(browser(), path(members, id)).body()).contains("회원이라면 로그인한 뒤").doesNotContain("/boards/gone_members\"");
    }

    private long deletedPost(Board board) throws Exception {
        var writer = member("gone-writer");
        long id = write(writer, board, "지울 글", "지울 내용");
        assertThat(location(submitForm(writer, path(board, id), path(board, id) + "/delete", Map.of()))).contains("deleted");
        return id;
    }

    private static String path(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private static String main(String html) {
        return html.substring(html.indexOf("<main"), html.indexOf("</main>"));
    }
}
