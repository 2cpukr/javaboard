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

/**
 * Security: a closed board says that it is closed only to who could see it while it was open; to anyone else it answers
 * like a board that never was, so a hidden board is not given away. Its name and posts are shown to neither.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClosedBoardSecurityTest extends BoardWebTest {

    private static final String CLOSED = "잠시 닫은 게시판입니다. 나중에 다시 와 주세요.";
    private static final String UNKNOWN = "게시판을 찾을 수 없습니다.";

    private Board everyones;
    private Board members;

    @BeforeAll
    void seed() {
        members(Map.of("shut-member", "닫힌이"));
        everyones = board(openGroup("shut_open", "닫힘 그룹"), "shut_free", "닫은 자유 이름", false);
        members = board(groupRepository.save(new BoardGroup("shut_members", "닫힘 회원 그룹", 0, true)), "shut_members",
                "닫은 회원 이름", false);
        allow("BOARD", members.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "2");
    }

    @Test
    void onlyWhoCouldSeeItIsToldThatItIsClosed() throws Exception {
        for (var path : new String[]{"/boards/shut_free", "/boards/shut_free/1", "/boards/shut_free?page=2"}) {
            var visitor = get(browser(), path);
            assertThat(visitor.statusCode()).as(path).isEqualTo(404);
            assertThat(visitor.body()).as(path).contains(CLOSED).doesNotContain(UNKNOWN, everyones.getName());
        }
        var visitor = get(browser(), "/boards/shut_members");
        assertThat(visitor.statusCode()).isEqualTo(404);
        assertThat(visitor.body()).contains(UNKNOWN).doesNotContain(CLOSED, members.getName());

        var member = get(member("shut-member"), "/boards/shut_members");
        assertThat(member.statusCode()).isEqualTo(404);
        assertThat(member.body()).contains(CLOSED).doesNotContain(UNKNOWN);
    }

    @Test
    void aBoardOfAClosedGroupIsClosedToo() throws Exception {
        var group = openGroup("shut_group", "통째로 닫은 그룹");
        board(group, "shut_with_group", "그룹과 닫은 이름", true);
        group.change(group.getName(), false);
        groupRepository.save(group);
        assertThat(get(browser(), "/boards/shut_with_group").body()).contains(CLOSED).doesNotContain("그룹과 닫은 이름");
    }

    @Test
    void theAppIsToldTheSame() throws Exception {
        assertApp("shut_free", null, CLOSED);
        assertApp("shut_members", null, UNKNOWN);
        assertApp("shut_members", appToken("shut-member", PASSWORD), CLOSED);
    }

    private void assertApp(String code, String accessToken, String detail) throws Exception {
        var path = "/api/v1/boards/" + code + "/articles";
        assertProblem(appCall("GET", path, accessToken, null), 404, path, detail);
    }
}
