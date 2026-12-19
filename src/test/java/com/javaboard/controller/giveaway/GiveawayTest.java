package com.javaboard.controller.giveaway;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.service.giveaway.GiveawayDraw;
import com.javaboard.service.message.MessageBlockService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 나눔 신청: the author makes one per post on boards that allow it; members apply once if they meet its conditions,
 * hold the points and are not blocked; first come closes when full, random is drawn at the end; winners pay the cost,
 * the others the fee, which goes to the author; nobody sees who applied, only the winners. Usernames start with "ga-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GiveawayTest extends BoardWebTest {

    private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    @Autowired
    private GiveawayDraw draw;

    @Autowired
    private MessageBlockService blocks;

    private Board giving;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("ga-writer", "나눔이", "ga-a", "신청가", "ga-b", "신청나", "ga-c", "신청다", "ga-new", "새회원",
                "ga-poor", "포인트없음", "ga-blocked", "차단됨"));
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = 'point.enabled'");
        jdbcTemplate.update("UPDATE users SET points = 1000, created_at = ? WHERE username LIKE 'ga-%' AND username <> 'ga-new'",
                Instant.now().minus(Duration.ofDays(40)));
        jdbcTemplate.update("UPDATE users SET points = 10 WHERE username = 'ga-poor'");
        var group = openGroup("ga_group", "나눔 그룹");
        var board = new Board(group, "ga_on",
                new BoardSettings("나눔 게시판", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false));
        board.changeGiveaways(true);
        giving = boardRepository.save(board);
        plain = board(group, "ga_off", "나눔 없음", true);
        blocks.block(Long.valueOf(userId("ga-writer")), "차단됨");
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private static Map<String, Object> form(String method, int winners, long cost) {
        var fields = new LinkedHashMap<String, Object>();
        fields.put("method", method);
        fields.put("winners", String.valueOf(winners));
        fields.put("startsAt", "");
        fields.put("endsAt", LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(1)), SERVICE_ZONE).format(INPUT));
        fields.put("costPoints", String.valueOf(cost));
        fields.put("minJoinDays", "30");
        fields.put("minPoints", "");
        fields.put("minArticles", "");
        fields.put("minComments", "");
        return fields;
    }

    /** A post by ga-writer with a giveaway; returns the post id. */
    private long postWithGiveaway(String method, int winners, long cost) throws Exception {
        var writer = member("ga-writer");
        long article = write(writer, giving, "나눔 " + method, "본문");
        var path = post(giving, article) + "/giveaway/new";
        assertThat(location(submitForm(writer, path, path, form(method, winners, cost))))
                .endsWith(post(giving, article) + "#giveaway");
        return article;
    }

    private HttpResponse<String> act(HttpClient client, long article, String action) throws Exception {
        return submitForm(client, post(giving, article), post(giving, article) + "/giveaway/" + action, Map.of());
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private int giveawayNotices(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = ? AND n.notification_type = 'GIVEAWAY'", Integer.class, username);
    }

    @Test
    void firstComeClosesWhenFullAndChargesTheWinners() throws Exception {
        long article = postWithGiveaway("FIRST_COME", 2, 100);
        var a = member("ga-a");
        long before = points("ga-a");
        long beforeB = points("ga-b");
        int noticesBefore = giveawayNotices("ga-a");
        assertThat(page(a, post(giving, article))).contains("id=\"giveaway\"", "선착순 2명", "가입 30일 이상", "giveaway-apply");

        act(a, article, "apply");
        assertThat(page(a, post(giving, article))).contains("나눔을 신청했습니다.", "giveaway-withdraw", "1명");
        var fresh = member("ga-new");
        act(fresh, article, "apply");
        assertThat(page(fresh, post(giving, article))).contains("가입한 지 30일이 지난 회원만");
        act(member("ga-b"), article, "apply");

        var shown = page(member("ga-c"), post(giving, article));
        assertThat(shown).contains("당첨자 발표", "신청가", "신청나").doesNotContain("giveaway-apply");
        var late = member("ga-c");
        act(late, article, "apply");
        assertThat(page(late, post(giving, article))).contains("신청이 끝난 나눔입니다.");
        assertThat(points("ga-a")).isEqualTo(before - 100);
        assertThat(points("ga-b")).isEqualTo(beforeB - 100);
        assertThat(giveawayNotices("ga-a")).isEqualTo(noticesBefore + 1);
        assertThat(page(a, post(giving, article))).contains("당첨되었습니다!");
    }

    @Test
    void randomIsDrawnAtTheEndAndTheOthersPayTheAuthor() throws Exception {
        long article = postWithGiveaway("RANDOM", 1, 100);
        var c = member("ga-c");
        act(c, article, "apply");
        act(c, article, "withdraw");
        assertThat(page(c, post(giving, article))).contains("신청을 취소했습니다.", "0명");
        for (var name : List.of("ga-a", "ga-b", "ga-c")) {
            act(member(name), article, "apply");
        }
        var writerPage = page(member("ga-writer"), post(giving, article));
        assertThat(writerPage).as("nobody sees who applied, the author included").contains("3명")
                .doesNotContain("신청가", "신청나", "신청다", "giveaway-apply");
        long writer = points("ga-writer");
        var before = Map.of("ga-a", points("ga-a"), "ga-b", points("ga-b"), "ga-c", points("ga-c"));

        draw.drawDue();
        assertThat(page(c, post(giving, article))).as("not over yet").contains("신청 중");
        jdbcTemplate.update("UPDATE giveaways SET ends_at = ? WHERE article_id = ?", Instant.now().minusSeconds(1), article);
        draw.drawDue();

        var winners = jdbcTemplate.queryForList("SELECT u.username FROM giveaway_entries e JOIN users u ON u.id = e.user_id "
                + "JOIN giveaways g ON g.id = e.giveaway_id WHERE g.article_id = ? AND e.winner = TRUE", String.class, article);
        assertThat(winners).hasSize(1);
        long paid = 0;
        for (var name : before.keySet()) {
            long change = before.get(name) - points(name);
            assertThat(change).as(name).isEqualTo(winners.contains(name) ? 100 : 20);
            paid += winners.contains(name) ? 0 : change;
        }
        assertThat(points("ga-writer") - writer).as("the others' fees").isEqualTo(paid).isEqualTo(40);
        assertThat(page(c, post(giving, article))).contains("당첨자 발표");
    }

    @Test
    void whoMayApplyAndCallingItOff() throws Exception {
        long article = postWithGiveaway("RANDOM", 1, 100);
        var writer = member("ga-writer");
        act(writer, article, "apply");
        assertThat(page(writer, post(giving, article))).contains("내 나눔에는 신청할 수 없습니다.");
        var blocked = member("ga-blocked");
        act(blocked, article, "apply");
        assertThat(page(blocked, post(giving, article))).contains("이 나눔에는 신청할 수 없습니다.");
        var poor = member("ga-poor");
        act(poor, article, "apply");
        assertThat(page(poor, post(giving, article))).contains("포인트가 부족합니다.");
        assertThat(page(browser(), post(giving, article))).contains("0명", "로그인</a>하면 신청할 수 있습니다.");

        // Called off with nobody applied: gone, and a new one may be made.
        act(writer, article, "cancel");
        assertThat(page(writer, post(giving, article))).contains("나눔을 취소했습니다.", "giveaway-new-link");
        var path = post(giving, article) + "/giveaway/new";
        submitForm(writer, path, path, form("RANDOM", 1, 0));
        var a = member("ga-a");
        act(a, article, "apply");
        act(writer, article, "cancel");
        assertThat(page(a, post(giving, article))).contains("글쓴이가 나눔을 취소했습니다.")
                .doesNotContain("giveaway-apply");

        // A condition is required; boards that do not allow giveaways refuse the form.
        long other = write(writer, giving, "조건 없음", "본문");
        var noCondition = form("FIRST_COME", 1, 0);
        noCondition.put("minJoinDays", "");
        var otherPath = post(giving, other) + "/giveaway/new";
        assertThat(submitForm(writer, otherPath, otherPath, noCondition).body()).contains("신청 조건");
        long off = write(writer, plain, "나눔 없음", "본문");
        assertThat(get(writer, post(plain, off) + "/giveaway/new").statusCode()).isEqualTo(400);
    }

    @Test
    void theAdministratorCapsTheCost() throws Exception {
        var writer = member("ga-writer");
        long article = write(writer, giving, "상한", "본문");
        var path = post(giving, article) + "/giveaway/new";
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '50' WHERE setting_key = 'giveaway.max_cost_points'");
        try {
            assertThat(page(writer, path)).contains("최대 50점");
            assertThat(submitForm(writer, path, path, form("RANDOM", 1, 51)).body()).contains("차감 포인트는 50점 이하로 입력하세요.");
            assertThat(location(submitForm(writer, path, path, form("RANDOM", 1, 50)))).endsWith(post(giving, article) + "#giveaway");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '10000' WHERE setting_key = 'giveaway.max_cost_points'");
        }
    }

    @Test
    void turningTheBoardOffKeepsTheGiveawaysItHas() throws Exception {
        var group = openGroup("ga_group2", "나눔 그룹 2");
        var board = new Board(group, "ga_later",
                new BoardSettings("나중에 끈 게시판", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false));
        board.changeGiveaways(true);
        var later = boardRepository.save(board);
        var writer = member("ga-writer");
        long article = write(writer, later, "끄기 전 나눔", "본문");
        var path = post(later, article) + "/giveaway/new";
        submitForm(writer, path, path, form("RANDOM", 1, 0));
        long other = write(writer, later, "끈 뒤 글", "본문");

        later = boardRepository.findById(later.getId()).orElseThrow();
        later.changeGiveaways(false);
        boardRepository.save(later);

        var a = member("ga-a");
        assertThat(page(a, post(later, article))).as("made before: still shown").contains("id=\"giveaway\"", "giveaway-apply");
        submitForm(a, post(later, article), post(later, article) + "/giveaway/apply", Map.of());
        assertThat(page(a, post(later, article))).contains("나눔을 신청했습니다.", "1명");
        var token = appToken("ga-c", PASSWORD);
        var api = "/api/v1/boards/" + later.getCode() + "/articles/" + article + "/giveaway";
        assertThat(appCall("GET", api, token, null).statusCode()).isEqualTo(200);
        assertThat(page(writer, post(later, other))).as("no new ones").doesNotContain("giveaway-new-link", "id=\"giveaway\"");
        assertThat(get(writer, post(later, other) + "/giveaway/new").statusCode()).isEqualTo(400);
    }

    @Test
    void theAppSeesAndAppliesLikeTheWeb() throws Exception {
        long article = postWithGiveaway("FIRST_COME", 1, 0);
        var token = appToken("ga-b", PASSWORD);
        var path = "/api/v1/boards/" + giving.getCode() + "/articles/" + article + "/giveaway";
        var view = appCall("GET", path, token, null);
        assertThat(view.statusCode()).as(view.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(view.body(), "$.canApply")).isTrue();
        var applied = appCall("POST", path + "/apply", token, null);
        assertThat(applied.statusCode()).as(applied.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(applied.body(), "$.state.state")).isEqualTo("DRAWN");
        assertThat((Boolean) JsonPath.read(applied.body(), "$.state.won")).isTrue();
        var article2 = appCall("GET", "/api/v1/boards/" + giving.getCode() + "/articles/" + article, token, null);
        assertThat((String) JsonPath.read(article2.body(), "$.giveaway.winnerList[0].name")).isEqualTo("신청나");
    }

    @Test
    void aLadderTakesAsManyAsItsResultsThenShowsWhoReachedWhat() throws Exception {
        var writer = member("ga-writer");
        long article = write(writer, giving, "사다리 타기", "본문");
        var path = post(giving, article) + "/giveaway/new";
        var fields = form("LADDER", 1, 0);
        fields.put("ladderResults", "커피\n꽝\n꽝");
        assertThat(location(submitForm(writer, path, path, fields))).endsWith(post(giving, article) + "#giveaway");
        long before = points("ga-a");
        var a = member("ga-a");
        assertThat(page(a, post(giving, article))).contains("사다리 타기 3명", "커피 · 꽝 · 꽝", "사다리 참가")
                .doesNotContain("giveaway-ladder\"");

        act(a, article, "apply");
        act(member("ga-b"), article, "apply");
        assertThat(page(a, post(giving, article))).contains("사다리 타기에 참가했습니다.", "2명");
        assertThat(location(act(member("ga-c"), article, "apply"))).contains("#giveaway");

        var html = page(a, post(giving, article));
        assertThat(html).contains("giveaway-ladder", "data-rungs=", "/site-ui/ladder", "내 결과: ", "신청가 → ",
                "신청나 → ", "신청다 → ");
        assertThat(html.split("→ 커피", -1)).hasSize(2);
        assertThat(html.split("→ 꽝", -1)).hasSize(3);
        var lanes = jdbcTemplate.queryForList("SELECT e.ladder_lane, e.ladder_result FROM giveaway_entries e "
                + "JOIN giveaways g ON g.id = e.giveaway_id WHERE g.article_id = ?", article);
        assertThat(lanes).extracting(row -> row.get("LADDER_RESULT")).containsExactlyInAnyOrder(0, 1, 2);
        assertThat(lanes).extracting(row -> row.get("LADDER_LANE")).doesNotHaveDuplicates();
        assertThat(points("ga-a")).isEqualTo(before);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = 'ga-c' AND n.notification_type = 'LADDER'", Integer.class)).isEqualTo(1);
    }

    @Test
    void aLadderNeedsTwoToTenResultsAndTakesNoPoints() throws Exception {
        var writer = member("ga-writer");
        long article = write(writer, giving, "사다리 실패", "본문");
        var path = post(giving, article) + "/giveaway/new";
        var one = form("LADDER", 1, 0);
        one.put("ladderResults", "커피");
        assertThat(submitForm(writer, path, path, one).body()).contains("사다리 결과를 한 줄에 하나씩 2~10개 쓰세요.");
        var paid = form("LADDER", 1, 100);
        paid.put("ladderResults", "커피\n꽝");
        assertThat(submitForm(writer, path, path, paid).body()).contains("사다리 타기는 포인트를 쓰지 않습니다.");
    }
}
