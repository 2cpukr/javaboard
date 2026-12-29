package com.javaboard.controller.poll;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.poll.PollCloseNotices;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TestHtml.hidden;
import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Polls on posts: the author makes one per post on boards that allow them; members vote once (one option or up to the
 * set number), anonymously; results show as the author chose; once members voted only the end changes, nothing after
 * it ended. Usernames start with "poll-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PollTest extends BoardWebTest {

    private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PollCloseNotices closeNotices;

    private Board polls;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("poll-writer", "투표만든이", "poll-voter", "투표한이", "poll-other", "또투표한이", "poll-leaver", "떠날투표인", "poll-mover", "투표옮긴이"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("poll-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("poll_group", "투표 그룹");
        polls = boardRepository.save(new Board(group, "poll_on",
                new BoardSettings("poll_on", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, true)));
        plain = board(group, "poll_off", "투표 없음", true);
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private static String input(Instant time) {
        return LocalDateTime.ofInstant(time, SERVICE_ZONE).format(INPUT);
    }

    private static Map<String, Object> poll(String title, List<String> options, int maxChoices, String visibility) {
        var fields = new LinkedHashMap<String, Object>();
        fields.put("title", title);
        fields.put("startsAt", "");
        fields.put("endsAt", input(Instant.now().plus(Duration.ofDays(1))));
        fields.put("options", options);
        fields.put("multiple", maxChoices > 1);
        fields.put("maxChoices", maxChoices > 1 ? String.valueOf(maxChoices) : "");
        fields.put("resultVisibility", visibility);
        return fields;
    }

    private HttpResponse<String> create(HttpClient client, Board board, long article, Map<String, Object> fields) throws Exception {
        return submitForm(client, post(board, article) + "/poll/new", post(board, article) + "/poll/new", fields);
    }

    /** A post by poll-writer with a poll; returns the post id. */
    private long postWithPoll(String title, List<String> options, int maxChoices, String visibility) throws Exception {
        var writer = member("poll-writer");
        long article = write(writer, polls, title, "본문");
        assertThat(location(create(writer, polls, article, poll(title, options, maxChoices, visibility))))
                .endsWith(post(polls, article) + "#poll");
        return article;
    }

    private HttpResponse<String> vote(HttpClient client, long article, List<String> optionIds) throws Exception {
        return submitForm(client, post(polls, article), post(polls, article) + "/poll/vote", Map.of("option", optionIds));
    }

    private List<String> optionIds(long article) {
        return jdbcTemplate.queryForList("SELECT o.id FROM poll_options o JOIN polls p ON p.id = o.poll_id "
                + "WHERE p.article_id = ? ORDER BY o.position", Long.class, article).stream().map(String::valueOf).toList();
    }

    private int votes(long article) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM poll_votes v JOIN polls p ON p.id = v.poll_id "
                + "WHERE p.article_id = ?", Integer.class, article);
    }

    private void endPoll(long article) {
        jdbcTemplate.update("UPDATE polls SET ends_at = ? WHERE article_id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)), article);
    }

    @Test
    void theAuthorMakesAPollAndEachMemberVotesOnce() throws Exception {
        var writer = member("poll-writer");
        long article = write(writer, polls, "점심 메뉴", "골라 주세요");
        assertThat(page(writer, post(polls, article))).contains("poll-new-link", ">투표</a>");
        assertThat(page(member("poll-voter"), post(polls, article))).doesNotContain("poll-new-link");

        var made = create(writer, polls, article, poll("오늘 점심", List.of("김밥", "라면", " ", "우동"), 1, "ALWAYS"));
        assertThat(location(made)).endsWith(post(polls, article) + "#poll");
        assertThat(page(writer, location(made))).contains("투표를 만들었습니다.", "까지</span>", "0명 참여")
                .doesNotContain("poll-new-link", "개 선택")
                // Above the text, so that nobody misses it.
                .satisfies(inOrder("id=\"article-title\"", "id=\"poll\"", "오늘 점심", "투표하기", "골라 주세요"));
        var options = optionIds(article);
        assertThat(options).hasSize(3);  // the empty box is left out

        var voter = member("poll-voter");
        assertThat(page(voter, post(polls, article))).contains("poll-vote", "type=\"radio\"", "투표하기")
                // What a vote means stands behind the question mark, not written around it.
                .contains("id=\"poll-about\"", "하나만 고를 수 있습니다.", "무기명이고, 한 번 투표하면 바꿀 수 없습니다.",
                        "투표 전에도 누구나 결과를 볼 수 있습니다.")
                .doesNotContain("무기명 투표이며");
        var voted = page(voter, location(vote(voter, article, List.of(options.get(1)))));
        assertThat(voted).contains("투표했습니다.", "1표 (100%)", "내 선택").doesNotContain("투표하기");
        assertThat(page(voter, location(vote(voter, article, List.of(options.get(0)))))).contains("이미 투표했습니다.");
        assertThat(votes(article)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM poll_vote_options vo JOIN poll_votes v ON v.id = vo.vote_id "
                + "JOIN polls p ON p.id = v.poll_id WHERE p.article_id = ?", Integer.class, article)).isEqualTo(1);

        // Anonymous: the counts show, never who chose what.
        assertThat(page(browser(), post(polls, article))).contains("1표 (100%)", "로그인</a>하면 투표할 수 있습니다.")
                .doesNotContain("투표한이");
    }

    /** As the window over the post sends it (site-ui/form-window.js). */
    private HttpResponse<String> inPlace(HttpClient client, long article, String what, Map<String, Object> fields) throws Exception {
        return submitInPlace(client, "/", post(polls, article) + "/poll/" + what, fields);
    }

    @Test
    void sentFromTheWindowOverThePostItSaysWhereThePollIsOrWhyNot() throws Exception {
        var writer = member("poll-writer");
        long article = write(writer, polls, "창에서 만들기", "본문");
        var fields = poll("창 투표", List.of("가", "나"), 1, "ALWAYS");

        var untitled = inPlace(writer, article, "new", poll(" ", List.of("가", "나"), 1, "ALWAYS"));
        assertThat(untitled.statusCode()).isEqualTo(400);
        assertThat(untitled.body()).contains("투표 제목을 입력하세요.").doesNotContain("\"address\":\"");
        assertThat(inPlace(writer, article, "new", poll("하나", List.of("가"), 1, "ALWAYS")).statusCode()).isEqualTo(409);
        assertThat(inPlace(member("poll-voter"), article, "new", fields).statusCode()).as("not theirs").isEqualTo(403);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM polls WHERE article_id = ?", Integer.class, article)).isZero();

        var made = inPlace(writer, article, "new", fields);
        assertThat(made.statusCode()).isEqualTo(200);
        assertThat(made.body()).contains("\"address\":\"" + post(polls, article) + "#poll\"");
        assertThat(inPlace(writer, article, "new", fields).statusCode()).as("one poll a post").isGreaterThanOrEqualTo(400).isLessThan(500);

        assertThat(inPlace(member("poll-voter"), article, "edit", fields).statusCode()).isEqualTo(403);
        assertThat(inPlace(writer, article, "edit", poll("고친 투표", List.of("가", "나"), 1, "ALWAYS")).statusCode()).isEqualTo(200);
        vote(member("poll-voter"), article, List.of(optionIds(article).getFirst()));
        // Members voted: only the end is taken.
        assertThat(inPlace(writer, article, "edit", poll("몰래 바꾼 제목", List.of("다", "라"), 1, "ALWAYS")).statusCode()).isEqualTo(200);
        assertThat(page(writer, post(polls, article))).contains("고친 투표").doesNotContain("몰래 바꾼 제목");
    }

    @Test
    void aMembersVotesSentInParallelCountOnce() throws Exception {
        long article = postWithPoll("동시 투표", List.of("가", "나"), 1, "ALWAYS");
        var options = optionIds(article);
        var browsers = List.of(member("poll-voter"), member("poll-voter"), member("poll-voter"), member("poll-voter"));
        for (var answer : InParallel.run(browsers.size(), n -> vote(browsers.get(n), article, List.of(options.get(n % 2))))) {
            assertThat(answer.statusCode()).as("never a server error").isLessThan(500);
        }
        assertThat(votes(article)).isEqualTo(1);
    }

    @Test
    void severalChoicesAreLimitedToTheSetNumberOfOptionsInThePoll() throws Exception {
        long article = postWithPoll("여러 개", List.of("가", "나", "다"), 2, "ALWAYS");
        var options = optionIds(article);
        var voter = member("poll-voter");
        assertThat(page(voter, post(polls, article))).contains("type=\"checkbox\"", "최대 2개 선택");
        assertThat(page(voter, location(vote(voter, article, options)))).contains("최대 2개까지 선택할 수 있습니다.");
        assertThat(page(voter, location(vote(voter, article, List.of("999999"))))).contains("이 투표에 없는 항목입니다.");
        assertThat(page(voter, location(vote(voter, article, List.of()))) ).contains("투표할 항목을 선택하세요.");
        assertThat(votes(article)).isZero();

        assertThat(page(voter, location(vote(voter, article, options.subList(0, 2))))).contains("투표했습니다.", "1표 (100%)");
        vote(member("poll-other"), article, List.of(options.get(0)));
        assertThat(page(voter, post(polls, article))).contains("2표 (100%)", "1표 (50%)", "0표 (0%)", "2명");
    }

    @Test
    void resultsShowAfterVotingOrClosingAsTheAuthorChose() throws Exception {
        long afterVote = postWithPoll("참여 후 공개", List.of("예", "아니오"), 1, "AFTER_VOTE");
        var voter = member("poll-voter");
        assertThat(page(browser(), post(polls, afterVote))).contains("투표한 회원만 결과를 볼 수 있고, 마감 후에는 누구나 볼 수 있습니다.")
                .doesNotContain("poll-count");
        assertThat(page(voter, location(vote(voter, afterVote, List.of(optionIds(afterVote).get(0)))))).contains("1표 (100%)");
        assertThat(page(member("poll-other"), post(polls, afterVote))).doesNotContain("poll-count");
        endPoll(afterVote);
        assertThat(page(browser(), post(polls, afterVote))).contains("마감", "1표 (100%)");

        long afterClose = postWithPoll("마감 후 공개", List.of("예", "아니오"), 1, "AFTER_CLOSE");
        var counted = page(voter, location(vote(voter, afterClose, List.of(optionIds(afterClose).get(1)))));
        assertThat(counted).contains("투표했습니다.", "마감 전에는 누구도 결과를 볼 수 없습니다.", "내 선택").doesNotContain("poll-count");
        endPoll(afterClose);
        assertThat(page(browser(), post(polls, afterClose))).contains("1표 (100%)");
        var other = member("poll-other");
        assertThat(page(other, location(vote(other, afterClose, List.of(optionIds(afterClose).get(0)))))).contains("마감된 투표입니다.");
    }

    private List<Long> closeNoticed(long article) {
        return jdbcTemplate.queryForList("SELECT user_id FROM notifications WHERE notification_type = 'POLL_CLOSED' "
                + "AND target_id = ? ORDER BY user_id", Long.class, article);
    }

    @Test
    void theAuthorIsToldOnceWhenAPollReachesItsEnd() throws Exception {
        long writer = Long.parseLong(userId("poll-writer"));
        // Ended by its time: the author once, not the voters.
        long timed = postWithPoll("시간 마감 투표", List.of("가", "나"), 1, "ALWAYS");
        vote(member("poll-voter"), timed, List.of(optionIds(timed).get(0)));
        closeNotices.noticeClosed();
        assertThat(closeNoticed(timed)).as("still open").isEmpty();
        endPoll(timed);
        closeNotices.noticeClosed();
        closeNotices.noticeClosed();
        assertThat(closeNoticed(timed)).containsExactly(writer);
        assertThat(jdbcTemplate.queryForObject("SELECT link FROM notifications WHERE notification_type = 'POLL_CLOSED' "
                + "AND target_id = ?", String.class, timed)).isEqualTo(post(polls, timed) + "#poll");
        assertThat(page(member("poll-writer"), "/notifications")).contains("가 마감되었습니다. 결과를 확인하세요.",
                "시간 마감 투표");

        // Closed by hand: nobody is told, then or later.
        long byHand = postWithPoll("손 마감 투표", List.of("가", "나"), 1, "ALWAYS");
        vote(member("poll-voter"), byHand, List.of(optionIds(byHand).get(0)));
        var writerClient = member("poll-writer");
        submitForm(writerClient, post(polls, byHand), post(polls, byHand) + "/poll/close", Map.of());
        closeNotices.noticeClosed();
        assertThat(closeNoticed(byHand)).isEmpty();

        // A poll that closed long ago (the server was off) is not told.
        long old = postWithPoll("오래된 투표", List.of("가", "나"), 1, "ALWAYS");
        jdbcTemplate.update("UPDATE polls SET starts_at = ?, ends_at = ? WHERE article_id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(10))), Timestamp.from(Instant.now().minus(Duration.ofDays(5))), old);
        closeNotices.noticeClosed();
        assertThat(closeNoticed(old)).isEmpty();
    }

    @Test
    void movingAPostWithAClosedPollDoesNotTellItsAuthorAgain() throws Exception {
        var to = boardRepository.save(new Board(polls.getGroup(), "poll_moved",
                new BoardSettings("poll_moved", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, true)));
        for (var board : List.of(polls, to)) {
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("poll-mover"));
            grantDefaults("BOARD", board.getId());
        }
        long timed = postWithPoll("옮길 시간 마감 투표", List.of("가", "나"), 1, "ALWAYS");
        endPoll(timed);
        closeNotices.noticeClosed();
        long byHand = postWithPoll("옮길 손 마감 투표", List.of("가", "나"), 1, "ALWAYS");
        submitForm(member("poll-writer"), post(polls, byHand), post(polls, byHand) + "/poll/close", Map.of());
        long open = postWithPoll("옮길 진행 중 투표", List.of("가", "나"), 1, "ALWAYS");
        long movedTimed = move(timed, to);
        long movedByHand = move(byHand, to);
        long movedOpen = move(open, to);
        closeNotices.noticeClosed();
        assertThat(closeNoticed(timed)).as("told before the move").hasSize(1);
        assertThat(closeNoticed(movedTimed)).isEmpty();
        assertThat(closeNoticed(movedByHand)).isEmpty();

        endPoll(movedOpen);
        closeNotices.noticeClosed();
        assertThat(closeNoticed(movedOpen)).as("a poll that closes after the move").hasSize(1);
    }

    private long move(long article, Board to) throws Exception {
        var path = post(polls, article) + "/copy";
        return postId(submitForm(member("poll-mover"), path, path, Map.of("target", to.getCode(), "move", "true")));
    }

    @Test
    void untilTheFirstVoteEverythingChangesThenOnlyTheEndAndNothingAfterItEnded() throws Exception {
        long article = postWithPoll("고칠 투표", List.of("하나", "둘"), 1, "ALWAYS");
        var writer = member("poll-writer");
        var edit = post(polls, article) + "/poll/edit";
        assertThat(location(submitForm(writer, edit, edit, poll("고친 투표", List.of("하나", "둘", "셋"), 2, "AFTER_CLOSE"))))
                .endsWith("#poll");
        assertThat(optionIds(article)).hasSize(3);
        assertThat(jdbcTemplate.queryForMap("SELECT title, max_choices, result_visibility FROM polls WHERE article_id = ?", article))
                .containsEntry("TITLE", "고친 투표").containsEntry("MAX_CHOICES", 2).containsEntry("RESULT_VISIBILITY", "AFTER_CLOSE");

        vote(member("poll-voter"), article, List.of(optionIds(article).get(0)));
        assertThat(page(writer, post(polls, article))).contains("마감 일시 변경", "지금 마감").doesNotContain("poll-delete");
        assertThat(page(writer, edit)).contains("참여한 회원이 있어 마감 일시만 바꿀 수 있습니다.").doesNotContain("name=\"title\"");

        var later = Instant.now().plus(Duration.ofDays(3));
        var changed = poll("몰래 바꾼 제목", List.of("다른"), 1, "ALWAYS");
        changed.put("endsAt", input(later));
        assertThat(page(writer, location(submitForm(writer, edit, edit, changed)))).contains("투표 마감 일시를 바꿨습니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT title FROM polls WHERE article_id = ?", String.class, article)).isEqualTo("고친 투표");
        assertThat(optionIds(article)).hasSize(3);

        changed.put("endsAt", input(Instant.now().minus(Duration.ofHours(1))));
        assertThat(submitForm(writer, edit, edit, changed).body()).contains("마감 일시는 지금 이후여야 합니다.");

        var closed = submitForm(writer, post(polls, article), post(polls, article) + "/poll/close", Map.of());
        assertThat(page(writer, location(closed))).contains("투표를 마감했습니다.", "마감").doesNotContain("마감 일시 변경");
        assertThat(get(writer, edit).statusCode()).isEqualTo(409);
        assertThat(get(writer, edit).body()).contains("마감된 투표는 수정할 수 없습니다.");
    }

    /** Opened before the poll was changed elsewhere, the edit page puts no older value back; opened again it saves. */
    @Test
    void anOlderEditPageIsRefused() throws Exception {
        long article = postWithPoll("두 탭 투표", List.of("하나", "둘"), 1, "ALWAYS");
        var writer = member("poll-writer");
        var edit = post(polls, article) + "/poll/edit";
        var older = poll("두 탭 투표", List.of("하나", "넷"), 1, "ALWAYS");
        older.put("shown", hidden(page(writer, edit), "shown"));
        var newer = poll("새 탭 제목", List.of("하나", "둘", "셋"), 1, "ALWAYS");
        newer.put("shown", older.get("shown"));
        assertThat(location(submitForm(writer, edit, edit, newer))).endsWith("#poll");

        for (var again : List.of(1, 2)) {
            assertThat(submitForm(writer, edit, edit, older).body()).as("sent " + again)
                    .contains("그사이 다른 곳에서 이 투표가 바뀌어 저장하지 않았습니다.", "value=\"넷\"");
        }
        var fromTheWindow = inPlace(writer, article, "edit", older);
        assertThat(fromTheWindow.statusCode()).isEqualTo(409);
        assertThat(fromTheWindow.body()).contains("그사이 다른 곳에서 이 투표가 바뀌어 저장하지 않았습니다.");
        assertThat(optionIds(article)).hasSize(3);
        assertThat(page(writer, edit)).contains("value=\"새 탭 제목\"");
        older.put("shown", hidden(page(writer, edit), "shown"));
        assertThat(location(submitForm(writer, edit, edit, older))).endsWith("#poll");
        assertThat(optionIds(article)).hasSize(2);
    }

    @Test
    void pollsAreRefusedWhereTheBoardOrTheFormDoesNotAllowThem() throws Exception {
        var writer = member("poll-writer");
        long other = write(writer, plain, "투표 없는 게시판", "본문");
        assertThat(page(writer, post(plain, other))).doesNotContain("poll-new-link");
        assertThat(get(writer, post(plain, other) + "/poll/new").statusCode()).isEqualTo(400);

        long article = write(writer, polls, "남의 글", "본문");
        assertThat(get(member("poll-voter"), post(polls, article) + "/poll/new").statusCode()).isEqualTo(403);
        assertThat(get(browser(), post(polls, article) + "/poll/new").statusCode()).isEqualTo(302);

        assertThat(create(writer, polls, article, poll("항목 하나", List.of("혼자"), 1, "ALWAYS")).body())
                .contains("투표 항목은 2~10개를 입력하세요.");
        assertThat(create(writer, polls, article, poll("같은 항목", List.of("같음", "같음"), 1, "ALWAYS")).body())
                .contains("같은 투표 항목을 두 번 넣을 수 없습니다.");
        assertThat(create(writer, polls, article, poll("너무 많이", List.of("가", "나"), 3, "ALWAYS")).body())
                .contains("여러 개 선택은 2개부터 항목 수(2개)까지 정할 수 있습니다.");
        var backwards = poll("거꾸로", List.of("가", "나"), 1, "ALWAYS");
        backwards.put("startsAt", input(Instant.now().plus(Duration.ofDays(2))));
        assertThat(create(writer, polls, article, backwards).body()).contains("마감 일시는 시작 일시(비우면 지금) 이후여야 합니다.");
        var tooLong = poll("너무 길게", List.of("가", "나"), 1, "ALWAYS");
        tooLong.put("endsAt", input(Instant.now().plus(Duration.ofDays(400))));
        assertThat(create(writer, polls, article, tooLong).body()).contains("투표 기간은 1년을 넘을 수 없습니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM polls WHERE article_id = ?", Integer.class, article)).isZero();

        var upcoming = poll("예약 투표", List.of("가", "나"), 1, "ALWAYS");
        upcoming.put("startsAt", input(Instant.now().plus(Duration.ofDays(1))));
        upcoming.put("endsAt", input(Instant.now().plus(Duration.ofDays(2))));
        create(writer, polls, article, upcoming);
        assertThat(page(writer, post(polls, article))).contains("부터</span>").doesNotContain("까지</span>");
        assertThat(get(writer, post(polls, article) + "/poll/new").statusCode()).isEqualTo(409);
        var voter = member("poll-voter");
        assertThat(page(voter, post(polls, article))).doesNotContain("poll-vote\"");
        assertThat(page(voter, location(vote(voter, article, List.of(optionIds(article).get(0)))))).contains("아직 시작하지 않은 투표입니다.");
    }

    @Test
    void pollsWithVotesStayUntilTheirPostGoesAndAPurgedMembersVotesGo() throws Exception {
        var writer = member("poll-writer");
        long empty = postWithPoll("지울 투표", List.of("가", "나"), 1, "ALWAYS");
        var deleted = submitForm(writer, post(polls, empty), post(polls, empty) + "/poll/delete", Map.of());
        assertThat(page(writer, location(deleted))).contains("투표를 삭제했습니다.", "poll-new-link");

        long article = postWithPoll("지울 수 없는 투표", List.of("가", "나"), 1, "ALWAYS");
        vote(member("poll-leaver"), article, List.of(optionIds(article).get(0)));
        vote(member("poll-other"), article, List.of(optionIds(article).get(1)));
        assertThat(page(writer, location(submitForm(writer, post(polls, article), post(polls, article) + "/poll/delete", Map.of()))))
                .contains("참여한 회원이 있는 투표는 삭제할 수 없습니다.");
        var refused = submitForm(writer, post(polls, article), post(polls, article) + "/delete", Map.of());
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("다른 회원이 참여한 투표가 있는 글은 삭제할 수 없습니다.");

        var leaver = userRepository.findByUsername("poll-leaver").orElseThrow();
        leaver.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaver);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaver.getId(), "poll-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(votes(article)).isEqualTo(1);
        assertThat(page(writer, post(polls, article))).contains("1명");

        // A post whose poll only its author voted on goes with the poll and its votes.
        long own = postWithPoll("혼자 투표", List.of("가", "나"), 1, "ALWAYS");
        vote(writer, own, List.of(optionIds(own).get(0)));
        assertThat(location(submitForm(writer, post(polls, own), post(polls, own) + "/delete", Map.of()))).contains("?deleted");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM polls WHERE article_id = ?", Integer.class, own)).isZero();
    }
}
