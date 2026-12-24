package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.service.board.BoardManagers;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a board's managers may do with reports ends at their board, also for the buttons that are sent in place, and only
 * members who may manage it now are told what waits there. Usernames start with "bmr-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardManagerRightsSecurityTest extends BoardWebTest {

    @Autowired
    private UserGroupRepository userGroups;

    @Autowired
    private UserGroupMemberRepository memberships;

    @Autowired
    private BoardManagers managers;

    private Board mine;
    private Board theirs;

    @BeforeAll
    void seed() {
        members(Map.of("bmr-writer", "맡은곳글쓴이", "bmr-reporter", "권한신고인", "bmr-manager", "권한지기", "bmr-plain", "권한일반",
                "bmr-refused", "권한막힘", "bmr-left", "권한떠남", "bmr-grouped", "권한그룹", "bmr-retired", "권한지난그룹"));
        var group = openGroup("bmr_group", "권한 그룹");
        mine = boardWithReports(group, "bmr_mine");
        theirs = boardWithReports(group, "bmr_theirs");
        grantDefaults("BOARD", mine.getId());
        allow("BOARD", mine.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("bmr-manager"));
    }

    private Board boardWithReports(BoardGroup group, String code) {
        return boardRepository.save(new Board(group, code, new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT,
                0, true, BoardVoting.OFF, true)));
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private static String reports(Board board) {
        return "/boards/" + board.getCode() + "/reports";
    }

    /** A reported post on the board: its id. */
    private long reported(Board board, String title) throws Exception {
        long article = write(member("bmr-writer"), board, title, "본문");
        submitForm(member("bmr-reporter"), post(board, article), post(board, article) + "/report", Map.of("reason", "도배"));
        return article;
    }

    private long reportOf(long article) {
        return jdbcTemplate.queryForObject("SELECT id FROM board_reports WHERE target_type = 'ARTICLE' AND target_id = ?",
                Long.class, article);
    }

    private void assertUntouched(Board board, long article) throws Exception {
        assertThat(get(member("bmr-writer"), post(board, article)).statusCode()).as("the post is still there").isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM board_reports WHERE id = ?", String.class, reportOf(article)))
                .isEqualTo("OPEN");
    }

    @Test
    void anotherBoardsReportIsNeitherHandledNorDeleted() throws Exception {
        long article = reported(theirs, "남의 게시판 글");
        long report = reportOf(article);
        var manager = member("bmr-manager");
        for (var act : List.of("/delete", "/status")) {
            var fields = Map.of("status", "DONE");
            var throughMine = submitInPlace(manager, reports(mine), reports(mine) + "/" + report + act, fields);
            assertThat(throughMine.statusCode()).as(act + " through the board they manage").isEqualTo(404);
            assertThat(JsonPath.parse(throughMine.body()).read("$.error", String.class)).isEqualTo("신고를 찾을 수 없습니다.");
            var throughTheirs = submitInPlace(manager, reports(mine), reports(theirs) + "/" + report + act, fields);
            assertThat(throughTheirs.statusCode()).as(act + " through its own board").isEqualTo(403);
            assertThat(submitForm(manager, reports(mine), reports(theirs) + "/" + report + act, fields).statusCode()).isEqualTo(403);
        }
        assertUntouched(theirs, article);
    }

    @Test
    void whoDoesNotManageTheBoardHandlesNothing() throws Exception {
        long article = reported(mine, "아무나 못 지우는 글");
        var act = reports(mine) + "/" + reportOf(article);
        var plain = member("bmr-plain");
        for (var client : new HttpClient[] {plain, member("bmr-reporter"), member("bmr-writer")}) {
            assertThat(get(client, reports(mine)).statusCode()).isEqualTo(403);
            assertThat(submitInPlace(client, "/boards/bmr_mine", act + "/delete", Map.of()).statusCode()).isEqualTo(403);
            assertThat(submitInPlace(client, "/boards/bmr_mine", act + "/status", Map.of("status", "DONE")).statusCode()).isEqualTo(403);
        }
        assertThat(location(submitForm(browser(), "/login", act + "/delete", Map.of()))).as("visitors sign in first").contains("/login");
        assertThat(postForm(member("bmr-manager"), act + "/delete", Map.of()).statusCode()).as("a form from another site").isNotEqualTo(200);
        assertUntouched(mine, article);
    }

    @Test
    void onlyMembersWhoMayManageTheBoardNowAreTold() {
        var board = boardWithReports(groupRepository.findById(mine.getGroup().getId()).orElseThrow(), "bmr_told");
        var staff = userGroups.save(new UserGroup("BMR_STAFF", "권한운영진", null));
        var retired = new UserGroup("BMR_RETIRED", "권한지난운영진", null);
        retired.setIsActive(false);
        var closed = userGroups.save(retired);
        for (var name : List.of("bmr-grouped", "bmr-refused", "bmr-left")) {
            memberships.save(new UserGroupMember(userRepository.findByUsername(name).orElseThrow(), staff));
        }
        memberships.save(new UserGroupMember(userRepository.findByUsername("bmr-retired").orElseThrow(), closed));
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("bmr-manager"));
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.GROUP, "BMR_STAFF");
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.GROUP, "BMR_RETIRED");
        allow("BOARD", board.getId(), AclPermission.READ, AclSubjectType.USER, userId("bmr-plain"));
        aclPolicyRepository.save(new AclPolicy("BOARD", String.valueOf(board.getId()), AclPermission.MANAGE,
                AclSubjectType.USER, userId("bmr-refused"), AclEffect.DENY, 100));
        var left = userRepository.findByUsername("bmr-left").orElseThrow();
        left.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(left);

        assertThat(managers.of(board.getId())).containsExactlyInAnyOrder(Long.valueOf(userId("bmr-manager")),
                Long.valueOf(userId("bmr-grouped")));
        assertThat(managers.of(theirs.getId())).as("a board nobody was given").isEmpty();
    }
}
