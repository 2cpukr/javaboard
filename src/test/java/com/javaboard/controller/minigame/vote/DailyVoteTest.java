package com.javaboard.controller.minigame.vote;

import com.javaboard.service.minigame.vote.DailyVotePicker;
import com.javaboard.service.minigame.vote.DailyVoteSettings;
import com.javaboard.service.posting.NewMemberSettings;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.support.TextOrder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The daily vote (minigame.vote.*): off by default, one vote a member and day with its points, candidates with their
 * limits, the pick at midnight and what it pays, and candidates taken down by reports. Usernames start with "vote-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DailyVoteTest extends DailyVoteWebTest {

    @Autowired
    private DailyVoteSettings settings;

    @BeforeAll
    void seed() {
        members(Map.of("vote-author", "한표올린이", "vote-one", "한표하나", "vote-two", "한표둘", "vote-three", "한표셋",
                "vote-four", "한표넷"));
        open();
    }

    @Test
    void offByDefaultHidesThePageAndTheIconBeforeAttendance() throws Exception {
        var member = member("vote-one");
        set("attendance.enabled", "true");
        try {
            assertThat(page(member, "/attendance")).satisfies(TextOrder.inOrder("id=\"quick-icons\"", "data-game=\"vote\"", "id=\"attendance-link\""));
            set(DailyVoteSettings.ENABLED_KEY, "false");
            assertThat(get(browser(), PAGE).statusCode()).isEqualTo(404);
            assertThat(page(member, "/attendance")).doesNotContain("data-game=\"vote\"");
        } finally {
            set(DailyVoteSettings.ENABLED_KEY, "true");
        }
    }

    @Test
    void aMemberVotesOnceForPointsAndOnlyThenSeesTheResult() throws Exception {
        assertThat(page(browser(), PAGE)).contains(today().getMonthValue() + "월 " + today().getDayOfMonth() + "일 ~ ", "vote-pick", "아직 vs가 없습니다")
                .doesNotContain("vote-result", "vote-new-row");
        var one = member("vote-one");
        assertThat(vote(one, "A")).contains("vote-result", "is-mine", ">100%<", ">1명<");
        assertThat(points("vote-one")).isEqualTo(2);
        assertThat(vote(one, "B")).contains("이미 골랐습니다.", ">1명<");
        assertThat(points("vote-one")).isEqualTo(2);
        assertThat(vote(member("vote-two"), "B")).contains(">50%<", ">2명<");
        assertThat(send(member("vote-three"), PAGE, Map.of("vote", 0, "choice", "A"))).contains("vs가 바뀌었습니다");
    }

    @Test
    void votesSentInParallelCountOnce() throws Exception {
        var one = member("vote-one");
        page(one, PAGE);
        long vote = number("SELECT max(id) FROM daily_votes");
        // Signed in four times: the same member in as many browsers.
        var presses = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 4; i++) {
            var browser = member("vote-one");
            presses.add(() -> submitForm(browser, PAGE, PAGE, Map.of("vote", vote, "choice", "A")).statusCode());
        }
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (var answer : pool.invokeAll(presses)) {
                assertThat(answer.get()).isEqualTo(302);
            }
        }
        assertThat(number("SELECT votes_a FROM daily_votes WHERE id = ?", vote)).isEqualTo(1);
        assertThat(points("vote-one")).isEqualTo(2);
    }

    @Test
    void candidatesFollowTheRules() throws Exception {
        var author = member("vote-author");
        assertThat(add(author, "공랭", "")).contains("두 칸을 모두 적어 주세요.");
        assertThat(add(author, "공랭", "공랭")).contains("서로 다른 둘을 적어 주세요.");
        assertThat(add(author, "spam.com", "수랭")).contains("링크는 넣을 수 없습니다.", "value=\"수랭\"");
        assertThat(page(author, PAGE)).contains("id=\"vote-new\"").doesNotContain("write-wait");
        assertThat(add(author, "공랭", "수랭")).contains("vs를 올렸습니다.", "공랭 vs 수랭", "한표올린이", "삭제")
                .satisfies(TextOrder.inOrder("write-wait", "vs는 7일에 하나만 올릴 수 있습니다.", "부터</b>", "다시 올릴 수 있습니다."));
        assertThat(page(author, PAGE + "?missed=true")).doesNotContain("write-wait");
        assertThat(add(author, "산", "바다")).contains("vs는 7일에 하나만 올릴 수 있습니다.");
        assertThat(add(member("vote-one"), "수랭", "공랭")).contains("같은 vs가 이미 있습니다.");
        assertThat(page(browser(), PAGE)).contains("공랭 vs 수랭").doesNotContain(">신고</button>", ">삭제</button>");

        long id = candidate("공랭");
        assertThat(send(member("vote-one"), PAGE + "/candidates/" + id + "/delete", Map.of())).contains("이미 걸렸거나 없어진 vs");
        assertThat(send(author, PAGE + "/candidates/" + id + "/delete", Map.of())).contains("vs를 지웠습니다.")
                .doesNotContain("공랭 vs 수랭", "write-wait");
        assertThat(number("SELECT count(*) FROM member_audit_logs WHERE action = 'DAILY_VOTE_DELETE' AND detail LIKE ?", "%id=" + id + "%"))
                .isEqualTo(1);
    }

    @Test
    void newMembersOnlyVote() throws Exception {
        set(NewMemberSettings.DAYS_KEY, "7");
        try {
            assertThat(page(member("vote-one"), PAGE)).contains("write-wait", "가입하고 7일이 지나면 올릴 수 있습니다.", "부터</b>");
            assertThat(page(browser(), PAGE)).doesNotContain("write-wait");
            assertThat(add(member("vote-one"), "공랭", "수랭")).contains("가입하고 7일이 지나면 올릴 수 있습니다.");
            assertThat(number("SELECT count(*) FROM daily_vote_candidates")).isZero();
            jdbcTemplate.update("INSERT INTO daily_vote_candidates (author_id, choice_a, choice_b, status, recommends, reports, edits, hidden, created_at) "
                    + "VALUES (?, '산', '바다', 'WAITING', 0, 0, 0, FALSE, ?)", id("vote-author"), java.sql.Timestamp.from(Instant.now()));
            assertThat(recommend("vote-one", candidate("산"), true)).contains("가입하고 7일이 지나면 할 수 있습니다.");
            assertThat(vote(member("vote-one"), "A")).contains("vote-result");
        } finally {
            set(NewMemberSettings.DAYS_KEY, "0");
        }
    }

    /** User decision 2026-12-28. */
    @Test
    void tenRecommendsHangTenReportsCloseAndOneRecommendADayByDefault() {
        assertThat(settings.siteSettings()).extracting(SiteSettingDefinition::key, SiteSettingDefinition::defaultValue)
                .contains(tuple(DailyVoteSettings.MIN_RECOMMENDS_KEY, "10"), tuple(DailyVoteSettings.REPORTS_KEY, "10"),
                        tuple(DailyVoteSettings.DAILY_RECOMMENDS_KEY, "1"));
    }

    @Test
    void recommendsAreLimitedAndTakenBack() throws Exception {
        add(member("vote-author"), "공랭", "수랭");
        add(member("vote-two"), "산", "바다");
        long first = candidate("공랭");
        long second = candidate("산");
        assertThat(recommend("vote-author", first, true)).contains("내 vs는 추천할 수 없습니다.");
        assertThat(recommend("vote-one", second, true)).satisfies(TextOrder.inOrder("산 vs 바다", "공랭 vs 수랭"))
                .contains("aria-pressed=\"true\"", ">추천 1</span>", ">추천 0</span>", "다음 vs").doesNotContain("후보");
        recommend("vote-one", second, true);
        assertThat(number("SELECT recommends FROM daily_vote_candidates WHERE id = ?", second)).isEqualTo(1);
        set(DailyVoteSettings.DAILY_RECOMMENDS_KEY, "1");
        try {
            assertThat(recommend("vote-one", first, true)).contains("data-toast>추천은 하루에 1번까지 할 수 있습니다.");
            recommend("vote-one", second, false);
            assertThat(number("SELECT recommends FROM daily_vote_candidates WHERE id = ?", second)).isZero();
            assertThat(recommend("vote-one", first, true)).doesNotContain("data-toast>");
        } finally {
            set(DailyVoteSettings.DAILY_RECOMMENDS_KEY, "3");
        }
    }

    @Test
    void theOlderOfTwoWithAsManyRecommendsComesFirst() throws Exception {
        set(DailyVoteSettings.MIN_RECOMMENDS_KEY, "1");
        try {
            add(member("vote-author"), "공랭", "수랭");
            add(member("vote-two"), "산", "바다");
            recommend("vote-one", candidate("산"), true);
            assertThat(recommend("vote-one", candidate("공랭"), true)).satisfies(TextOrder.inOrder("공랭 vs 수랭", "산 vs 바다"));
            jdbcTemplate.update("DELETE FROM daily_votes");
            picker.nightly();
            assertThat(number("SELECT count(*) FROM daily_votes WHERE candidate_id = ?", candidate("공랭"))).isEqualTo(1);
        } finally {
            set(DailyVoteSettings.MIN_RECOMMENDS_KEY, "3");
        }
    }

    @Test
    void theRulesTellTheSettingsOfTheSite() throws Exception {
        set(DailyVoteSettings.MIN_RECOMMENDS_KEY, "10");
        set(DailyVoteSettings.DAILY_RECOMMENDS_KEY, "4");
        set(NewMemberSettings.DAYS_KEY, "5");
        try {
            assertThat(page(browser(), PAGE)).satisfies(TextOrder.inOrder("투표 방법", "vs 1개에 한번 선택하면 2점을 받습니다.",
                    "추천을 10개 이상 받은 vs가 추천이 많거나 오래된 순서로 7일마다 밤 12시에 변경됩니다.",
                    "내가 올린 vs가 선택되면, 100포인트를 받습니다.", "사진까지 올렸으면 150포인트를 받습니다.", "선택된 vs를 추천한 선착순 5명은 10점, 나머지는 2점을 받습니다.",
                    "추천은 하루에 4번까지", "가입하고 5일이 지나면"));
        } finally {
            set(DailyVoteSettings.MIN_RECOMMENDS_KEY, "3");
            set(DailyVoteSettings.DAILY_RECOMMENDS_KEY, "3");
            set(NewMemberSettings.DAYS_KEY, "0");
        }
    }

    @Test
    void theMostRecommendedIsHungAndItsMembersArePaid() throws Exception {
        set(DailyVoteSettings.RECOMMENDERS_KEY, "2");
        try {
            add(member("vote-author"), "공랭", "수랭");
            long id = candidate("공랭");
            for (var member : new String[]{"vote-three", "vote-one"}) {
                recommend(member, id, true);
            }
            jdbcTemplate.update("DELETE FROM daily_votes");
            page(browser(), PAGE + "?page=1&a");
            assertThat(number("SELECT count(*) FROM daily_votes WHERE candidate_id IS NOT NULL")).as("too few recommends").isZero();
            assertThat(recommend("vote-two", id, true)).contains("<b>다음</b>");

            jdbcTemplate.update("DELETE FROM daily_votes");
            picker.nightly();
            picker.nightly();
            assertThat(number("SELECT count(*) FROM daily_votes WHERE candidate_id = ?", id)).isEqualTo(1);
            assertThat(points("vote-author")).isEqualTo(100);
            assertThat(points("vote-three")).as("first two only").isEqualTo(10);
            assertThat(points("vote-one")).isEqualTo(10);
            assertThat(points("vote-two")).as("the others too").isEqualTo(2);
            jdbcTemplate.update("UPDATE daily_vote_candidates SET closed_at = ?", java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.DAYS)));
            picker.nightly();
            assertThat(number("SELECT count(*) FROM daily_vote_marks WHERE candidate_id = ?", id)).as("its day over").isZero();
            assertThat(page(member("vote-one"), PAGE)).contains("지금 걸린 vs 신고").doesNotContain("공랭 vs 수랭");
            assertThat(page(member("vote-author"), PAGE)).doesNotContain("지금 걸린 vs 신고");
            assertThat(add(member("vote-author"), "산", "바다")).contains("vs는 7일에 하나만 올릴 수 있습니다.");
        } finally {
            set(DailyVoteSettings.RECOMMENDERS_KEY, "5");
        }
    }

    @Test
    void reportsCloseACandidateAlsoWhenItIsTodaysAndNothingElseChanges() throws Exception {
        set(DailyVoteSettings.REPORT_POINTS_KEY, "0");
        try {
            add(member("vote-author"), "공랭", "수랭");
            long id = candidate("공랭");
            jdbcTemplate.update("UPDATE daily_vote_candidates SET recommends = 3 WHERE id = ?", id);
            jdbcTemplate.update("DELETE FROM daily_votes");
            assertThat(vote(member("vote-four"), "A")).contains("vote-result", "공랭", "data-confirm=\"지금 걸린 vs를 신고할까요?\"");

            assertThat(report("vote-author", id)).contains("내 vs는 신고할 수 없습니다.");
            assertThat(report("vote-one", id)).contains("신고했습니다.");
            assertThat(report("vote-one", id)).contains("이미 신고했습니다.");
            report("vote-two", id);
            assertThat(report("vote-three", id)).as("not told that this closed it").contains("신고했습니다.", "비밀로 닫힌 vs입니다.")
                    .doesNotContain(">공랭<", "vote-pick", "vote-result", "한표올린이");

            assertThat(page(member("vote-four"), PAGE)).as("also to who voted").contains("비밀로 닫힌 vs입니다.").doesNotContain(">공랭<", ">1명<");
            assertThat(vote(member("vote-one"), "B")).contains("data-toast>비밀로 닫힌 vs입니다.");
            assertThat(number("SELECT votes_a + votes_b FROM daily_votes WHERE candidate_id = ?", id)).isEqualTo(1);
            assertThat(points("vote-four")).isEqualTo(2);
            assertThat(points("vote-author")).as("what it was hung for stays").isEqualTo(100);
        } finally {
            set(DailyVoteSettings.REPORT_POINTS_KEY, "100");
        }
    }

    @Test
    void aReportCostsPointsAndWhatWasGivenForACandidateTakenDownGoesBack() throws Exception {
        add(member("vote-author"), "공랭", "수랭");
        long id = candidate("공랭");
        for (var member : new String[]{"vote-one", "vote-two", "vote-three"}) {
            recommend(member, id, true);
        }
        jdbcTemplate.update("DELETE FROM daily_votes");
        picker.nightly();
        assertThat(points("vote-author")).isEqualTo(100);
        assertThat(report("vote-four", id)).contains("포인트가 부족합니다.");
        assertThat(number("SELECT reports FROM daily_vote_candidates WHERE id = ?", id)).as("not reported").isZero();
        give("vote-four", 150);
        give("vote-one", 150);
        assertThat(page(member("vote-four"), PAGE)).contains("지금 걸린 vs를 신고할까요? 100점을 냅니다. 7일 안에 삭제되지 않으면 돌려받지 못합니다.",
                "신고하면 100점을 내고, 7일 안에 그 vs가 삭제되면 돌려받습니다.");
        report("vote-four", id);
        assertThat(points("vote-four")).isEqualTo(50);
        report("vote-one", id);
        assertThat(points("vote-one")).isEqualTo(50);

        takeDown(id);
        assertThat(points("vote-four")).as("its own back").isEqualTo(150);
        assertThat(points("vote-one")).as("its own back, less the 10 for recommending").isEqualTo(140);
        assertThat(points("vote-author")).isZero();
        assertThat(points("vote-two")).isZero();
        assertThat(points("vote-three")).isZero();
    }

    @Test
    void aReportCountsForItsDaysOnly() throws Exception {
        add(member("vote-author"), "공랭", "수랭");
        long id = candidate("공랭");
        for (var member : new String[]{"vote-one", "vote-two", "vote-three", "vote-four"}) {
            give(member, 100);
        }
        report("vote-one", id);
        jdbcTemplate.update("UPDATE board_reports SET created_at = ? WHERE target_type = 'VOTE'", java.sql.Timestamp.from(Instant.now().minus(8, ChronoUnit.DAYS)));
        report("vote-two", id);
        assertThat(report("vote-three", id)).as("the first is over").contains("신고했습니다.");
        assertThat(report("vote-one", id)).as("not a second time").contains("이미 신고했습니다.");
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE hidden = TRUE")).isZero();
        report("vote-four", id);
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE hidden = TRUE")).isEqualTo(1);
        assertThat(points("vote-two")).as("closed, not taken down").isZero();
        takeDown(id);
        assertThat(points("vote-one")).as("too late for its own").isZero();
        assertThat(points("vote-two")).isEqualTo(100);
        assertThat(points("vote-three")).isEqualTo(100);
    }

    @Test
    void anAdministratorOfReportsTakesACandidateDownAtOnce() throws Exception {
        makeAdmin();
        var admin = browser();
        login(admin, "vote-admin", PASSWORD);
        add(member("vote-author"), "공랭", "수랭");
        long id = candidate("공랭");
        give("vote-one", 100);
        report("vote-one", id);
        assertThat(page(admin, PAGE)).contains("data-confirm=\"이 vs를 삭제할까요?\"", ">삭제</button>").doesNotContain(">신고</button>");
        assertThat(page(member("vote-two"), PAGE)).contains(">신고</button>").doesNotContain(">삭제</button>");

        jdbcTemplate.update("UPDATE daily_vote_candidates SET recommends = 3");
        jdbcTemplate.update("DELETE FROM daily_votes");
        assertThat(page(admin, PAGE)).contains("지금 걸린 vs를 삭제할까요? 다른 질문으로 바뀝니다.");
        assertThat(send(admin, PAGE + "/candidates/" + id + "/report", Map.of())).contains("삭제했습니다.")
                .doesNotContain(">공랭<", ">삭제</button>");
        assertThat(points("vote-one")).isEqualTo(100);
        assertThat(lastAudit("DAILY_VOTE_ADMIN_REMOVE")).containsEntry("target_id", String.valueOf(id));
    }

    private void takeDown(long candidate) throws Exception {
        makeAdmin();
        var admin = browser();
        login(admin, "vote-admin", PASSWORD);
        assertThat(send(admin, PAGE + "/candidates/" + candidate + "/report", Map.of())).contains("삭제했습니다.");
    }

    private long reported(long candidate) {
        return number("SELECT max(id) FROM board_reports WHERE target_type = 'VOTE' AND target_id = ?", candidate);
    }

    private void handle(long report, String status) throws Exception {
        assertThat(sendJson("PUT", "/api/admin/reports/" + report + "/status", "vote-admin", PASSWORD,
                "{\"status\":\"" + status + "\"}").statusCode()).isEqualTo(200);
    }

    @Test
    void reportedCandidatesAreOnTheReportsScreenAndTakenDownThere() throws Exception {
        makeAdmin();
        var admin = browser();
        login(admin, "vote-admin", PASSWORD);
        add(member("vote-author"), "공랭", "수랭");
        long id = candidate("공랭");
        give("vote-one", 100);
        give("vote-two", 100);
        report("vote-one", id);
        report("vote-two", id);
        assertThat(page(admin, "/admin/reports")).satisfies(TextOrder.inOrder("A vs B</span>", "다음 vs", "신고 2건", "공랭 vs 수랭",
                "올린 사람", "data-down=\"true\"", ">삭제</button>"));

        handle(reported(id), "NO_ACTION");
        assertThat(points("vote-one")).as("reported for nothing").isZero();
        give("vote-three", 100);
        assertThat(report("vote-one", id)).contains("이미 신고했습니다.");
        assertThat(report("vote-three", id)).as("the two are over").contains("신고했습니다.");

        handle(reported(id), "DONE");
        assertThat(page(browser(), PAGE)).doesNotContain("공랭 vs 수랭");
        assertThat(points("vote-three")).as("paid back").isEqualTo(100);
        assertThat(points("vote-one")).isZero();
        assertThat(lastAudit("DAILY_VOTE_ADMIN_REMOVE")).containsEntry("target_id", String.valueOf(id));
        assertThat(page(admin, "/admin/reports?status=done")).contains("공랭 vs 수랭", "(삭제됨)").doesNotContain(">삭제</button>");
    }

    @Test
    void falseReportsDoNotCountAndThoseThatCloseACandidateWaitForAnAdministrator() throws Exception {
        set(DailyVoteSettings.REPORT_POINTS_KEY, "0");
        makeAdmin();
        add(member("vote-author"), "공랭", "수랭");
        long id = candidate("공랭");
        try {
            report("vote-one", id);
            assertThat(sendJson("PUT", "/api/admin/reports/" + reported(id) + "/false", "vote-admin", PASSWORD,
                    "{\"falseReport\":true}").statusCode()).isEqualTo(200);
            report("vote-two", id);
            assertThat(report("vote-three", id)).contains("공랭 vs 수랭");
            assertThat(report("vote-four", id)).doesNotContain("공랭 vs 수랭");
            assertThat(number("SELECT count(*) FROM board_reports WHERE target_type = 'VOTE' AND target_id = ? AND status = 'OPEN'", id))
                    .isEqualTo(4);
        } finally {
            set(DailyVoteSettings.REPORT_POINTS_KEY, "100");
        }
    }

    @Test
    void aCandidateItsMemberDeletesGivesReportersTheirsBackAndAPastVoteIsNotReported() throws Exception {
        add(member("vote-author"), "공랭", "수랭");
        long id = candidate("공랭");
        give("vote-one", 100);
        report("vote-one", id);
        assertThat(points("vote-one")).isZero();
        send(member("vote-author"), PAGE + "/candidates/" + id + "/delete", Map.of());
        assertThat(points("vote-one")).isEqualTo(100);

        add(member("vote-two"), "산", "바다");
        long past = candidate("산");
        jdbcTemplate.update("UPDATE daily_vote_candidates SET recommends = 3 WHERE id = ?", past);
        jdbcTemplate.update("DELETE FROM daily_votes");
        picker.nightly();
        jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?", java.sql.Date.valueOf(today().minusDays(7)));
        assertThat(report("vote-one", past)).contains("이미 걸렸거나 없어진 vs");
        assertThat(points("vote-one")).isEqualTo(100);
    }

    /** Design review PR 810, D07: a new start for the text, not for its reports. */
    @Test
    void aCandidateIsReplacedAtOnceUnlessItWasReported() throws Exception {
        var author = member("vote-author");
        add(author, "공랭", "수냉");
        assertThat(send(author, PAGE + "/candidates/" + candidate("공랭") + "/delete", Map.of())).contains("vs를 지웠습니다.");
        assertThat(add(author, "공랭", "수랭")).as("a slip of the pen put right").contains("공랭 vs 수랭");

        long id = candidate("공랭");
        give("vote-one", 100);
        report("vote-one", id);
        assertThat(send(author, PAGE + "/candidates/" + id + "/delete", Map.of())).contains("vs를 지웠습니다.")
                .doesNotContain("공랭 vs 수랭", "신고받");
        assertThat(points("vote-one")).as("paid back").isEqualTo(100);
        assertThat(add(author, "공랭", "수랭")).contains("vs는 7일에 하나만 올릴 수 있습니다.");
        jdbcTemplate.update("UPDATE daily_vote_candidates SET created_at = ?, closed_at = ?",
                java.sql.Timestamp.from(Instant.now().minus(8, ChronoUnit.DAYS)), java.sql.Timestamp.from(Instant.now().minus(8, ChronoUnit.DAYS)));
        assertThat(add(author, "산", "바다")).contains("산 vs 바다");
        picker.purge();
        assertThat(number("SELECT count(*) FROM daily_vote_candidates")).as("the deleted one goes after its week").isEqualTo(1);
    }

    /** One whose reports an administrator found nothing in was not reported, as far as this goes. */
    @Test
    void aCandidateWhoseReportsAreOverIsReplacedAtOnce() throws Exception {
        makeAdmin();
        var author = member("vote-author");
        add(author, "공랭", "수랭");
        long id = candidate("공랭");
        give("vote-one", 100);
        report("vote-one", id);
        handle(reported(id), "NO_ACTION");
        send(author, PAGE + "/candidates/" + id + "/delete", Map.of());
        assertThat(add(author, "산", "바다")).contains("산 vs 바다");
    }

    /** Down at midnight, on again in the morning: the choices of a vote that is over go then, not the next midnight. */
    @Test
    void whatMidnightWouldHaveDeletedIsDeletedWhenTheServerStarts() throws Exception {
        vote(member("vote-one"), "A");
        picker.purge();
        assertThat(number("SELECT count(*) FROM daily_vote_ballots")).as("still hung").isEqualTo(1);
        jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?", java.sql.Date.valueOf(today().minusDays(7)));
        set(DailyVoteSettings.ENABLED_KEY, "false");
        try {
            assertThat(DailyVotePicker.class.getMethod("purge").getAnnotation(EventListener.class).value())
                    .containsExactly(ApplicationReadyEvent.class);
            picker.purge();
            assertThat(number("SELECT count(*) FROM daily_vote_ballots")).isZero();
            assertThat(number("SELECT sum(votes_a) FROM daily_votes")).isEqualTo(1);
        } finally {
            set(DailyVoteSettings.ENABLED_KEY, "true");
        }
    }

    /** Design review PR 838, D08: whoever voted would be counted again, their choice being deleted. */
    @Test
    void aVoteThatIsOverDoesNotComeBackWhenItsDaysAreMadeLonger() throws Exception {
        var one = member("vote-one");
        try {
            // {days hung, the setting at the purge, the setting after it, off meanwhile}
            for (int[] order : new int[][]{{7, 7, 14, 1}, {7, 7, 14, 0}, {3, 1, 7, 1}}) {
                clear();
                set(DailyVoteSettings.DAYS_KEY, "7");
                vote(one, "A");
                hungSince(order[0]);
                set(DailyVoteSettings.ENABLED_KEY, String.valueOf(order[3] == 0));
                set(DailyVoteSettings.DAYS_KEY, String.valueOf(order[1]));
                // As at startup: the next one is not hung before somebody opens the page.
                picker.purge();
                set(DailyVoteSettings.DAYS_KEY, String.valueOf(order[2]));
                set(DailyVoteSettings.ENABLED_KEY, "true");
                assertThat(vote(one, "B")).as("in the next one").contains(">100%<", ">1명<");
                assertThat(jdbcTemplate.queryForList("SELECT votes_a FROM daily_votes ORDER BY id", Integer.class)).containsExactly(1, 0);
                assertThat(jdbcTemplate.queryForList("SELECT votes_b FROM daily_votes ORDER BY id", Integer.class)).containsExactly(0, 1);
            }
        } finally {
            set(DailyVoteSettings.DAYS_KEY, "7");
            set(DailyVoteSettings.ENABLED_KEY, "true");
        }
    }

    /** The days of one that still hangs may be changed as before, also after a purge. */
    @Test
    void theDaysOfTheVoteOfNowMayBeMadeLonger() throws Exception {
        var one = member("vote-one");
        vote(one, "A");
        hungSince(6);
        picker.purge();
        set(DailyVoteSettings.DAYS_KEY, "14");
        try {
            jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?", java.sql.Date.valueOf(today().minusDays(10)));
            assertThat(vote(one, "B")).contains("이미 골랐습니다.", ">1명<");
            assertThat(number("SELECT count(*) FROM daily_votes")).isEqualTo(1);
        } finally {
            set(DailyVoteSettings.DAYS_KEY, "7");
        }
    }

    @Test
    void todaysAndPastVotesNameTheirMemberUnlessFromTheStock() throws Exception {
        add(member("vote-author"), "공랭", "수랭");
        jdbcTemplate.update("UPDATE daily_vote_candidates SET recommends = 3");
        jdbcTemplate.update("DELETE FROM daily_votes");
        assertThat(page(browser(), PAGE)).containsPattern("id=\"vote-by\"[^>]*>한표올린이<");
        jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?", java.sql.Date.valueOf(today().minusDays(7)));
        assertThat(page(browser(), PAGE)).satisfies(TextOrder.inOrder(">지난 vs</h2>", ">수랭</span>", "한표올린이"))
                .containsPattern("id=\"vote-by\"[^>]*></span>");
        jdbcTemplate.update("UPDATE daily_vote_candidates SET closed_at = ?",
                java.sql.Timestamp.from(Instant.now().minus(200, ChronoUnit.DAYS)));
        picker.nightly();
        assertThat(page(browser(), PAGE)).as("as long as the past votes shown").contains("한표올린이");
    }

    /** The vote of now was hung, and paid for, that many days ago. */
    private void hungSince(int days) {
        var first = today().minusDays(days);
        jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?", java.sql.Date.valueOf(first));
        jdbcTemplate.update("UPDATE point_histories SET ref_id = REPLACE(ref_id, ?, ?) WHERE ref_type = 'DAILY_VOTE'",
                today() + ":", first + ":");
    }

    @Test
    void aVoteHangsForTheDaysOfTheSettingAndIsVotedInOnce() throws Exception {
        add(member("vote-author"), "공랭", "수랭");
        long id = candidate("공랭");
        jdbcTemplate.update("UPDATE daily_vote_candidates SET recommends = 3");
        jdbcTemplate.update("DELETE FROM daily_votes");
        assertThat(vote(member("vote-one"), "A")).contains("vote-result");
        hungSince(6);
        picker.nightly();
        assertThat(number("SELECT count(*) FROM daily_votes")).as("its last day").isEqualTo(1);
        assertThat(page(member("vote-one"), PAGE)).contains("vote-result", " ~ " + today().getMonthValue() + "월 " + today().getDayOfMonth() + "일");
        assertThat(points("vote-one")).isEqualTo(2);
        for (var member : new String[]{"vote-one", "vote-two", "vote-three"}) {
            give(member, 100);
            report(member, id);
        }
        assertThat(points("vote-author")).as("closed only").isEqualTo(100);
        takeDown(id);
        assertThat(points("vote-author")).as("taken down on its last day").isZero();
        assertThat(page(member("vote-one"), PAGE)).contains(" ~ " + today().getMonthValue() + "월 " + today().getDayOfMonth() + "일")
                .doesNotContain(">공랭<");

        set(DailyVoteSettings.DAYS_KEY, "1");
        try {
            assertThat(page(browser(), PAGE)).contains("매일 밤 12시에 변경됩니다.", " " + today().getMonthValue() + "월 " + today().getDayOfMonth() + "일</h1>");
            assertThat(number("SELECT count(*) FROM daily_votes")).isEqualTo(2);
        } finally {
            set(DailyVoteSettings.DAYS_KEY, "7");
        }
    }

    @Test
    void pastDaysKeepOnlyCounts() throws Exception {
        vote(member("vote-one"), "A");
        jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?, choice_a = '인텔', choice_b = 'AMD'", java.sql.Date.valueOf(today().minusDays(7)));
        add(member("vote-author"), "공랭", "수랭");
        jdbcTemplate.update("UPDATE daily_vote_candidates SET created_at = ?",
                java.sql.Timestamp.from(Instant.now().minus(71, ChronoUnit.DAYS)));
        picker.nightly();
        assertThat(number("SELECT count(*) FROM daily_vote_ballots")).isZero();
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE status = 'MISSED'")).as("never picked").isEqualTo(1);
        assertThat(page(member("vote-one"), PAGE)).containsPattern("vote-winner\">인텔</span> vs").contains(">100%<", "vote-pick");
    }
}
