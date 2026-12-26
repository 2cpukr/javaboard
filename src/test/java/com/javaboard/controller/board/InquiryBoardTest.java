package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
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

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 1:1 문의 boards: the inquiry skin with always-secret posts listed only to their authors (V40 list scope OWN),
 * administrators and board managers see and answer every question with comments, answered questions are locked
 * against edits, and nothing of others' questions shows up anywhere else. Usernames start with "inq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InquiryBoardTest extends BoardWebTest {

    private static final String ADMIN = "inq-admin";

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board inquiry;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("inq-asker", "문의하는이", "inq-other", "다른문의자", "inq-manager", "문의담당"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(
                new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN)));
        var group = openGroup("inq_group", "문의 그룹");
        inquiry = board(group, "inq_board", "1:1 문의", true);
        grantDefaults("BOARD", inquiry.getId());
        allow("BOARD", inquiry.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("inq-manager"));
        plain = board(group, "inq_plain", "문의 아닌 곳", true);
        grantDefaults("BOARD", plain.getId());
        allow("BOARD", plain.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("inq-manager"));
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                inquiry.getId());
    }

    private String list() {
        return "/boards/" + inquiry.getCode();
    }

    private String post(long id) {
        return list() + "/" + id;
    }

    private HttpClient admin() throws Exception {
        var client = browser();
        login(client, ADMIN, PASSWORD);
        return client;
    }

    @Test
    void membersSeeOnlyTheirOwnQuestionsAndModeratorsAnswerThem() throws Exception {
        var asker = member("inq-asker");
        var other = member("inq-other");
        long mine = write(asker, inquiry, "zqinqmine 배송 문의", "언제 오나요");
        long theirs = write(other, inquiry, "zqinqtheirs 환불 문의", "환불해 주세요");
        long notice = write(member("inq-manager"), inquiry, "문의 전에 읽어 주세요", "안내", true);

        var askerList = page(asker, list());
        assertThat(askerList).contains("inquiry-list", "zqinqmine 배송 문의", "답변 대기", "문의 전에 읽어 주세요")
                .doesNotContain("zqinqtheirs", post(theirs) + "\"");
        assertThat(page(other, list())).contains("zqinqtheirs").doesNotContain("zqinqmine");
        assertThat(page(member("inq-manager"), list())).contains("zqinqmine", "zqinqtheirs");
        assertThat(page(admin(), list())).contains("zqinqmine", "zqinqtheirs");
        assertThat(location(get(browser(), list()))).as("visitors sign in first").startsWith("/login");
        var managerList = page(member("inq-manager"), list());
        var inPlace = managerList.substring(managerList.indexOf("id=\"post-" + notice + "\""));
        assertThat(inPlace.substring(0, inPlace.indexOf("</li>"))).as("a notice waits for no answer")
                .contains("문의 전에 읽어 주세요").doesNotContain("answer-state");
        assertThat(page(browser(), post(notice))).as("notices are for everyone").contains("안내");

        assertThat(get(asker, post(theirs)).statusCode()).isEqualTo(403);
        assertThat(page(asker, post(mine))).contains("언제 오나요").doesNotContain(post(theirs) + "\"")
                .doesNotContain("/reply\"");
        assertThat(get(asker, post(mine) + "/reply").statusCode()).as("no replies, answers are comments").isEqualTo(403);
        assertThat(page(asker, post(mine) + "/edit")).as("editable until answered").contains("언제 오나요");

        var admin = admin();
        submitForm(admin, post(mine), post(mine) + "/comments", Map.of("content", "내일 도착합니다", "secret", "true"));
        assertThat(jdbcTemplate.queryForObject("SELECT is_secret FROM article_comments WHERE article_id = ?",
                Boolean.class, mine)).as("answers are not secret").isFalse();
        assertThat(page(asker, post(mine))).contains("내일 도착합니다");
        assertThat(page(asker, list())).contains("답변 완료");
        assertThat(get(asker, post(mine) + "/edit").statusCode()).as("locked once answered").isEqualTo(409);
        assertThat(page(other, post(theirs) + "/edit")).contains("환불해 주세요");

        var home = page(other, "/");
        assertThat(home).doesNotContain("zqinqmine", "zqinqtheirs");
        assertThat(page(other, "/search?q=zqinqmine")).doesNotContain(post(mine) + "\"");
        assertThat(page(asker, "/search?q=zqinqmine")).contains(post(mine));
        assertThat(page(other, list() + "?field=ALL&q=zqinqmine")).doesNotContain(post(mine) + "\"");
    }

    @Test
    void managersListTheQuestionsWaitingForAnAnswer() throws Exception {
        var asker = member("inq-asker");
        long waiting = write(asker, inquiry, "zqwait 답을 기다리는 문의", "기다려요");
        long ownComment = write(asker, inquiry, "zqwaitown 내 댓글만 단 문의", "덧붙여요");
        long answered = write(asker, inquiry, "zqwaitdone 답을 받은 문의", "답 주세요");
        submitForm(asker, post(ownComment), post(ownComment) + "/comments", Map.of("content", "추가 내용"));
        submitForm(member("inq-manager"), post(answered), post(answered) + "/comments", Map.of("content", "답변입니다"));

        var manager = member("inq-manager");
        assertThat(page(manager, list())).contains("inquiry-waiting-link", list() + "/waiting");
        assertThat(page(asker, list())).doesNotContain("inquiry-waiting-link");
        var waitingPage = page(manager, list() + "/waiting");
        assertThat(waitingPage).contains("답변 대기", "zqwait 답을 기다리는 문의", "zqwaitown 내 댓글만 단 문의", post(waiting))
                .doesNotContain("zqwaitdone");
        assertThat(get(asker, list() + "/waiting").statusCode()).isEqualTo(403);
        assertThat(location(get(browser(), list() + "/waiting"))).startsWith("/login");
        assertThat(get(manager, "/boards/inq_none/waiting").statusCode()).isEqualTo(404);

        submitForm(manager, post(waiting), post(waiting) + "/comments", Map.of("content", "답변 드려요"));
        assertThat(page(manager, list() + "/waiting")).doesNotContain("zqwait 답을 기다리는 문의");
    }

    @Test
    void theNoteOnAMovedQuestionIsNoAnswer() throws Exception {
        var asker = member("inq-asker");
        var manager = member("inq-manager");
        var copy = "/boards/inq_plain/" + write(asker, plain, "zqnote 옮겨 온 문의", "답 주세요") + "/copy";
        long moved = postId(submitForm(manager, copy, copy, Map.of("target", inquiry.getCode(), "move", "true")));
        assertThat(page(asker, post(moved))).contains("이동되었습니다.");
        assertThat(page(manager, list() + "/waiting")).contains("zqnote 옮겨 온 문의");
        assertThat(get(asker, post(moved) + "/edit").statusCode()).as("still editable").isEqualTo(200);
    }

    @Test
    void theInquirySkinSuggestsItsSettings() throws Exception {
        assertThat(page(admin(), "/admin/boards")).contains("1:1 문의",
                "data-settings=\"secretMode=ALWAYS listScope=OWN", "name=\"listScope\"", "목록 본인 글만");
    }
}
