package com.javaboard.controller.ranking;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.domain.point.PointReason;
import com.javaboard.domain.ranking.RankingPeriod;
import com.javaboard.dto.ranking.RankingView;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.service.ranking.RankingBuilder;
import com.javaboard.service.ranking.RankingSettings;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 회원순위: counted once for a period (here the current week, which the builder can count like any other), points
 * earned, posts and comments, ties sharing a place, secret posts and administrators left out; shown to signed-in
 * accounts only, on the web and in the app (visitors see the shortcut, which asks them to sign in); off when the shown
 * size is 0. Usernames start with "rank-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RankingTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private RankingBuilder builder;

    @Autowired
    private RankingSettings settings;

    @Autowired
    private ServiceTimeZone timeZone;

    @Autowired
    private PointHistoryRepository points;

    @Autowired
    private AdminUserRepository adminUsers;

    @BeforeAll
    void seed() throws Exception {
        siteSettings().set("point.enabled", "false");   // no sign-in points beside the ones given below
        members(Map.of("rank-a", "순위가", "rank-b", "순위나", "rank-c", "순위다", "rank-boss", "순위관리", "rank-back", "순위제자리"));
        Board board = board(openGroup("rank_group", "순위 그룹"), "rank_board", "순위 게시판", true);
        var a = confirmedMember("rank-a");
        var b = confirmedMember("rank-b");
        var c = confirmedMember("rank-c");
        var boss = confirmedMember("rank-boss");
        long first = write(a, board, "가 글1", "본문");
        write(a, board, "가 글2", "본문");
        write(b, board, "나 글", "본문");
        write(c, board, "다 글", "본문");
        long secret = write(c, board, "다 비밀글", "본문");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        write(boss, board, "관리자 글1", "본문");
        write(boss, board, "관리자 글2", "본문");
        write(boss, board, "관리자 글3", "본문");
        adminUsers.save(new AdminUser(userRepository.findByUsername("rank-boss").orElseThrow(), AdminRole.ADMIN));
        var path = "/boards/rank_board/" + first;
        submitForm(b, path, path + "/comments", Map.of("content", "나 댓글"));
        submitForm(b, path, path + "/comments", Map.of("content", "나 댓글2"));
        submitForm(b, path, path + "/comments", Map.of("content", "저절로 달린 안내"));
        jdbcTemplate.update("UPDATE article_comments SET is_note = TRUE WHERE content = '저절로 달린 안내'"); // not counted
        // Far more than any other class gives: the database is shared, and these members take the first places.
        give("rank-c", PointEntryType.EARN, 5_000_000);
        give("rank-c", PointEntryType.ADJUST, 3_000_000);
        give("rank-a", PointEntryType.EARN, 2_000_000);
        give("rank-a", PointEntryType.USE, -10_000_000);
        give("rank-b", PointEntryType.EARN, 4_000_000);
        give("rank-b", PointEntryType.CANCEL, -2_000_000);
        // Nothing earned: a question's reward held and given back, a mini game's bets and pay, a gift, a market refund.
        give("rank-back", PointEntryType.EARN, 10);
        give("rank-back", PointEntryType.USE, -10000, PointReason.QNA_HOLD);
        give("rank-back", PointEntryType.CANCEL, 10000, PointReason.QNA_HOLD);
        give("rank-back", PointEntryType.USE, -100, PointReason.ARTICLE_WRITE);
        give("rank-back", PointEntryType.CANCEL, 100, PointReason.ARTICLE_WRITE);
        give("rank-back", PointEntryType.USE, -1000, PointReason.MINIGAME);
        give("rank-back", PointEntryType.EARN, 3000, PointReason.MINIGAME);
        give("rank-back", PointEntryType.EARN, 5000, PointReason.GIFT_RECEIVE);
        give("rank-back", PointEntryType.EARN, 500, PointReason.MARKET_REFUND);
    }

    private void give(String username, PointEntryType type, long delta) {
        give(username, type, delta, PointReason.LOGIN);
    }

    private void give(String username, PointEntryType type, long delta, PointReason reason) {
        var user = userRepository.findByUsername(username).orElseThrow();
        points.save(new PointHistory(user, type, delta, 0, 0, "순위 시험", reason, null, null, null));
    }

    private LocalDate thisWeek() {
        return RankingPeriod.WEEK.lastStart(LocalDate.now(timeZone.zone())).plusWeeks(1);
    }

    private void size(int value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(value),
                RankingSettings.SIZE_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(RankingSettings.SIZE_KEY));
    }

    private static String between(String page, String from, String to) {
        int start = page.indexOf(from);
        int end = to == null ? page.length() : page.indexOf(to);
        assertThat(start).as(from).isNotNegative();
        return page.substring(start, end);
    }

    @Test
    void aPeriodIsCountedOnceAndShownToMembers() throws Exception {
        size(100);   // other classes' members may come first
        builder.count(RankingPeriod.WEEK, thisWeek());
        assertThat(builder.count(RankingPeriod.WEEK, thisWeek())).as("once").isFalse();

        var page = page(confirmedMember("rank-a"), "/rankings");
        assertThat(page).contains("id=\"ranking-dates\"", days(thisWeek()), "id=\"ranking-link\"", "id=\"ranking-week\"")
                .doesNotContain("순위에 오른 회원이 없습니다");
        // The shortcut is closed: an open <a> makes the browser copy its box into the menu below.
        assertThat(page).containsPattern("<span>회원순위</span>\\s*</a>");
        assertThat(between(page, "id=\"ranking-points\"", "id=\"ranking-articles\""))
                // The first with a picture's place (the first letter, no icon here), the next ones as rows with a tie.
                .satisfies(inOrder("my-face-letter", ">순<", "포인트 1위", "순위다", "8,000,000점",
                        "data-rank=\"2\"", "place-mark", "2,000,000점", "data-rank=\"2\"", "2,000,000점"));
        assertThat(between(page, "id=\"ranking-comments\"", null)).contains("순위나", "2개");

        // Other test classes share the database, so the places are checked for this class's members only.
        var app = appCall("GET", "/api/v1/rankings?period=week", appToken("rank-b", PASSWORD), null);
        assertThat(app.statusCode()).as(app.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(app.body(), "$.from")).isEqualTo(thisWeek().toString());
        var points = places(app.body(), "points");
        assertThat(points.get("순위다")).as("earned and granted").containsExactly(1, 8_000_000);
        assertThat(points.get("순위나")).as("earned less taken back").containsExactly(2, 2_000_000);
        assertThat(points.get("순위가")).as("spending does not count; a tie shares the place").containsExactly(2, 2_000_000);
        assertThat(points.get("순위제자리").get(1)).as("what comes back or is won or given is not earned").isEqualTo(10);
        var posts = places(app.body(), "articles");
        assertThat(posts).doesNotContainKey("순위관리");
        assertThat(posts.get("순위가").get(1)).isEqualTo(2);
        assertThat(posts.get("순위다")).as("the secret post left out; a tie with 나").isEqualTo(posts.get("순위나"));
        assertThat(posts.get("순위가").get(0)).isLessThan(posts.get("순위나").get(0));
        assertThat(places(app.body(), "comments").get("순위나").get(1)).isEqualTo(2);
        size(RankingSettings.DEFAULT_SIZE);
    }

    /** A period nobody scored in says so once, not in each list; so does one not counted yet. */
    @Test
    void anEmptyPeriodIsOneLine() {
        var none = java.util.stream.Stream.of("points", "articles", "comments")
                .map(category -> new RankingView.Board(category, "포인트", "점", List.of())).toList();
        assertThat(new RankingView("month", "지난달", "2026-11-01", "2026-11-30", none))
                .satisfies(view -> assertThat(view.nobody()).isTrue())
                .satisfies(view -> assertThat(view.dates()).isEqualTo("11월 1일 ~ 11월 30일"));
        assertThat(new RankingView("month", "지난달", null, null, none).dates()).isNull();
    }

    @Test
    void aPeriodNotCountedYetSaysSo() throws Exception {
        jdbcTemplate.update("DELETE FROM member_ranking_periods WHERE period_type = 'MONTH'");
        assertThat(page(confirmedMember("rank-b"), "/rankings?period=month"))
                .contains("id=\"ranking-pending\"", "id=\"ranking-month\"").doesNotContain("ranking-lists", "ranking-picks");
    }

    private static String days(LocalDate monday) {
        var sunday = monday.plusDays(6);
        return "%d월 %d일 ~ %d월 %d일".formatted(monday.getMonthValue(), monday.getDayOfMonth(), sunday.getMonthValue(),
                sunday.getDayOfMonth());
    }

    /** Name → [place, score] of one list in the app's answer. */
    private static Map<String, List<Integer>> places(String json, String category) {
        List<Map<String, Object>> rows = JsonPath.read(json, "$.boards[?(@.category == '" + category + "')].places[*]");
        var byName = new java.util.HashMap<String, List<Integer>>();
        rows.forEach(row -> byName.put((String) row.get("name"),
                List.of(((Number) row.get("rank")).intValue(), ((Number) row.get("score")).intValue())));
        return byName;
    }

    /** Every visitor's page shows the shortcut (user decision), so pressing it is not logged as a refused request. */
    @Test
    void theShortcutLeadsAVisitorThroughTheSignInToTheRankings() throws Exception {
        var visitor = browser();
        assertThat(page(visitor, "/")).contains("id=\"ranking-link\" href=\"/rankings\"");
        long refused = refusedRequests();
        var signIn = location(get(visitor, "/rankings"));
        assertThat(signIn).isEqualTo("/login?next=/rankings");
        assertThat(refusedRequests()).isEqualTo(refused);
        get(visitor, "/my");
        assertThat(refusedRequests()).as("a member's own page is logged").isEqualTo(refused + 1);

        assertThat(location(submitLogin(visitor, signIn, "rank-b", PASSWORD))).isEqualTo("/rankings");
        assertThat(page(visitor, "/rankings")).contains("id=\"ranking-week\"");

        assertThat(appCall("GET", "/api/v1/rankings", null, null).statusCode()).isEqualTo(401);
    }

    private long refusedRequests() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs WHERE action = 'ACCESS_DENIED'", Long.class);
    }

    @Test
    void aSizeOfZeroTurnsTheRankingsOff() throws Exception {
        size(0);
        try {
            var member = confirmedMember("rank-c");
            assertThat(get(member, "/rankings").statusCode()).isEqualTo(404);
            assertThat(page(member, "/")).doesNotContain("id=\"ranking-link\"");
            assertThat(page(browser(), "/")).doesNotContain("id=\"ranking-link\"");
            assertThat(appCall("GET", "/api/v1/rankings", appToken("rank-c", PASSWORD), null).statusCode()).isEqualTo(404);
        } finally {
            size(RankingSettings.DEFAULT_SIZE);
        }
    }

    @Test
    void onlyTheLatestPeriodIsKept() {
        var old = thisWeek().minusMonths(3).withDayOfMonth(1);
        assertThat(builder.count(RankingPeriod.MONTH, old)).isTrue();
        assertThat(builder.count(RankingPeriod.MONTH, old.plusMonths(1))).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_ranking_periods WHERE period_type = 'MONTH'",
                Integer.class)).isEqualTo(1);
    }
}
