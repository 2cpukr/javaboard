package com.javaboard.controller.admin.poll;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The administrators' poll list (투표 모아 보기): a top administrator sees every board's polls, another administrator
 * only those of the boards their member account manages; the results are counts only. Usernames start with "polladm-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PollAdminTest extends BoardWebTest {

    private static final String TOP = "polladm-top";
    private static final String ADMIN = "polladm-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board mine;
    private Board other;

    @BeforeAll
    void seed() {
        members(Map.of("polladm-writer", "투표모음작가", "polladm-voter", "투표모음투표인"));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User(TOP, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("polladm_group", "투표 모음 그룹");
        mine = pollBoard(group, "polladm_mine");
        other = pollBoard(group, "polladm_other");
        grantDefaults("BOARD", mine.getId());
        allow("BOARD", mine.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId(ADMIN));
    }

    private Board pollBoard(BoardGroup group, String code) {
        var board = boardRepository.save(new Board(group, code,
                new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, true)));
        return board;
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private long postWithPoll(Board board, String title) throws Exception {
        var writer = member("polladm-writer");
        long article = write(writer, board, title, "본문");
        var fields = new LinkedHashMap<String, Object>();
        fields.put("title", title);
        fields.put("startsAt", "");
        fields.put("endsAt", LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(1)), ZoneId.of("Asia/Seoul"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")));
        fields.put("options", List.of("사과", "배"));
        fields.put("multiple", false);
        fields.put("maxChoices", "");
        fields.put("resultVisibility", "ALWAYS");
        assertThat(location(submitForm(writer, post(board, article) + "/poll/new", post(board, article) + "/poll/new",
                fields))).endsWith(post(board, article) + "#poll");
        return article;
    }

    private long pollId(long article) {
        return jdbcTemplate.queryForObject("SELECT id FROM polls WHERE article_id = ?", Long.class, article);
    }

    @Test
    void topAdministratorsSeeEveryPollOthersTheBoardsTheyManage() throws Exception {
        long here = postWithPoll(mine, "관리하는 게시판 투표");
        long there = postWithPoll(other, "다른 게시판 투표");
        String apple = jdbcTemplate.queryForObject("SELECT o.id FROM poll_options o WHERE o.poll_id = ? "
                + "ORDER BY o.position LIMIT 1", Long.class, pollId(here)).toString();
        var voter = member("polladm-voter");
        submitForm(voter, post(mine, here), post(mine, here) + "/poll/vote", Map.of("option", List.of(apple)));

        var top = browser();
        login(top, TOP, PASSWORD);
        assertThat(page(top, "/admin/polls")).contains("관리하는 게시판 투표", "다른 게시판 투표");

        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(page(admin, "/admin/polls")).contains("관리하는 게시판 투표").doesNotContain("다른 게시판 투표");
        assertThat(get(admin, "/admin/polls/" + pollId(there)).statusCode()).isEqualTo(404);
        assertThat(page(admin, "/admin/polls/" + pollId(here))).satisfies(inOrder("사과", "1", "100", "배", "0"));

        // By state: a poll that ended is under 마감 only.
        jdbcTemplate.update("UPDATE polls SET ends_at = ? WHERE article_id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)), here);
        assertThat(page(top, "/admin/polls?state=CLOSED")).contains("관리하는 게시판 투표").doesNotContain("다른 게시판 투표");
        assertThat(page(top, "/admin/polls?state=OPEN")).contains("다른 게시판 투표").doesNotContain("관리하는 게시판 투표");
        assertThat(page(top, "/admin/polls?board=" + other.getId())).contains("다른 게시판 투표")
                .doesNotContain("관리하는 게시판 투표");
    }
}
