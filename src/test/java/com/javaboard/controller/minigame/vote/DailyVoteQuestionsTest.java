package com.javaboard.controller.minigame.vote;

import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.minigame.vote.DailyVoteQuestions;
import com.javaboard.support.TextOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The kept questions of A vs B on the admin screen 미니 게임, and which of them midnight hangs. Usernames start with "vote-question". */
class DailyVoteQuestionsTest extends DailyVoteWebTest {

    private static final String ADMIN = "vote-question-admin";
    private static final String API = "/api/admin/minigames/vote/questions";

    @Autowired
    private DailyVoteQuestions questions;

    @Autowired
    private AttachmentStore store;

    @BeforeAll
    void seed() {
        menuAdmin(ADMIN, PASSWORD);
        open();
    }

    /** Three to begin with: 산, 강, 비. */
    @BeforeEach
    void three() {
        jdbcTemplate.update("DELETE FROM daily_vote_questions");
        keep("산", "바다", 1, null);
        keep("강", "호수", 2, null);
        keep("비", "눈", 3, null);
    }

    /** The other tests begin with the site's own. */
    @AfterEach
    void siteQuestions() {
        jdbcTemplate.update("DELETE FROM daily_votes");
        jdbcTemplate.update("DELETE FROM daily_vote_questions");
        questions.copyStock();
    }

    @Test
    void theSitesQuestionsAreCopiedOnceAndThoseAlreadyHungAreUsed() {
        questions.copyStock();
        assertThat(waiting()).as("there are some").containsExactly("산", "강", "비");
        jdbcTemplate.update("DELETE FROM daily_vote_questions");
        jdbcTemplate.update("INSERT INTO daily_votes (vote_date, choice_a, choice_b, votes_a, votes_b, hidden, ended, created_at) "
                + "VALUES (?, '인텔', 'AMD', 0, 0, FALSE, TRUE, CURRENT_TIMESTAMP)", today().minusDays(7));
        questions.copyStock();
        assertThat(waiting()).hasSizeGreaterThanOrEqualTo(99).doesNotContain("인텔").startsWith("공랭", "윈도우");
        assertThat(usedOn("인텔")).isEqualTo(today().minusDays(7));
    }

    @Test
    void midnightHangsTheFirstThenTheNextThenTheVoteOfAYearAgoOrAllAgain() {
        for (var expected : List.of("산", "강", "비")) {
            assertThat(hang()).isEqualTo(expected);
            assertThat(usedOn(expected)).isEqualTo(today());
        }
        assertThat(waiting()).isEmpty();
        jdbcTemplate.update("DELETE FROM daily_votes");
        jdbcTemplate.update("INSERT INTO daily_votes (vote_date, choice_a, choice_b, votes_a, votes_b, hidden, ended, created_at) "
                + "VALUES (?, '작년', '올해', 0, 0, FALSE, TRUE, CURRENT_TIMESTAMP)", today().minusYears(1));
        picker.nightly();
        assertThat(jdbcTemplate.queryForObject("SELECT choice_a FROM daily_votes WHERE vote_date = ?", String.class, today())).isEqualTo("작년");
        assertThat(hang()).as("nothing of a year ago").isEqualTo("산");
        assertThat(waiting()).containsExactly("강", "비");
    }

    @Test
    void theScreenShowsWhatComesNextAndWhatWasUsed() throws Exception {
        hang();
        var used = today().getMonthValue() + "월 " + today().getDayOfMonth() + "일";
        assertThat(screen()).satisfies(TextOrder.inOrder("id=\"game-vote\"", "미리 넣어 둔 질문", ">2</span>", "7일마다 하나면 14일 동안",
                "data-text=\"강 vs 호수\"", "data-text=\"비 vs 눈\"", "이미 쓴 질문", ">1</span>", "data-text=\"산 vs 바다\"", used, "다시 넣기",
                "id=\"game-snail\""));
        for (int i = 4; i <= 14; i++) {
            keep("가" + i, "나" + i, i, null);
        }
        assertThat(screen()).contains("더 보기 (3)");
        jdbcTemplate.update("UPDATE daily_vote_questions SET used_on = ?", today());
        assertThat(screen()).contains("모두 썼습니다.").doesNotContain("data-sort", "다음 차례");
    }

    @Test
    void anAddedOneComesFirstAndFollowsTheRules() throws Exception {
        assertThat(add("여름", " 겨울 ").statusCode()).isEqualTo(204);
        assertThat(waiting()).containsExactly("여름", "산", "강", "비");
        assertThat(lastAudit("DAILY_VOTE_QUESTION_CREATE")).containsEntry("target_id", String.valueOf(question("여름")));
        refused(add("여름", ""), 400, "두 칸을 모두 적어 주세요.");
        refused(add("여름", "여름"), 400, "서로 다른 둘을 적어 주세요.");
        refused(add("열여섯글자가넘는아주긴질문입니다요", "겨울"), 400, "15자까지");
        refused(add("바다", "산"), 409, "같은 질문이 이미 있습니다.");
        jdbcTemplate.update("UPDATE daily_vote_questions SET used_on = ? WHERE choice_a = '산'", today());
        refused(add("산", "바다"), 409, "이미 쓴 질문에 있습니다.");
        assertThat(waiting()).containsExactly("여름", "강", "비");
    }

    @Test
    void theyArePutInOrder() throws Exception {
        assertThat(move("비", "산").statusCode()).isEqualTo(204);
        assertThat(waiting()).containsExactly("비", "산", "강");
        assertThat(lastAudit("DAILY_VOTE_QUESTION_MOVE")).containsEntry("target_id", String.valueOf(question("비")));
        assertThat(move("비", null).statusCode()).isEqualTo(204);
        assertThat(waiting()).containsExactly("산", "강", "비");
        refused(move("비", "비"), 409, "이미 걸렸거나 없어진 질문입니다.");
        assertThat(hang()).isEqualTo("산");
        refused(move("산", "비"), 409, "이미 걸렸거나 없어진 질문입니다.");
        refused(move("비", "산"), 409, "이미 걸렸거나 없어진 질문입니다.");
        assertThat(usedOn("산")).isEqualTo(today());
    }

    @Test
    void theyAreDeletedButForTheLastAndUsedOnesWaitAgain() throws Exception {
        long gone = question("산");
        assertThat(delete(gone).statusCode()).isEqualTo(204);
        assertThat(lastAudit("DAILY_VOTE_QUESTION_DELETE")).containsEntry("target_id", String.valueOf(gone));
        refused(delete(gone), 409, "이미 걸렸거나 없어진 질문입니다.");
        assertThat(hang()).isEqualTo("강");
        long used = question("강");
        refused(delete(used), 409, "이미 걸렸거나 없어진 질문입니다.");
        assertThat(again(used).statusCode()).isEqualTo(204);
        assertThat(waiting()).containsExactly("비", "강");
        assertThat(lastAudit("DAILY_VOTE_QUESTION_REUSE")).containsEntry("target_id", String.valueOf(used));
        refused(again(used), 409, "이미 걸렸거나 없어진 질문입니다.");
        assertThat(delete(used).statusCode()).isEqualTo(204);
        refused(delete(question("비")), 409, "질문이 하나는 있어야 합니다.");
    }

    @Test
    void aWaitingOneIsChangedUnlessItSaysSomethingElseByNow() throws Exception {
        long id = question("강");
        assertThat(edit("강", "호수", Map.of("choiceA", "시내", "choiceB", " 강물 ")).statusCode()).isEqualTo(204);
        assertThat(waiting()).as("in its place").containsExactly("산", "시내", "비");
        assertThat(lastAudit("DAILY_VOTE_QUESTION_UPDATE")).containsEntry("target_id", String.valueOf(id));
        refused(edit(id, "강", "호수", Map.of("choiceA", "옛것")), 409, "다른 곳에서 바뀐 질문입니다.");
        refused(edit("시내", "강물", Map.of("choiceA", "바다", "choiceB", "산")), 409, "같은 질문이 이미 있습니다.");
        refused(edit("시내", "강물", Map.of("choiceB", "")), 400, "두 칸을 모두 적어 주세요.");
        assertThat(edit("시내", "강물", Map.of("choiceA", "강물", "choiceB", "시내")).statusCode()).as("its own words").isEqualTo(204);
        assertThat(hang()).isEqualTo("산");
        refused(edit("산", "바다", Map.of("choiceA", "들")), 409, "이미 걸렸거나");
        assertThat(waiting()).containsExactly("강물", "비");
    }

    @Test
    void itsPhotosHangWithItAndStayForTheNextTime() throws Exception {
        assertThat(form("", Map.of("choiceA", "여름", "choiceB", "겨울"), photo("A"), photo("B")).statusCode()).isEqualTo(204);
        long a = photoOf("여름", "A");
        long b = photoOf("여름", "B");
        assertThat(screen()).satisfies(TextOrder.inOrder("data-text=\"여름 vs 겨울\"", "/photos/" + a + "?size=small", "/photos/" + b + "?size=small",
                "data-text=\"산 vs 바다\""));
        assertThat(photoStatus(a)).isEqualTo(200);
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        assertThat(get(browser(), PAGE + "/photos/" + a).statusCode()).as("not hung yet").isEqualTo(404);
        assertThat(get(admin, PAGE + "/photos/" + a).statusCode()).as("not at the page's address").isEqualTo(404);

        assertThat(hang()).isEqualTo("여름");
        var hung = jdbcTemplate.queryForList("SELECT id FROM daily_vote_photos WHERE vote_id IS NOT NULL ORDER BY side", Long.class);
        assertThat(hung).hasSize(2);
        assertThat(page(browser(), PAGE)).contains(PAGE + "/photos/" + hung.get(0) + "\"", PAGE + "/photos/" + hung.get(1) + "\"");
        assertThat(get(browser(), PAGE + "/photos/" + hung.getFirst()).statusCode()).isEqualTo(200);
        assertThat(photoStatus(hung.getFirst())).as("only of questions").isEqualTo(404);
        send(admin, PAGE + "/photos", Map.of("vote", number("SELECT max(id) FROM daily_votes"), "photoGoneA", "true", "seenA", hung.getFirst()));
        assertThat(number("SELECT count(*) FROM daily_vote_photos WHERE vote_id IS NOT NULL")).isEqualTo(1);
        var copy = fileOf(hung.get(1));

        assertThat(hang()).as("the next one, without photos").isEqualTo("산");
        picker.purge();
        assertThat(store.find(copy)).isEmpty();
        assertThat(number("SELECT count(*) FROM daily_vote_photos")).as("the question's own stay").isEqualTo(2);
        assertThat(photoOf("여름", "A")).isEqualTo(a);
        assertThat(store.find(fileOf(a))).isPresent();
    }

    @Test
    void aPhotoIsChangedTakenOffAndGoesWithItsQuestion() throws Exception {
        assertThat(edit("산", "바다", Map.of(), photo("A"), photo("B")).statusCode()).isEqualTo(204);
        long first = photoOf("산", "A");
        long kept = photoOf("산", "B");
        var gone = fileOf(first);
        refused(edit("산", "바다", Map.of(), new Part("filesA", "a.png", "image/png", "<svg/>".getBytes())), 400, "이미지 파일");
        assertThat(photoOf("산", "A")).as("nothing changed").isEqualTo(first);
        assertThat(edit("산", "바다", Map.of("photoGoneA", "", "photoGoneB", ""), photo("A")).statusCode()).isEqualTo(204);
        assertThat(photoOf("산", "A")).isNotNull().isNotEqualTo(first);
        assertThat(photoOf("산", "B")).isEqualTo(kept);
        assertThat(store.find(gone)).isEmpty();
        assertThat(edit("산", "바다", Map.of("photoGoneA", "true")).statusCode()).isEqualTo(204);
        assertThat(photoOf("산", "A")).isNull();
        var last = fileOf(kept);
        assertThat(delete(question("산")).statusCode()).isEqualTo(204);
        assertThat(number("SELECT count(*) FROM daily_vote_photos")).isZero();
        assertThat(store.find(last)).isEmpty();
    }

    private void keep(String a, String b, int position, LocalDate usedOn) {
        jdbcTemplate.update("INSERT INTO daily_vote_questions (choice_a, choice_b, position, used_on, created_at) "
                + "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)", a, b, position, usedOn);
    }

    /** What is hung when the one of now is gone. */
    private String hang() {
        jdbcTemplate.update("DELETE FROM daily_votes");
        picker.nightly();
        return jdbcTemplate.queryForObject("SELECT choice_a FROM daily_votes", String.class);
    }

    private List<String> waiting() {
        return jdbcTemplate.queryForList("SELECT choice_a FROM daily_vote_questions WHERE used_on IS NULL ORDER BY position", String.class);
    }

    private LocalDate usedOn(String a) {
        return jdbcTemplate.queryForObject("SELECT used_on FROM daily_vote_questions WHERE choice_a = ?", LocalDate.class, a);
    }

    private long question(String a) {
        return number("SELECT id FROM daily_vote_questions WHERE choice_a = ?", a);
    }

    private String screen() throws Exception {
        return send(request("/admin/minigames", ADMIN, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET()).body();
    }

    private HttpResponse<String> add(String a, String b) throws Exception {
        return form("", Map.of("choiceA", a, "choiceB", b));
    }

    /** Changes the question whose A this is, seen as it is in {@link #three}. */
    private HttpResponse<String> edit(String a, String b, Map<String, String> values, Part... photos) throws Exception {
        return edit(question(a), a, b, values, photos);
    }

    private HttpResponse<String> edit(long id, String seenA, String seenB, Map<String, String> values, Part... photos) throws Exception {
        var all = new HashMap<>(Map.of("seenA", seenA, "seenB", seenB, "choiceA", seenA, "choiceB", seenB));
        all.putAll(values);
        return form("/" + id, all, photos);
    }

    private HttpResponse<String> form(String path, Map<String, String> values, Part... photos) throws Exception {
        var parts = new ArrayList<>(List.of(photos));
        values.forEach((name, value) -> parts.add(new Part(name, null, "text/plain;charset=UTF-8", value.getBytes(StandardCharsets.UTF_8))));
        var body = new ByteArrayOutputStream();
        writeParts(body, "----question", parts);
        return send(withCsrf(request(API + path, ADMIN, PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=----question")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())), ADMIN, PASSWORD));
    }

    private static Part photo(String side) {
        return new Part("files" + side, "a.png", "image/png", png(900, 600));
    }

    private Long photoOf(String a, String side) {
        return jdbcTemplate.queryForList("SELECT id FROM daily_vote_photos WHERE question_id = ? AND side = ?", Long.class, question(a), side)
                .stream().findFirst().orElse(null);
    }

    private String fileOf(long photo) {
        return jdbcTemplate.queryForObject("SELECT stored_name FROM daily_vote_photos WHERE id = ?", String.class, photo);
    }

    private int photoStatus(long photo) throws Exception {
        return send(request(API + "/photos/" + photo + "?size=small", ADMIN, PASSWORD).GET()).statusCode();
    }

    private HttpResponse<String> move(String a, String before) throws Exception {
        return sendJson("POST", API + "/" + question(a) + "/move" + (before == null ? "" : "?before=" + question(before)), ADMIN, PASSWORD, "");
    }

    private HttpResponse<String> again(long id) throws Exception {
        return sendJson("POST", API + "/" + id + "/again", ADMIN, PASSWORD, "");
    }

    private HttpResponse<String> delete(long id) throws Exception {
        return sendJson("DELETE", API + "/" + id, ADMIN, PASSWORD, "");
    }

    private static void refused(HttpResponse<String> answer, int status, String why) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(status);
        assertThat(answer.body()).contains(why);
    }
}
