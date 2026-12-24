package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.board.skin.JobBoardSkin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: signing out leaves a member on a board page only when everyone sees it. From one they saw as a member (a
 * board for members or for a level, a secret post, their own question, a closed job, a post that takes points) it leads
 * home at once, not by way of a refusal or the sign-in page. Usernames start with "leave-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SignOutSecurityTest extends BoardWebTest {

    private static final int LEVEL = 3;

    @Autowired
    private BoardPointSettingsRepository pointSettings;

    private BoardGroup group;
    private Board open;
    private Board listed;
    private Board forMembers;
    private Board forLevel;
    private Board questions;
    private Board jobs;
    private Board paid;

    @BeforeAll
    void seed() {
        members(Map.of("leave-member", "나가는회원", "leave-writer", "남는글쓴이"));
        jdbcTemplate.update("UPDATE users SET member_level = ?, points = 100 WHERE username = 'leave-member'", LEVEL);
        siteSettings().set("point.enabled", true);
        group = openGroup("leave_group", "로그아웃 그룹");
        open = board(group, "leave_open", "공개", true);
        listed = boardFor("leave_listed", "목록만 공개", 1, 2);
        forMembers = boardFor("leave_members", "회원만", 2, 2);
        forLevel = boardFor("leave_level", "레벨 제한", LEVEL, LEVEL);
        questions = board(group, "leave_questions", "1:1 문의", true);
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", questions.getId());
        jobs = board(group, "leave_jobs", "구인", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", JobBoardSkin.ID, jobs.getId());
        paid = board(group, "leave_paid", "포인트", true);
        var charge = new BoardPointSettings(paid.getId());
        charge.change(true, 0, -5, 0, 0, 0, 0);
        pointSettings.save(charge);
    }

    /** A board listed and read from these levels on (1: visitors too). */
    private Board boardFor(String code, String name, int listLevel, int readLevel) {
        var board = board(group, code, name, true);
        for (var rule : Map.of(AclPermission.LIST, listLevel, AclPermission.READ, readLevel, AclPermission.WRITE, 2).entrySet()) {
            allow("BOARD", board.getId(), rule.getKey(), AclSubjectType.LEVEL, String.valueOf(rule.getValue()));
        }
        return board;
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    /** Where 로그아웃 on this page, which the member sees, leads them. */
    private String signOutFrom(String page) throws Exception {
        var client = member("leave-member");
        page(client, page);
        var left = location(postForm(client, "/logout", filledIn(client, "/", Map.of()), page));
        assertThat(page(client, "/")).as("signed out").contains("id=\"login-card\"");
        return left;
    }

    private void staysOn(String page) throws Exception {
        assertThat(signOutFrom(page)).isEqualTo(page);
        assertThat(get(browser(), page).statusCode()).as(page + " to a visitor").isEqualTo(200);
    }

    private void leadsHomeFrom(String page) throws Exception {
        assertThat(signOutFrom(page)).as(page).isEqualTo("/");
    }

    private long job(HttpClient client, String title) throws Exception {
        var write = "/boards/leave_jobs/write";
        var fields = fields(title, "내용", false);
        fields.put("extras[deadline]", LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(5).toString());
        return postId(submitForm(client, write, write, fields));
    }

    @Test
    void aListOrPostEveryoneSeesStays() throws Exception {
        var writer = member("leave-writer");
        var post = post(open, write(writer, open, "모두 보는 글", "내용"));
        staysOn(post);
        staysOn(post + "?page=2&cpage=1");
        staysOn("/boards/leave_open");
        staysOn("/boards/leave_open?page=2");
        staysOn("/boards/leave_listed");
        staysOn("/boards/leave_paid");
        staysOn(post(jobs, job(writer, "열린 공고")));
    }

    @Test
    void aBoardForMembersOrALevelLeadsHome() throws Exception {
        leadsHomeFrom("/boards/leave_members");
        leadsHomeFrom("/boards/leave_level");
        var member = member("leave-member");
        for (var board : List.of(listed, forMembers, forLevel)) {
            leadsHomeFrom(post(board, write(member, board, "회원만 보는 글", "내용")));
        }
    }

    @Test
    void aPostThatIsClosedToVisitorsLeadsHome() throws Exception {
        var member = member("leave-member");
        long secret = write(member, open, "내 비밀글", "내용");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        leadsHomeFrom(post(open, secret));
        leadsHomeFrom("/boards/leave_questions");
        leadsHomeFrom(post(questions, write(member, questions, "내 문의", "내용")));
        long closed = job(member, "마감한 공고");
        jdbcTemplate.update("UPDATE articles SET extra_1 = ? WHERE id = ?", JobBoardSkin.CLOSED, closed);
        leadsHomeFrom(post(jobs, closed));
        leadsHomeFrom(post(paid, write(member("leave-writer"), paid, "포인트를 내고 보는 글", "내용")));
    }

    @Test
    void anyOtherPageLeadsHome() throws Exception {
        long own = write(member("leave-member"), open, "고치던 글", "내용");
        for (var page : List.of("/", "/my", "/my/profile", "/notifications", "/search?q=memory", "/boards/leave_open/write",
                post(open, own) + "/edit")) {
            leadsHomeFrom(page);
        }
        // A post deleted meanwhile, and a browser that does not say where it was.
        var client = member("leave-member");
        assertThat(location(postForm(client, "/logout", filledIn(client, "/", Map.of()), "/boards/leave_open/999999")))
                .isEqualTo("/");
        client = member("leave-member");
        assertThat(location(postForm(client, "/logout", filledIn(client, "/", Map.of())))).isEqualTo("/");
    }
}
