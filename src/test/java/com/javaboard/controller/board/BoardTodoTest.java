package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What waits on a board for its managers (a report, a question without an answer): each of them, given the board by name
 * or through a member group, is told once, and the menu lists what waits under 할 일, to them alone, with the page where it is handled.
 * Once one of them has dealt with it the number goes down and everyone's notification is read. Usernames start with
 * "btd-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardTodoTest extends BoardWebTest {

    private static final List<String> MANAGERS = List.of("btd-named", "btd-grouped");
    private static final Pattern SETTLE = Pattern.compile("name=\"commentId\" value=\"(\\d+)\">.*?class=\"settle-button .*?"
            + "<span>([^<]+)</span></button>", Pattern.DOTALL);

    @Autowired
    private UserGroupRepository userGroups;

    @Autowired
    private UserGroupMemberRepository memberships;

    private Board free;
    private Board asking;

    @BeforeAll
    void seed() {
        members(Map.of("btd-writer", "맡은일글쓴이", "btd-one", "할일신고1", "btd-two", "할일신고2", "btd-named", "이름으로맡음",
                "btd-grouped", "그룹으로맡음", "btd-plain", "할일일반"));
        var staff = userGroups.save(new UserGroup("BTD_STAFF", "할일운영진", null));
        memberships.save(new UserGroupMember(userRepository.findByUsername("btd-grouped").orElseThrow(), staff));
        var group = openGroup("btd_group", "할일 모음");
        free = boardRepository.save(new Board(group, "btd_free", new BoardSettings("할일 자유", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, true)));
        asking = board(group, "btd_ask", "할일 문의", true);
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE id = ?",
                asking.getId());
        for (var board : List.of(free, asking)) {
            grantDefaults("BOARD", board.getId());
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("btd-named"));
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.GROUP, "BTD_STAFF");
        }
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private void report(String username, long article) throws Exception {
        submitForm(member(username), post(free, article), post(free, article) + "/report", Map.of("reason", "도배"));
    }

    private void comment(HttpClient client, long question, String content) throws Exception {
        submitForm(client, post(asking, question), post(asking, question) + "/comments", Map.of("content", content));
    }

    /** The number on the board's line under 할 일 in the menu of this member's pages; 0 without one. */
    private int waiting(HttpClient client, Board board) throws Exception {
        var menu = page(client, "/search");
        var handled = board == free ? "reports\".*?>신고 " : "waiting\".*?>답변 대기 ";
        var lines = Pattern.compile("href=\"/boards/" + board.getCode() + "/" + handled + "(\\d+)</span>", Pattern.DOTALL)
                .matcher(menu.substring(menu.indexOf("id=\"board-menu\"")));
        int number = lines.find() ? Integer.parseInt(lines.group(1)) : 0;
        assertThat(lines.find()).as("said once in the menu").isFalse();
        return number;
    }

    /** This member's notifications of reports of the post, oldest first. */
    private List<Map<String, Object>> toldOfReports(String username, long article) {
        return jdbcTemplate.queryForList("SELECT link, read_at FROM notifications WHERE user_id = ? AND notification_type = 'REPORT' "
                + "AND target_id IN (SELECT id FROM board_reports WHERE target_type = 'ARTICLE' AND target_id = ?) ORDER BY id",
                Long.valueOf(userId(username)), article);
    }

    /** This member's notifications of the question, oldest first. */
    private List<Map<String, Object>> toldOfQuestion(String username, long question) {
        return jdbcTemplate.queryForList("SELECT link, read_at, summary FROM notifications WHERE user_id = ? "
                + "AND notification_type = 'INQUIRY' AND target_id = ? ORDER BY id", Long.valueOf(userId(username)), question);
    }

    private long lastComment(long question) {
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM article_comments WHERE article_id = ?", Long.class, question);
    }

    /** The managers' button on the question's page: under which comment, and what it says; empty without one. */
    private String settleButton(HttpClient client, long question) throws Exception {
        var button = SETTLE.matcher(page(client, post(asking, question)));
        return button.find() ? button.group(1) + " " + button.group(2) : "";
    }

    private HttpResponse<String> settle(HttpClient client, long question, long comment, boolean settled) throws Exception {
        return submitForm(client, post(asking, question), post(asking, question) + "/settled",
                Map.of("commentId", String.valueOf(comment), "settled", String.valueOf(settled)));
    }

    private Object changeTime(long question) {
        return jdbcTemplate.queryForObject("SELECT updated_at FROM articles WHERE id = ?", Object.class, question);
    }

    /** The number at the bell. */
    private int unread(String username) {
        return jdbcTemplate.queryForObject("SELECT unread_notifications FROM users WHERE username = ?", Integer.class, username);
    }

    @Test
    void everyManagerIsToldOnceOfAReportedPostAndSeesItInTheMenuUntilOneHandlesIt() throws Exception {
        long article = write(member("btd-writer"), free, "신고될 글", "본문");
        int before = waiting(member("btd-named"), free);
        var unread = MANAGERS.stream().map(this::unread).toList();
        report("btd-one", article);
        report("btd-two", article);
        for (var manager : MANAGERS) {
            assertThat(toldOfReports(manager, article)).as(manager + ": once while it waits").hasSize(1).first()
                    .satisfies(row -> assertThat(row).containsEntry("LINK", "/boards/btd_free/reports").containsEntry("READ_AT", null));
            assertThat(unread(manager)).isEqualTo(unread.get(MANAGERS.indexOf(manager)) + 1);
            assertThat(waiting(member(manager), free)).as("one post, however many reported it").isEqualTo(before + 1);
        }
        assertThat(toldOfReports("btd-plain", article)).isEmpty();
        assertThat(page(member("btd-plain"), "/boards/btd_free")).doesNotContain("board-todo");
        assertThat(page(browser(), "/boards/btd_free")).doesNotContain("board-todo");

        long second = jdbcTemplate.queryForObject("SELECT MAX(id) FROM board_reports WHERE target_id = ?", Long.class, article);
        var reports = "/boards/btd_free/reports";
        submitForm(member("btd-grouped"), reports, reports + "/" + second + "/status", Map.of("status", "NO_ACTION"));
        for (var manager : MANAGERS) {
            assertThat(toldOfReports(manager, article).getFirst().get("READ_AT")).as(manager + ": nobody has to look any more").isNotNull();
            assertThat(unread(manager)).isEqualTo(unread.get(MANAGERS.indexOf(manager)));
            assertThat(waiting(member(manager), free)).isEqualTo(before);
        }

        members(Map.of("btd-three", "할일신고3"));
        report("btd-three", article);
        assertThat(toldOfReports("btd-named", article)).as("reported again after it was handled").hasSize(2);
        assertThat(waiting(member("btd-named"), free)).isEqualTo(before + 1);
    }

    @Test
    void aManagerIsNotToldOfTheirOwnReport() throws Exception {
        long article = write(member("btd-writer"), free, "맡은 사람이 신고한 글", "본문");
        report("btd-named", article);
        assertThat(toldOfReports("btd-named", article)).isEmpty();
        assertThat(toldOfReports("btd-grouped", article)).hasSize(1);
    }

    @Test
    void aQuestionWaitsUntilSomeoneElseAnswersIt() throws Exception {
        var asker = member("btd-writer");
        var named = member("btd-named");
        int before = waiting(named, asking);
        long question = write(asker, asking, "배송 문의", "언제 오나요");
        for (var manager : MANAGERS) {
            assertThat(toldOfQuestion(manager, question)).hasSize(1).first().satisfies(row -> assertThat(row)
                    .containsEntry("LINK", post(asking, question)).containsEntry("READ_AT", null));
            assertThat(waiting(member(manager), asking)).isEqualTo(before + 1);
        }
        assertThat(page(named, "/notifications")).contains("새 문의", "가 들어왔습니다.", "배송 문의");
        assertThat(waiting(asker, asking)).as("the asker looks after nothing").isZero();

        comment(asker, question, "빨리 알려 주세요");
        assertThat(waiting(named, asking)).as("the asker's own words are no answer").isEqualTo(before + 1);
        comment(member("btd-grouped"), question, "내일 도착합니다");
        assertThat(waiting(named, asking)).isEqualTo(before);
        assertThat(toldOfQuestion("btd-named", question).getFirst().get("READ_AT")).as("answered by another manager").isNotNull();

        submitForm(member("btd-grouped"), post(asking, question), post(asking, question) + "/comments/" + lastComment(question)
                + "/delete", Map.of());
        assertThat(waiting(named, asking)).as("the answer was taken back").isEqualTo(before + 1);

        submitForm(named, post(asking, question), post(asking, question) + "/delete", Map.of());
        assertThat(waiting(named, asking)).as("deleted").isEqualTo(before);
        long notice = write(named, asking, "문의 전에 읽어 주세요", "안내", true);
        assertThat(waiting(named, asking)).as("a notice asks nothing").isEqualTo(before);
        assertThat(toldOfQuestion("btd-grouped", notice)).isEmpty();
    }

    @Test
    void aQuestionAskedAgainAfterItsAnswerWaitsOnceMore() throws Exception {
        var asker = member("btd-writer");
        var named = member("btd-named");
        int before = waiting(named, asking);
        long question = write(asker, asking, "교환 문의", "교환되나요");
        comment(member("btd-grouped"), question, "네 교환됩니다");
        assertThat(waiting(named, asking)).isEqualTo(before);

        comment(asker, question, "그러면 배송비는 누가 내나요");
        long again = lastComment(question);
        comment(asker, question, "색상도 바꾸고 싶어요");
        for (var manager : MANAGERS) {
            assertThat(waiting(member(manager), asking)).as(manager).isEqualTo(before + 1);
            assertThat(toldOfQuestion(manager, question)).as(manager + ": of the question, and once that it was asked again").hasSize(2)
                    .last().satisfies(row -> assertThat(row).containsEntry("LINK", post(asking, question) + "?c=" + again)
                            .containsEntry("READ_AT", null).containsEntry("SUMMARY", "답변을 받고 댓글을 남겼습니다."));
        }
        assertThat(page(named, "/notifications")).contains("교환 문의", "답변을 받고 댓글을 남겼습니다.").doesNotContain("배송비는 누가");
        assertThat(page(named, "/boards/btd_ask/waiting")).contains("교환 문의");
        assertThat(answerState(asker, asking, question)).isEqualTo("답변 대기");
        assertThat(get(asker, post(asking, question) + "/edit").statusCode()).as("the answered question stays as it was").isEqualTo(409);

        comment(named, question, "저희가 냅니다");
        assertThat(waiting(named, asking)).isEqualTo(before);
        assertThat(answerState(asker, asking, question)).isEqualTo("답변 완료");
        assertThat(toldOfQuestion("btd-grouped", question)).as("answered by another manager").allSatisfy(row ->
                assertThat(row.get("READ_AT")).isNotNull());

        submitForm(asker, post(asking, question), post(asking, question) + "/comments", Map.of("content", "언제까지 보내면 되나요",
                "parentId", String.valueOf(lastComment(question))));
        assertThat(waiting(named, asking)).isEqualTo(before + 1);
        assertThat(toldOfQuestion("btd-grouped", question)).hasSize(3);
        assertThat(toldOfQuestion("btd-named", question)).as("told of the reply to their own answer instead").hasSize(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND notification_type = 'COMMENT_REPLY' "
                + "AND target_id = ?", Integer.class, Long.valueOf(userId("btd-named")), lastComment(question))).isEqualTo(1);

        submitForm(asker, post(asking, question), post(asking, question) + "/comments/" + lastComment(question) + "/delete", Map.of());
        assertThat(waiting(named, asking)).as("taken back").isEqualTo(before);
        assertThat(toldOfQuestion("btd-grouped", question).getLast().get("READ_AT")).as("nobody has to look any more").isNotNull();
    }

    @Test
    void aManagerSettlesWhatNeedsNoAnswerUntilTheAskerWritesAgain() throws Exception {
        var asker = member("btd-writer");
        var named = member("btd-named");
        int before = waiting(named, asking);
        long question = write(asker, asking, "환불 문의", "환불되나요");
        comment(asker, question, "영수증은 있어요");
        assertThat(settleButton(named, question)).as("nobody answered yet").isEmpty();
        comment(member("btd-grouped"), question, "환불해 드렸습니다");
        assertThat(settleButton(named, question)).as("answered").isEmpty();
        comment(asker, question, "감사합니다");
        long thanks = lastComment(question);
        assertThat(waiting(named, asking)).isEqualTo(before + 1);
        assertThat(settleButton(named, question)).isEqualTo(thanks + " 답변 완료로");
        assertThat(settleButton(asker, question)).as("the asker has no such button").isEmpty();

        var changed = changeTime(question);
        assertThat(location(settle(named, question, thanks, true))).isEqualTo(post(asking, question) + "?c=" + thanks);
        for (var manager : MANAGERS) {
            assertThat(waiting(member(manager), asking)).as(manager).isEqualTo(before);
            assertThat(toldOfQuestion(manager, question)).as(manager + ": nobody has to look any more").hasSize(2)
                    .allSatisfy(row -> assertThat(row.get("READ_AT")).isNotNull());
        }
        assertThat(page(named, "/boards/btd_ask/waiting")).doesNotContain("환불 문의");
        assertThat(answerState(asker, asking, question)).isEqualTo("답변 완료");
        assertThat(changeTime(question)).as("not an edit").isEqualTo(changed);
        assertThat(lastAudit("ARTICLE_SETTLE")).containsEntry("target_id", String.valueOf(question));
        assertThat(lastAudit("ARTICLE_SETTLE").get("detail").toString()).contains("board=btd_ask", "comment=" + thanks, "settled=true");

        assertThat(settleButton(named, question)).as("pressed by mistake: it goes back").isEqualTo(thanks + " 답변 대기로");
        settle(named, question, thanks, false);
        assertThat(waiting(named, asking)).isEqualTo(before + 1);
        assertThat(answerState(asker, asking, question)).isEqualTo("답변 대기");
        assertThat(settleButton(named, question)).isEqualTo(thanks + " 답변 완료로");

        settle(named, question, thanks, true);
        comment(asker, question, "그런데 언제 들어오나요");
        long again = lastComment(question);
        assertThat(waiting(named, asking)).as("a question again").isEqualTo(before + 1);
        assertThat(toldOfQuestion("btd-grouped", question)).hasSize(3).last().satisfies(row -> assertThat(row)
                .containsEntry("LINK", post(asking, question) + "?c=" + again).containsEntry("READ_AT", null));
        assertThat(settleButton(named, question)).isEqualTo(again + " 답변 완료로");
        assertThat(settle(named, question, thanks, true).statusCode()).as("from a page left open").isEqualTo(409);
        assertThat(waiting(named, asking)).isEqualTo(before + 1);
    }

    @Test
    void aSettledQuestionWaitsAgainWithoutItsAnswer() throws Exception {
        var asker = member("btd-writer");
        var named = member("btd-named");
        int before = waiting(named, asking);
        long question = write(asker, asking, "보증 문의", "보증되나요");
        comment(named, question, "됩니다");
        long answer = lastComment(question);
        comment(asker, question, "네 알겠습니다");
        settle(named, question, lastComment(question), true);
        comment(asker, question, "아 하나만 더요");
        submitForm(asker, post(asking, question), post(asking, question) + "/comments/" + lastComment(question) + "/delete", Map.of());
        assertThat(waiting(named, asking)).as("back to what was settled").isEqualTo(before);

        submitForm(named, post(asking, question), post(asking, question) + "/comments/" + answer + "/delete", Map.of());
        assertThat(waiting(named, asking)).as("the answer was taken back").isEqualTo(before + 1);
        assertThat(settleButton(named, question)).as("nothing is answered now").isEmpty();
        comment(named, question, "1년 보증됩니다");
        assertThat(waiting(named, asking)).isEqualTo(before);
    }

    @Test
    void aNoticeHasNothingToSettle() throws Exception {
        var named = member("btd-named");
        long notice = write(named, asking, "답변 시간 안내", "평일에 답합니다", true);
        comment(member("btd-writer"), notice, "주말에도 되나요");
        comment(named, notice, "평일에만 됩니다");
        assertThat(settleButton(named, notice)).isEmpty();
        assertThat(settle(named, notice, lastComment(notice), true).statusCode()).isEqualTo(409);
    }
}
