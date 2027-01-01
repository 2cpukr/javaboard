package com.javaboard.controller.minigame.vote;

import static org.assertj.core.api.Assertions.assertThat;

import com.javaboard.service.minigame.vote.DailyVoteMemberCleaner;
import com.javaboard.support.TextOrder;
import java.net.http.HttpClient;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Closed as secret (비밀로 닫기) and missed (미진행), user decisions 2026-12-28: docs/features/07-daily-vote.md.
 * Its words are none of the ready questions', one of which hangs as the vote of the day.
 */
class DailyVoteClosedTest extends DailyVoteWebTest {

    private static final String LOCK = "class=\"secret-mark ";

    @Autowired
    private DailyVoteMemberCleaner cleaner;

    @Autowired
    private TransactionTemplate transactions;

    @BeforeAll
    void seed() {
        members(Map.of("votec-author", "닫힌올린이", "votec-one", "닫힌하나", "votec-two", "닫힌둘", "votec-three", "닫힌셋"));
        open();
    }

    private HttpClient admin() throws Exception {
        makeAdmin();
        var admin = browser();
        login(admin, "vote-admin", PASSWORD);
        return admin;
    }

    private long addWithPhoto() throws Exception {
        submitMultipart(member("votec-author"), PAGE, PAGE + "/candidates", Map.of("choiceA", "공랭쿨러", "choiceB", "수랭"),
                List.of(new Part("filesA", "a.png", "image/png", png(900, 600))));
        return candidate("공랭쿨러");
    }

    private String press(HttpClient admin, long candidate, String what) throws Exception {
        return send(admin, PAGE + "/candidates/" + candidate + "/" + what, Map.of());
    }

    private void hang(long candidate) throws Exception {
        for (var member : new String[]{"votec-one", "votec-two", "votec-three"}) {
            recommend(member, candidate, true);
        }
        jdbcTemplate.update("DELETE FROM daily_votes");
        picker.nightly();
    }

    private void waitedFor(long candidate, int days) {
        jdbcTemplate.update("UPDATE daily_vote_candidates SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(days, ChronoUnit.DAYS)), candidate);
    }

    private String status(long candidate) {
        return jdbcTemplate.queryForObject("SELECT status FROM daily_vote_candidates WHERE id = ?", String.class, candidate);
    }

    @Test
    void onlyItsMemberAndAdministratorsSeeAClosedCandidate() throws Exception {
        long id = addWithPhoto();
        var photo = PAGE + "/photos/" + number("SELECT id FROM daily_vote_photos WHERE candidate_id = ?", id);
        recommend("votec-one", id, true);
        var admin = admin();
        assertThat(page(admin, PAGE)).contains("비밀로 닫을까요?", ">비밀로</button>");
        assertThat(press(admin, id, "close")).contains("비밀로 닫았습니다.", LOCK, "공랭쿨러 vs 수랭", ">다시 열기</button>", ">삭제</button>")
                .doesNotContain(">비밀로</button>", "/candidates/" + id + "/photos", "data-rank=\"1\"");
        assertThat(lastAudit("DAILY_VOTE_ADMIN_CLOSE")).containsEntry("target_id", String.valueOf(id));

        assertThat(page(member("votec-author"), PAGE)).contains(LOCK, "공랭쿨러 vs 수랭", ">삭제</button>").doesNotContain("다시 열기");
        for (var other : List.of(browser(), member("votec-one"))) {
            assertThat(page(other, PAGE)).doesNotContain("공랭쿨러 vs 수랭", LOCK);
            assertThat(get(other, photo).statusCode()).isEqualTo(404);
            assertThat(get(other, photo + "?size=small").statusCode()).isEqualTo(404);
        }
        assertThat(get(member("votec-author"), photo).statusCode()).isEqualTo(200);
        assertThat(get(admin, photo).statusCode()).isEqualTo(200);

        give("votec-two", 100);
        assertThat(recommend("votec-two", id, true)).contains("이미 걸렸거나 없어진 vs");
        assertThat(recommend("votec-one", id, false)).contains("이미 걸렸거나 없어진 vs");
        assertThat(report("votec-two", id)).contains("이미 걸렸거나 없어진 vs");
        assertThat(points("votec-two")).isEqualTo(100);

        assertThat(press(admin, id, "open")).contains("다시 열었습니다.", ">비밀로</button>");
        assertThat(lastAudit("DAILY_VOTE_ADMIN_OPEN")).containsEntry("target_id", String.valueOf(id));
        assertThat(page(browser(), PAGE)).contains("공랭쿨러 vs 수랭");
        assertThat(number("SELECT recommends FROM daily_vote_candidates WHERE id = ?", id)).as("as it was").isEqualTo(1);
    }

    @Test
    void membersDoNotCloseOrOpen() throws Exception {
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        for (var what : new String[]{"close", "open"}) {
            assertThat(submitForm(member("votec-one"), PAGE, PAGE + "/candidates/" + id + "/" + what, Map.of()).statusCode()).isEqualTo(403);
            assertThat(submitForm(member("votec-author"), PAGE, PAGE + "/candidates/" + id + "/" + what, Map.of()).statusCode()).isEqualTo(403);
        }
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE hidden = TRUE")).isZero();
    }

    /** Its member and its reporters both bear it. */
    @Test
    void aClosedOneItsMemberDeletesPaysNobodyBackAndKeepsTheWeek() throws Exception {
        var author = member("votec-author");
        add(author, "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        give("votec-one", 100);
        report("votec-one", id);
        press(admin(), id, "close");
        assertThat(points("votec-one")).isZero();
        assertThat(press(author, id, "delete")).contains("vs를 지웠습니다.").doesNotContain("공랭쿨러 vs 수랭");
        assertThat(points("votec-one")).isZero();
        assertThat(add(author, "산", "바다")).contains("vs는 7일에 하나만 올릴 수 있습니다.");
        assertThat(press(admin(), id, "open")).contains("이미 걸렸거나 없어진 vs");
        assertThat(press(admin(), id, "report")).contains("이미 걸렸거나 없어진 vs");
        assertThat(points("votec-one")).isZero();
    }

    /** One 삭제 in each row; an administrator's own that is closed goes as an administrator's. */
    @Test
    void anAdministratorDeletesTheirOwnLikeAMemberUntilItIsClosed() throws Exception {
        var admin = admin();
        add(admin, "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        var delete = PAGE + "/candidates/" + id + "/delete";
        var down = PAGE + "/candidates/" + id + "/report";
        assertThat(page(admin, PAGE)).contains(delete).doesNotContain(down);
        give("votec-one", 100);
        report("votec-one", id);
        press(admin, id, "close");
        assertThat(page(admin, PAGE)).contains(down).doesNotContain(delete);
        assertThat(press(admin, id, "report")).contains("삭제했습니다.");
        assertThat(points("votec-one")).isEqualTo(100);
    }

    @Test
    void takingAClosedOneDownPaysItsReportersBackWithinTheirDays() throws Exception {
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        for (var member : new String[]{"votec-one", "votec-two", "votec-three"}) {
            give(member, 100);
            report(member, id);
        }
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE hidden = TRUE")).as("by the reports").isEqualTo(1);
        jdbcTemplate.update("UPDATE board_reports SET created_at = ? WHERE target_type = 'VOTE' AND reporter_id = ?",
                Timestamp.from(Instant.now().minus(8, ChronoUnit.DAYS)), id("votec-one"));
        var admin = admin();
        assertThat(press(admin, id, "close")).as("left closed").contains("비밀로 닫았습니다.");
        assertThat(press(admin, id, "report")).contains("삭제했습니다.");
        assertThat(points("votec-one")).as("too late").isZero();
        assertThat(points("votec-two")).isEqualTo(100);
        assertThat(points("votec-three")).isEqualTo(100);
        assertThat(status(id)).isEqualTo("REMOVED");
    }

    private void closedOnReports(long candidate, boolean closed, int answer) throws Exception {
        long report = number("SELECT max(id) FROM board_reports WHERE target_type = 'VOTE' AND target_id = ?", candidate);
        assertThat(sendJson("PUT", "/api/admin/reports/" + report + "/closed", "vote-admin", PASSWORD, "{\"closed\":" + closed + "}")
                .statusCode()).isEqualTo(answer);
    }

    @Test
    void theReportsScreenClosesAndOpensAndOldReportsDoNotCloseAgain() throws Exception {
        var admin = admin();
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        for (var member : new String[]{"votec-one", "votec-two"}) {
            give(member, 100);
            report(member, id);
        }
        assertThat(page(admin, "/admin/reports")).satisfies(TextOrder.inOrder("다음 vs", ">비밀로 닫기</button>", ">삭제</button>", ">조치 불필요</button>"))
                .doesNotContain("비밀로 두기");
        closedOnReports(id, true, 200);
        assertThat(page(browser(), PAGE)).doesNotContain("공랭쿨러");
        var row = page(admin, "/admin/reports?status=done").split("class=\"report-row ")[1];
        assertThat(row).as("the newest of all reports done").satisfies(TextOrder.inOrder(">비밀</span>", "공랭쿨러 vs 수랭", "처리 완료", ">다시 열기</button>", ">삭제</button>"))
                .doesNotContain(">조치 불필요</button>");

        closedOnReports(id, false, 200);
        assertThat(number("SELECT count(*) FROM board_reports WHERE target_type = 'VOTE' AND target_id = ? AND status = 'NO_ACTION'", id)).isEqualTo(2);
        give("votec-three", 100);
        assertThat(report("votec-three", id)).as("the third, but the first two are over").contains("공랭쿨러 vs 수랭");
        press(admin, id, "report");
        assertThat(points("votec-three")).isEqualTo(100);
        assertThat(points("votec-one")).as("nothing was in it").isZero();
        closedOnReports(id, true, 409);
    }

    @Test
    void onesItsReportsClosedAreToBeLookedAt() throws Exception {
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        for (var member : new String[]{"votec-one", "votec-two", "votec-three"}) {
            give(member, 100);
            report(member, id);
        }
        var admin = admin();
        assertThat(page(admin, "/admin/reports")).satisfies(TextOrder.inOrder(">비밀</span>", ">다시 열기</button>", ">비밀로 두기</button>", ">삭제</button>"));
        closedOnReports(id, true, 200);
        assertThat(page(admin, "/admin/reports?status=done")).contains("다시 열기").doesNotContain("비밀로 두기");
    }

    /** Frozen: no question of the stock in its place, no points either way, and it goes on when opened. */
    @Test
    void aHungOneIsFrozenAndGoesOnWhenOpened() throws Exception {
        long id = addWithPhoto();
        hang(id);
        vote(member("votec-one"), "A");
        long vote = number("SELECT max(id) FROM daily_votes");
        var admin = admin();
        assertThat(press(admin, id, "close")).contains(LOCK, ">공랭쿨러<", ">100%<", ">1명<", ">다시 열기</button>", "닫힌올린이");
        assertThat(page(browser(), PAGE)).contains("비밀로 닫힌 vs입니다.").doesNotContain("공랭쿨러", "닫힌올린이", "vote-pick", "/photos/");
        assertThat(page(member("votec-author"), PAGE)).contains(LOCK, ">공랭쿨러<").doesNotContain("다시 열기", "vote-pick");
        assertThat(points("votec-author")).isEqualTo(150);
        assertThat(points("votec-one")).as("its 2 and 10").isEqualTo(12);
        picker.nightly();
        assertThat(number("SELECT max(id) FROM daily_votes")).isEqualTo(vote);

        press(admin, id, "open");
        assertThat(vote(member("votec-two"), "B")).contains(">50%<", ">2명<");
        assertThat(points("votec-author")).isEqualTo(150);
    }

    @Test
    void aHungOneStaysClosedAmongThePastOnesUntilOpened() throws Exception {
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        hang(id);
        var admin = admin();
        press(admin, id, "close");
        jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?", java.sql.Date.valueOf(today().minusDays(7)));
        picker.nightly();
        assertThat(page(browser(), PAGE)).contains("비밀로 닫힌 vs</p>", "vote-pick").doesNotContain("공랭쿨러");
        assertThat(page(admin, PAGE)).contains(">공랭쿨러</span>", "공랭쿨러 vs 수랭 다시 열기", "지난 vs를 삭제할까요?");
        assertThat(press(admin, id, "open")).contains("다시 열었습니다.");
        assertThat(page(browser(), PAGE)).contains(">공랭쿨러</span>").doesNotContain("비밀로 닫힌 vs");
        assertThat(press(admin, id, "report")).as("over").contains("이미 걸렸거나 없어진 vs");

        jdbcTemplate.update("UPDATE daily_vote_candidates SET hidden = TRUE");
        jdbcTemplate.update("UPDATE daily_votes SET hidden = TRUE WHERE candidate_id = ?", id);
        press(admin, id, "report");
        assertThat(number("SELECT count(*) FROM daily_votes")).as("only the one of now").isEqualTo(1);
        assertThat(points("votec-author")).as("its days are over").isEqualTo(100);
    }

    @Test
    void aClosedVoteStaysSecretWhenItsMemberIsPurged() throws Exception {
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        hang(id);
        press(admin(), id, "close");
        transactions.executeWithoutResult(status -> cleaner.clean(id("votec-author")));
        assertThat(page(browser(), PAGE)).contains("비밀로 닫힌 vs입니다.").doesNotContain("공랭쿨러");
        assertThat(page(admin(), PAGE)).contains(">공랭쿨러<").doesNotContain("다시 열기");
    }

    @Test
    void aClosedOneIsNotHung() throws Exception {
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        jdbcTemplate.update("UPDATE daily_vote_candidates SET recommends = 3, hidden = TRUE");
        jdbcTemplate.update("DELETE FROM daily_votes");
        picker.nightly();
        assertThat(status(id)).isEqualTo("WAITING");
        assertThat(add(member("votec-one"), "수랭", "공랭쿨러")).contains("같은 vs가 이미 있습니다.");
    }

    @Test
    void oneNotHungInItsTimeIsMissedWithItsPhotoAndOnlyTheNumberOfRecommends() throws Exception {
        long id = addWithPhoto();
        recommend("votec-one", id, true);
        give("votec-two", 100);
        report("votec-two", id);
        waitedFor(id, 69);
        picker.purge();
        assertThat(status(id)).isEqualTo("WAITING");
        waitedFor(id, 71);
        picker.purge();
        picker.purge();
        assertThat(status(id)).isEqualTo("MISSED");
        assertThat(points("votec-two")).as("nothing back").isZero();
        assertThat(number("SELECT count(*) FROM daily_vote_marks")).isZero();

        assertThat(page(browser(), PAGE)).contains("href=\"" + PAGE + "?missed=true\"", "추천 많은 순").doesNotContain("공랭쿨러 vs 수랭");
        assertThat(page(member("votec-one"), PAGE + "?missed=true")).satisfies(TextOrder.inOrder("최근 순", "공랭쿨러 vs 수랭", "닫힌올린이"))
                .contains("공랭쿨러 사진", ">추천 1<").doesNotContain("vote-new-row", "공랭쿨러 vs 수랭 신고", "/recommend\"");
        assertThat(recommend("votec-one", id, true)).contains("이미 걸렸거나 없어진 vs");
        assertThat(report("votec-one", id)).contains("이미 걸렸거나 없어진 vs");
        assertThat(add(member("votec-three"), "공랭쿨러", "수랭")).as("the same again").contains("vs를 올렸습니다.");

        assertThat(send(member("votec-author"), PAGE + "/candidates/" + id + "/delete", Map.of("missed", "true")))
                .contains("vs를 지웠습니다.", "미진행 vs가 없습니다.");
        assertThat(number("SELECT count(*) FROM daily_vote_photos")).isZero();
    }

    @Test
    void aClosedOneStaysClosedWhenItIsMissed() throws Exception {
        add(member("votec-author"), "공랭쿨러", "수랭");
        long id = candidate("공랭쿨러");
        var admin = admin();
        press(admin, id, "close");
        waitedFor(id, 71);
        picker.purge();
        var missed = PAGE + "?missed=true";
        assertThat(page(browser(), missed)).contains("미진행 vs가 없습니다.").doesNotContain("공랭쿨러");
        assertThat(page(member("votec-author"), missed)).contains(LOCK, "공랭쿨러 vs 수랭", ">삭제</button>");
        assertThat(send(admin, PAGE + "/candidates/" + id + "/open", Map.of("missed", "true"))).contains("다시 열었습니다.", "최근 순", ">비밀로</button>");
        assertThat(page(browser(), missed)).contains("공랭쿨러 vs 수랭");
        assertThat(send(admin, PAGE + "/candidates/" + id + "/report", Map.of("missed", "true"))).contains("삭제했습니다.", "미진행 vs가 없습니다.");
    }
}
