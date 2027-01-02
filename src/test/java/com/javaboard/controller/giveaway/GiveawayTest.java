package com.javaboard.controller.giveaway;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.giveaway.GiveawayDraw;
import com.javaboard.service.message.MessageBlockService;
import com.javaboard.support.InParallel;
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
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 추첨: the author makes one per post on boards that allow it; members apply once if they meet its conditions,
 * hold the points and are not blocked; first come closes when full, random is drawn at the end; winners pay the cost,
 * the others the fee, which goes to the author; nobody sees who applied, only the winners. Usernames start with "ga-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GiveawayTest extends BoardWebTest {

    private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    private static final String ICON_FILE = "0123456789abcdef0123456789abcdef.png";
    private static final String ICON = "<img srcset=\"/level-icons/" + ICON_FILE + " 2x\" alt=\"그림회원\"";

    @Autowired
    private GiveawayDraw draw;

    @Autowired
    private MessageBlockService blocks;

    private Board giving;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("ga-writer", "추첨연이", "ga-a", "신청가", "ga-b", "신청나", "ga-c", "신청다", "ga-new", "새회원",
                "ga-poor", "포인트없음", "ga-blocked", "차단됨", "ga-quiet", "조용한회원"));
        members(Map.of("ga-leaver", "떠날글쓴이", "ga-gone", "떠난신청", "ga-icon", "그림회원"));
        jdbcTemplate.update("UPDATE user_profiles SET icon_file = ? WHERE nickname = '그림회원'", ICON_FILE);
        members(IntStream.range(0, 21).boxed().collect(Collectors.toMap(n -> "ga-many" + n, n -> "여럿" + n)));
        siteSettings().set("point.enabled", true);
        jdbcTemplate.update("UPDATE users SET points = 5000, created_at = ? WHERE username LIKE 'ga-%' AND username <> 'ga-new'",
                Instant.now().minus(Duration.ofDays(40)));
        jdbcTemplate.update("UPDATE users SET points = 10 WHERE username = 'ga-poor'");
        var group = openGroup("ga_group", "추첨 그룹");
        var board = new Board(group, "ga_on",
                new BoardSettings("추첨 게시판", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false));
        board.changeGiveaways(true);
        giving = boardRepository.save(board);
        plain = board(group, "ga_off", "추첨 없음", true);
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
        return postWithGiveaway("ga-writer", method, winners, cost);
    }

    private long postWithGiveaway(String author, String method, int winners, long cost) throws Exception {
        return postWith(author, "추첨 " + method, form(method, winners, cost));
    }

    private long postWith(String author, String title, Map<String, Object> giveaway) throws Exception {
        return postId(sendWith(member(author), giving, title, "giveaway", giveaway));
    }

    private static Map<String, Object> ladder(int entrants, String results) {
        var fields = form("LADDER", entrants, 0);
        fields.put("ladderResults", results);
        return fields;
    }

    private HttpResponse<String> act(HttpClient client, long article, String action) throws Exception {
        return submitForm(client, post(giving, article), post(giving, article) + "/giveaway/" + action, Map.of());
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    /** What a member was told of canceled giveaways of this post: "address|about". */
    private List<String> canceledNotices(String username, long article) {
        return jdbcTemplate.queryForList("SELECT n.link || '|' || n.summary FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = ? AND n.target_id = ? AND n.notification_type = 'GIVEAWAY_CANCELED'", String.class, username, article);
    }

    private int giveawayNotices(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = ? AND n.notification_type = 'GIVEAWAY'", Integer.class, username);
    }

    /** The last place applied for by several at the same moment (and twice by one): one winner, charged once. */
    @Test
    void applicationsInParallelNeverGiveMoreThanTheWinners() throws Exception {
        long article = postWithGiveaway("FIRST_COME", 1, 100);
        var names = List.of("ga-a", "ga-b", "ga-c");
        // Signed in first: the day's sign-in points come before the balances are read.
        var clients = List.of(member("ga-a"), member("ga-b"), member("ga-c"), member("ga-a"));
        long before = names.stream().mapToLong(this::points).sum();
        InParallel.run(clients.size(), n -> act(clients.get(n), article, "apply"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM giveaway_entries e JOIN giveaways g ON g.id = e.giveaway_id "
                + "WHERE g.article_id = ?", Integer.class, article)).isEqualTo(1);
        assertThat(names.stream().mapToLong(this::points).sum()).isEqualTo(before - 100);
    }

    @Test
    void firstComeClosesWhenFullAndChargesTheWinners() throws Exception {
        long article = postWithGiveaway("FIRST_COME", 2, 100);
        var a = member("ga-a");
        long before = points("ga-a");
        long beforeB = points("ga-b");
        int noticesBefore = giveawayNotices("ga-a");
        assertThat(page(a, post(giving, article))).contains("id=\"giveaway\"", "선착순 2명", "신청 조건", ">30일 이상<", "giveaway-apply");

        act(a, article, "apply");
        assertThat(page(a, post(giving, article))).contains(">신청가<", "내 자리", ">신청 완료!<", "giveaway-withdraw", "1명");
        assertThat(page(browser(), post(giving, article))).as("who applied is seen at once").contains(">신청가<")
                .doesNotContain("내 자리", "신청 완료!");
        assertThat(points("ga-a")).as("paid at once").isEqualTo(before - 100);
        var fresh = member("ga-new");
        act(fresh, article, "apply");
        assertThat(page(fresh, post(giving, article))).contains("가입한 지 30일이 지난 회원만");
        act(member("ga-b"), article, "apply");

        var shown = page(member("ga-c"), post(giving, article));
        assertThat(shown).contains("당첨자 발표", "신청가", "신청나").doesNotContain("giveaway-apply");
        var late = member("ga-c");
        act(late, article, "apply");
        assertThat(page(late, post(giving, article))).contains("신청이 끝난 추첨입니다.");
        assertThat(points("ga-a")).isEqualTo(before - 100);
        assertThat(points("ga-b")).isEqualTo(beforeB - 100);
        assertThat(giveawayNotices("ga-a")).isEqualTo(noticesBefore + 1);
        assertThat(page(a, post(giving, article))).contains("당첨되었습니다!");
    }

    /** The place is theirs from applying: spending the rest of the points since changes nothing. */
    @Test
    void firstComeChargesNobodyButTheWinners() throws Exception {
        long article = postWithGiveaway("FIRST_COME", 2, 100);
        var a = member("ga-a");
        assertThat(page(a, post(giving, article))).contains(">신청할 때 100점<", "100점이 바로 빠지고, 신청을 취소하면 돌려받습니다.")
                .doesNotContain("미당첨", "안 되면");
        long random = postWithGiveaway("RANDOM", 2, 100);
        assertThat(page(a, post(giving, random))).contains(">당첨되면 100점, 안 되면 20점<", "당첨되면 100점, 안 되면 20점이 빠집니다.");
        act(a, article, "apply");
        long before = points("ga-a");
        long writer = points("ga-writer");
        jdbcTemplate.update("UPDATE users SET points = 50 WHERE username = 'ga-a'");
        try {
            endNow(article);
            assertThat(points("ga-a")).isEqualTo(50);
            assertThat(winners(article)).containsExactly("ga-a");
            assertThat(points("ga-writer")).isEqualTo(writer);
        } finally {
            jdbcTemplate.update("UPDATE users SET points = ? WHERE username = 'ga-a'", before);
        }
    }

    /** What was paid when applying comes back when the application, the giveaway or the post goes before it is full. */
    @Test
    void whatFirstComeApplicantsPaidComesBack() throws Exception {
        var a = member("ga-a");
        var writer = member("ga-writer");
        long before = points("ga-a");
        long withdrawn = postWithGiveaway("FIRST_COME", 2, 100);
        act(a, withdrawn, "apply");
        act(a, withdrawn, "withdraw");
        assertThat(points("ga-a")).isEqualTo(before);
        assertThat(page(a, post(giving, withdrawn))).doesNotContain("내 자리", "신청 완료!");
        act(a, withdrawn, "apply");
        assertThat(points("ga-a")).as("applying again").isEqualTo(before - 100);
        act(writer, withdrawn, "cancel");
        assertThat(points("ga-a")).as("called off").isEqualTo(before);
        assertThat(page(a, post(giving, withdrawn))).contains(">신청가<", "추첨이 취소되었습니다.");

        long deleted = postWithGiveaway("FIRST_COME", 2, 100);
        act(a, deleted, "apply");
        submitForm(writer, post(giving, deleted), post(giving, deleted) + "/delete", Map.of());
        assertThat(points("ga-a")).as("the post deleted").isEqualTo(before);

        long drawn = postWithGiveaway("FIRST_COME", 1, 100);
        act(a, drawn, "apply");
        submitForm(writer, post(giving, drawn), post(giving, drawn) + "/delete", Map.of());
        assertThat(points("ga-a")).as("nothing comes back after the draw").isEqualTo(before - 100);
    }

    @Test
    void moreThanTwentyPlacesAreFolded() throws Exception {
        long article = postWithGiveaway("FIRST_COME", 25, 0);
        act(member("ga-a"), article, "apply");
        assertThat(page(browser(), post(giving, article))).contains("나머지 5자리 보기 (신청 0명)", ">신청가<", "<b>25</b>")
                .doesNotContain("<b>26</b>");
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

    /** Like an author, a member with a nickname icon is shown by it, whichever way is drawn, in the app too. */
    @Test
    void aMemberWithAnIconIsShownByIt() throws Exception {
        long random = postWithGiveaway("RANDOM", 2, 0);
        long first = postWithGiveaway("FIRST_COME", 2, 0);
        long climbing = postWith("ga-writer", "그림 사다리", ladder(2, "커피"));
        for (var name : List.of("ga-icon", "ga-a")) {
            for (long article : List.of(random, first, climbing)) {
                act(member(name), article, "apply");
            }
        }
        endNow(random);
        assertThat(page(browser(), post(giving, random))).satisfies(inOrder(">당첨자<", "winner-list"))
                .contains(ICON, "신청가</li>").doesNotContain("당첨되었습니다!");
        assertThat(page(member("ga-icon"), post(giving, random))).as("told under the table")
                .satisfies(inOrder("winner-list", "</ul>", "text-faint\">당첨되었습니다!"));
        assertThat(page(browser(), post(giving, first))).contains(ICON, ">신청가<");
        assertThat(page(browser(), post(giving, climbing)).split(Pattern.quote(ICON), -1)).as("its start and its result").hasSize(3);

        var token = appToken("ga-a", PASSWORD);
        var api = "/api/v1/boards/" + giving.getCode() + "/articles/";
        for (var place : Map.of(random, "winnerList", first, "places", climbing, "ladder.lanes").entrySet()) {
            List<String> icons = JsonPath.read(appCall("GET", api + place.getKey(), token, null).body(),
                    "$.giveaway." + place.getValue() + "[?(@.name == '그림회원')].icon");
            assertThat(icons).as(place.getValue()).containsExactly("/level-icons/" + ICON_FILE);
        }
    }

    @Test
    void moreThanTwentyWinnersAreFolded() throws Exception {
        long article = postWithGiveaway("RANDOM", 21, 0);
        for (int n = 0; n < 21; n++) {
            act(member("ga-many" + n), article, "apply");
        }
        endNow(article);
        var html = page(browser(), post(giving, article));
        assertThat(html).contains("나머지 1명 보기");
        assertThat(html.split("class=\"giveaway-winner\"", -1)).hasSize(22);
    }

    private void endNow(long article) {
        jdbcTemplate.update("UPDATE giveaways SET ends_at = ? WHERE article_id = ?", Instant.now().minusSeconds(1), article);
        draw.drawDue();
    }

    private String state(long article) {
        return jdbcTemplate.queryForObject("SELECT status FROM giveaways WHERE article_id = ?", String.class, article);
    }

    @Test
    void aGiveawayNobodyOffersAnyMoreIsCalledOffWithoutPoints() throws Exception {
        long hidden = postWithGiveaway("RANDOM", 1, 100);
        long left = postWithGiveaway("ga-leaver", "RANDOM", 1, 100);
        long full = postWithGiveaway("ga-leaver", "FIRST_COME", 1, 100);
        for (var name : List.of("ga-a", "ga-b")) {
            act(member(name), hidden, "apply");
            act(member(name), left, "apply");
        }
        var before = Map.of("ga-a", points("ga-a"), "ga-b", points("ga-b"), "ga-writer", points("ga-writer"));
        int notices = giveawayNotices("ga-a") + giveawayNotices("ga-b");

        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", hidden);
        for (var status : List.of("BLOCKED", "WITHDRAWN")) {
            jdbcTemplate.update("UPDATE users SET status = ? WHERE username = 'ga-leaver'", status);
            var late = member("ga-c");
            act(late, full, "apply");
            assertThat(page(late, post(giving, full))).as(status).contains("글쓴이가 없는 추첨이라 신청할 수 없습니다.");
            assertThat(state(full)).isEqualTo("OPEN");
        }
        endNow(hidden);
        endNow(left);

        assertThat(List.of(state(hidden), state(left))).containsOnly("CANCELED");
        before.forEach((name, held) -> assertThat(points(name)).as(name).isEqualTo(held));
        assertThat(giveawayNotices("ga-a") + giveawayNotices("ga-b")).as("nobody won").isEqualTo(notices);
        assertThat(canceledNotices("ga-a", left)).singleElement().asString().startsWith(post(giving, left) + "#giveaway|");
        assertThat(canceledNotices("ga-b", hidden)).as("nothing of a post that is secret now")
                .containsExactly("/boards/" + giving.getCode() + "|글이 비밀글로 바뀌었습니다.");
        assertThat(page(member("ga-a"), post(giving, left))).contains("추첨이 취소되었습니다.").doesNotContain("당첨자 발표");
    }

    /** An applicant who withdrew or was blocked since neither wins, fills a place nor pays. */
    @Test
    void applicantsWhoLeftAreNotDrawn() throws Exception {
        for (var status : List.of("BLOCKED", "WITHDRAWN")) {
            var gone = member("ga-gone");
            long over = postWithGiveaway("FIRST_COME", 2, 100);
            long random = postWithGiveaway("RANDOM", 1, 100);
            long filling = postWithGiveaway("FIRST_COME", 2, 100);
            for (long article : List.of(over, random, filling)) {
                act(gone, article, "apply");
            }
            long climbing = postWith("ga-writer", "떠난 사다리", ladder(2, "커피"));
            act(gone, climbing, "apply");
            jdbcTemplate.update("UPDATE users SET status = ? WHERE username = 'ga-gone'", status);
            try {
                var a = member("ga-a");
                var b = member("ga-b");
                // First come, a blocked one gets back what they paid when it is drawn; one who left has no points to hold.
                long held = points("ga-gone") + ("BLOCKED".equals(status) ? 200 : 0);
                long writers = points("ga-writer");
                for (long article : List.of(over, random, filling, climbing)) {
                    act(a, article, "apply");
                    assertThat(state(article)).as(status + ": the one who left fills no place").isEqualTo("OPEN");
                }
                assertThat(page(a, post(giving, random))).contains("1명");
                act(b, filling, "apply");
                act(b, climbing, "apply");
                endNow(over);
                endNow(random);

                assertThat(winners(over)).containsExactly("ga-a");
                assertThat(winners(random)).containsExactly("ga-a");
                assertThat(winners(filling)).containsExactly("ga-a", "ga-b");
                assertThat(state(climbing)).isEqualTo("DRAWN");
                assertThat(page(a, post(giving, climbing))).contains("신청가 → ", "신청나 → ").doesNotContain("떠난신청");
                assertThat(points("ga-gone")).isEqualTo(held);
                assertThat(points("ga-writer")).as("no fee from one who left").isEqualTo(writers);
            } finally {
                jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE username = 'ga-gone'");
            }
        }
    }

    private List<String> winners(long article) {
        return jdbcTemplate.queryForList("SELECT u.username FROM giveaway_entries e JOIN users u ON u.id = e.user_id "
                + "JOIN giveaways g ON g.id = e.giveaway_id WHERE g.article_id = ? AND e.winner = TRUE ORDER BY e.id",
                String.class, article);
    }

    @Test
    void whoMayApplyAndCallingItOff() throws Exception {
        long article = postWithGiveaway("RANDOM", 1, 100);
        var writer = member("ga-writer");
        act(writer, article, "apply");
        assertThat(page(writer, post(giving, article))).contains("내 추첨에는 신청할 수 없습니다.");
        var blocked = member("ga-blocked");
        act(blocked, article, "apply");
        assertThat(page(blocked, post(giving, article))).contains("이 추첨에는 신청할 수 없습니다.");
        var poor = member("ga-poor");
        act(poor, article, "apply");
        assertThat(page(poor, post(giving, article))).contains("포인트가 부족합니다.");
        assertThat(page(browser(), post(giving, article))).contains("0명", "로그인</a>하면 신청할 수 있습니다.");

        // Called off with nobody applied: gone. With an application it stays as called off.
        act(writer, article, "cancel");
        assertThat(page(writer, post(giving, article))).contains("추첨을 취소했습니다.", "추첨이 취소되었습니다.")
                .doesNotContain("giveaway-apply");
        long climbing = postWith("ga-writer", "취소할 사다리", ladder(3, "커피"));
        applyAt(member("ga-a"), climbing, 1);
        act(writer, climbing, "cancel");
        assertThat(page(writer, post(giving, climbing))).as("what it was, and that it was called off")
                .contains("사다리 3명", ">커피<", "신청가", "1명", "신청 조건", ">30일 이상<", "canceled-stamp", "추첨이 취소되었습니다.")
                .doesNotContain("name=\"lane\"", "giveaway-cancel", "giveaway-edit");
        long applied = postWithGiveaway("RANDOM", 1, 0);
        var a = member("ga-a");
        act(a, applied, "apply");
        var changedMind = member("ga-b");
        act(changedMind, applied, "apply");
        act(changedMind, applied, "withdraw");
        act(writer, applied, "cancel");
        assertThat(canceledNotices("ga-a", applied)).as("those who applied are told").hasSize(1);
        assertThat(canceledNotices("ga-b", applied)).as("not who took it back").isEmpty();
        assertThat(canceledNotices("ga-writer", applied)).isEmpty();
        assertThat(page(a, "/notifications")).contains("신청한 추첨", "이 취소되었습니다.");
        assertThat(page(a, post(giving, applied))).contains("추첨이 취소되었습니다.")
                .doesNotContain("giveaway-apply");
    }

    /** A new one's window starts filled; an empty condition is none, and what is stored comes back as it is. */
    @Test
    void aNewOneStartsFilledAndWhatIsStoredComesBackAsItIs() throws Exception {
        var writer = member("ga-writer");
        var write = "/boards/ga_on/write";
        assertThat(conditions(page(writer, write + "/giveaway"))).containsExactly("7", "1", "1", "1");
        assertThat(page(writer, write + "/giveaway")).contains("data-first=\"2\" data-random=\"1\"",
                "data-first=\"10\" data-random=\"0\"");

        var fields = ladder(2, "커피");
        fields.put("minJoinDays", "3");
        fields.put("minPoints", "0");
        assertThat(submitInPlace(writer, write, write + "/giveaway", fields).body()).contains("포인트 조건은 1 이상으로 입력하세요.");

        fields.put("minPoints", "");
        long article = postWith("ga-writer", "포인트 조건이 없는 사다리", fields);
        assertThat(conditions(page(writer, post(giving, article) + "/giveaway/edit"))).containsExactly("3", "", "", "");
        assertThat(page(writer, post(giving, article) + "/giveaway/edit")).doesNotContain("data-first", "data-random");
    }

    /** What the four boxes of the conditions hold, in their order. */
    private static List<String> conditions(String html) {
        return Pattern.compile("<input[^>]* name=\"min[^>]*>").matcher(html).results().map(box -> {
            var value = Pattern.compile(" value=\"([^\"]*)\"").matcher(box.group());
            return value.find() ? value.group(1) : "";
        }).toList();
    }

    /** Only with a new post: its form checks it, and a refused one keeps the post from going up. */
    @Test
    void itIsMadeWithTheNewPostOnly() throws Exception {
        var writer = member("ga-writer");
        var write = "/boards/ga_on/write";
        assertThat(page(writer, write)).contains("data-form-window=\"/boards/ga_on/write/giveaway\"");
        assertThat(page(writer, write + "/giveaway")).as("one form, a tab for each method").contains("추첨 넣기",
                "value=\"FIRST_COME\"", "value=\"RANDOM\"", "value=\"LADDER\"", "차감 포인트", "ladderResults");

        var noCondition = form("FIRST_COME", 1, 0);
        noCondition.put("minJoinDays", "");
        var checked = submitInPlace(writer, write, write + "/giveaway", noCondition);
        assertThat(checked.statusCode()).isEqualTo(409);
        assertThat(checked.body()).contains("신청 조건");
        assertThat(submitInPlace(writer, write, write + "/giveaway", form("RANDOM", 1, 0)).statusCode()).isEqualTo(200);
        assertThat(submitInPlace(writer, write, write + "/giveaway", form("RANDOM", 0, 0)).body())
                .contains("인원은 1명 이상이어야 합니다.");

        var refused = sendWith(writer, giving, "조건 없는 추첨", "giveaway", noCondition);
        assertThat(refused.body()).contains("id=\"giveaway-error\"", "신청 조건", "name=\"giveaway.method\" value=\"FIRST_COME\"");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE title = '조건 없는 추첨'", Integer.class)).isZero();

        // An edit of the post adds none, and a board without giveaways takes none.
        long bare = write(writer, giving, "추첨 없이 쓴 글", "본문");
        var edit = post(giving, bare) + "/edit";
        assertThat(page(writer, edit)).doesNotContain("post-part");
        var fields = new LinkedHashMap<String, Object>(fields("고친 글", "본문", false));
        form("RANDOM", 1, 0).forEach((name, value) -> fields.put("giveaway." + name, value));
        submitForm(writer, edit, edit, fields);
        assertThat(page(writer, post(giving, bare))).contains("고친 글").doesNotContain("id=\"giveaway\"");
        assertThat(get(writer, post(giving, bare) + "/giveaway/edit").statusCode()).isEqualTo(404);
        assertThat(page(writer, "/boards/ga_off/write")).doesNotContain("write/giveaway");
        assertThat(sendWith(writer, plain, "안 되는 추첨", "giveaway", form("RANDOM", 1, 0)).body())
                .contains("이 게시판은 추첨을 쓰지 않습니다.");
        assertThat(get(browser(), write + "/giveaway").statusCode()).as("a visitor signs in first").isEqualTo(302);
    }

    /** The form's preview: the box of the post for these values, with nothing stored. */
    @Test
    void itIsLookedAtBeforeItIsPutIn() throws Exception {
        var writer = member("ga-writer");
        var write = "/boards/ga_on/write";
        var count = "SELECT COUNT(*) FROM giveaways";
        var before = jdbcTemplate.queryForObject(count, Integer.class);
        var ladder = submitInPlace(writer, write, write + "/giveaway/preview", ladder(3, "커피"));
        assertThat(ladder.statusCode()).isEqualTo(200);
        assertThat(ladder.body()).startsWith("<section").contains("사다리 3명", ">커피<", ">꽝<", "신청 중", "0명", "자리를 고르세요")
                .doesNotContain("<html", "giveaway-cancel");
        assertThat(submitInPlace(writer, write, write + "/giveaway/preview", form("RANDOM", 2, 100)).body())
                .contains("랜덤 2명", ">당첨되면 100점, 안 되면 20점<", ">신청</button>");
        var refused = submitInPlace(writer, write, write + "/giveaway/preview", ladder(1, "커피"));
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("\"error\":\"사다리 인원은");
        assertThat(jdbcTemplate.queryForObject(count, Integer.class)).isEqualTo(before);
        assertThat(submitInPlace(browser(), "/login", write + "/giveaway/preview", ladder(3, "커피")).body())
                .as("members only").doesNotContain("커피");
    }

    private static String shownIn(String form) {
        return form.replaceAll("(?s).*name=\"shown\" value=\"(\\w+)\".*", "$1");
    }

    /** Everything changes until the first application or an hour after the post (the polls' setting), then nothing does. */
    @Test
    void itsAuthorChangesItForAWhileAndUntilTheFirstApplication() throws Exception {
        long article = postWith("ga-writer", "고칠 사다리", ladder(4, "커피\n치킨"));
        var writer = member("ga-writer");
        var edit = post(giving, article) + "/giveaway/edit";
        assertThat(page(writer, post(giving, article))).contains("추첨 수정", edit);
        assertThat(get(member("ga-a"), edit).statusCode()).isEqualTo(403);
        var form = page(writer, edit);
        assertThat(form).as("what was written, not the misses added").contains("커피\n치킨</textarea>", "value=\"4\"");
        var shown = shownIn(form);

        var changed = ladder(3, "피자");
        changed.put("shown", shown);
        assertThat(location(submitForm(writer, edit, edit, changed))).endsWith("#giveaway");
        assertThat(page(writer, post(giving, article))).contains("사다리 3명", ">피자<", ">꽝<");
        assertThat(submitForm(writer, edit, edit, changed).body()).as("from before that change").contains("그사이 다른 곳에서 바뀌어");
        // Its method too, while nobody applied.
        var other = form("RANDOM", 3, 0);
        other.put("shown", shownIn(page(writer, edit)));
        submitForm(writer, edit, edit, other);
        assertThat(page(writer, post(giving, article))).contains("추첨 수정").doesNotContain("피자");
        changed.put("shown", shownIn(page(writer, edit)));
        submitForm(writer, edit, edit, changed);
        assertThat(submitForm(member("ga-a"), post(giving, article), edit, ladder(3, "내 것")).statusCode()).isEqualTo(403);

        var a = member("ga-a");
        act(a, article, "apply");
        assertThat(page(writer, post(giving, article))).contains("giveaway-cancel").doesNotContain("추첨 수정");
        assertThat(submitInPlace(writer, post(giving, article), edit, ladder(2, "늦음")).statusCode()).isEqualTo(409);
        act(a, article, "withdraw");
        assertThat(page(writer, post(giving, article))).contains("추첨 수정");

        jdbcTemplate.update("UPDATE giveaways SET created_at = ? WHERE article_id = ?", Instant.now().minus(Duration.ofMinutes(61)), article);
        assertThat(page(writer, post(giving, article))).contains("giveaway-cancel").doesNotContain("추첨 수정");
        assertThat(get(writer, edit).statusCode()).isEqualTo(409);
    }

    @Test
    void theAdministratorCapsTheCost() throws Exception {
        var writer = member("ga-writer");
        var path = "/boards/ga_on/write/giveaway";
        siteSettings().set("giveaway.max_cost_points", 50);
        try {
            assertThat(page(writer, path)).contains("최대 50점");
            assertThat(sendWith(writer, giving, "상한 넘음", "giveaway", form("RANDOM", 1, 51)).body()).contains("차감 포인트는 50점 이하로 입력하세요.");
            assertThat(postWithGiveaway("RANDOM", 1, 50)).isPositive();
        } finally {
            siteSettings().set("giveaway.max_cost_points", 10000);
        }
    }

    @Test
    void turningTheBoardOffKeepsTheGiveawaysItHas() throws Exception {
        var group = openGroup("ga_group2", "추첨 그룹 2");
        var board = new Board(group, "ga_later",
                new BoardSettings("나중에 끈 게시판", null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false));
        board.changeGiveaways(true);
        var later = boardRepository.save(board);
        var writer = member("ga-writer");
        long article = postId(sendWith(writer, later, "끄기 전 추첨", "giveaway", form("RANDOM", 1, 0)));

        later = boardRepository.findById(later.getId()).orElseThrow();
        later.changeGiveaways(false);
        boardRepository.save(later);

        var a = member("ga-a");
        assertThat(page(a, post(later, article))).as("made before: still shown").contains("id=\"giveaway\"", "giveaway-apply");
        submitForm(a, post(later, article), post(later, article) + "/giveaway/apply", Map.of());
        assertThat(page(a, post(later, article))).contains(">신청 완료!<", "1명");
        var token = appToken("ga-c", PASSWORD);
        var api = "/api/v1/boards/" + later.getCode() + "/articles/" + article;
        assertThat((Object) JsonPath.read(appCall("GET", api, token, null).body(), "$.giveaway")).isNotNull();
        assertThat(page(writer, "/boards/ga_later/write")).as("no new ones").doesNotContain("write/giveaway");
    }

    @Test
    void theAppSeesAndAppliesLikeTheWeb() throws Exception {
        long article = postWithGiveaway("FIRST_COME", 1, 0);
        var token = appToken("ga-b", PASSWORD);
        var path = "/api/v1/boards/" + giving.getCode() + "/articles/" + article + "/giveaway";
        var view = appCall("GET", "/api/v1/boards/" + giving.getCode() + "/articles/" + article, token, null);
        assertThat(view.statusCode()).as(view.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(view.body(), "$.giveaway.canApply")).isTrue();
        var applied = appCall("POST", path + "/apply", token, null);
        assertThat(applied.statusCode()).as(applied.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(applied.body(), "$.state.state")).isEqualTo("DRAWN");
        assertThat((Boolean) JsonPath.read(applied.body(), "$.state.won")).isTrue();
        var article2 = appCall("GET", "/api/v1/boards/" + giving.getCode() + "/articles/" + article, token, null);
        assertThat((String) JsonPath.read(article2.body(), "$.giveaway.winnerList[0].name")).isEqualTo("신청나");
    }

    @Test
    void theAuthorMakesAndCallsOffAGiveawayInTheAppAndMembersWithdraw() throws Exception {
        var writer = appToken("ga-writer", PASSWORD);
        var a = appToken("ga-a", PASSWORD);
        var boardPath = "/api/v1/boards/" + giving.getCode();
        var ends = LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(1)), SERVICE_ZONE).format(INPUT);
        var form = "{\"method\":\"RANDOM\",\"winners\":1,\"endsAt\":\"" + ends + "\",\"costPoints\":0,\"minJoinDays\":30}";
        var post = "{\"title\":\"앱에서 만든 추첨\",\"content\":\"본문\",\"giveaway\":" + form + "}";

        var limits = appCall("GET", boardPath + "/giveaway/limits", writer, null);
        assertThat(limits.statusCode()).as(limits.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(limits.body(), "$.maxWinners")).isEqualTo(100);
        assertThat((Integer) JsonPath.read(limits.body(), "$.maxLanes")).isEqualTo(10);
        assertThat((Boolean) JsonPath.read(limits.body(), "$.pointsOn")).isTrue();
        assertThat(appCall("GET", boardPath + "/giveaway/limits", null, null).statusCode()).isEqualTo(401);
        var noCondition = appCall("POST", boardPath + "/articles", writer, post.replace(",\"minJoinDays\":30", ""));
        assertThat(noCondition.statusCode()).as(noCondition.body()).isEqualTo(409);
        assertThat((String) JsonPath.read(noCondition.body(), "$.detail")).contains("신청 조건");
        var created = appCall("POST", boardPath + "/articles", writer, post);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        long article = ((Number) JsonPath.read(created.body(), "$.id")).longValue();
        var path = boardPath + "/articles/" + article + "/giveaway";
        var seen = appCall("GET", boardPath + "/articles/" + article, writer, null).body();
        assertThat((String) JsonPath.read(seen, "$.giveaway.state")).isEqualTo("OPEN");
        assertThat((Boolean) JsonPath.read(seen, "$.giveaway.canCancel")).isTrue();
        assertThat((Boolean) JsonPath.read(seen, "$.giveaway.canEdit")).isTrue();

        // Its author changes it while nobody applied.
        assertThat(appCall("GET", path + "/form", a, null).statusCode()).as("not the author").isEqualTo(403);
        assertThat(appCall("GET", path + "/form", null, null).statusCode()).isEqualTo(401);
        assertThat((Integer) JsonPath.read(appCall("GET", path + "/form", writer, null).body(), "$.winners")).isEqualTo(1);
        assertThat(appCall("PUT", path, a, form).statusCode()).as("not the author").isEqualTo(403);
        var edited = appCall("PUT", path, writer, form.replace("\"winners\":1", "\"winners\":2"));
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(edited.body(), "$.state.winners")).isEqualTo(2);

        // A member applies once, withdraws while it is open, and cannot call it off.
        var applied = appCall("POST", path + "/apply", a, null);
        assertThat(applied.statusCode()).as(applied.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(applied.body(), "$.state.applied")).isTrue();
        assertThat((Boolean) JsonPath.read(applied.body(), "$.state.canWithdraw")).isTrue();
        assertThat(appCall("POST", path + "/apply", a, null).statusCode()).as("once").isEqualTo(409);
        assertThat(appCall("POST", path + "/cancel", a, null).statusCode()).as("not the author").isEqualTo(403);
        var withdrawn = appCall("POST", path + "/withdraw", a, null);
        assertThat(withdrawn.statusCode()).as(withdrawn.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(withdrawn.body(), "$.state.applied")).isFalse();
        assertThat((Integer) JsonPath.read(withdrawn.body(), "$.state.applicants")).isZero();

        // It stays as canceled, with an applicant or without one.
        appCall("POST", path + "/apply", a, null);
        var canceled = appCall("POST", path + "/cancel", writer, null);
        assertThat(canceled.statusCode()).as(canceled.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(canceled.body(), "$.message")).isEqualTo("추첨을 취소했습니다.");
        assertThat((String) JsonPath.read(canceled.body(), "$.state.state")).isEqualTo("CANCELED");
        assertThat(appCall("POST", path + "/cancel", writer, null).statusCode()).as("already").isEqualTo(409);

        var emptyPath = boardPath + "/articles/" + postWithGiveaway("RANDOM", 1, 0) + "/giveaway";
        var empty = appCall("POST", emptyPath + "/cancel", writer, null);
        assertThat(empty.statusCode()).as(empty.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(empty.body(), "$.state.state")).isEqualTo("CANCELED");
    }

    @Test
    void conditionsOnPointsPostsAndCommentsAreShownAndKeepOthersOut() throws Exception {
        var fields = form("RANDOM", 1, 0);
        fields.put("minJoinDays", "");
        fields.put("minPoints", "500");
        fields.put("minArticles", "1");
        fields.put("minComments", "1");
        long article = postWith("ga-writer", "조건이 여럿인 추첨", fields);

        // ga-poor holds 10 points; ga-quiet has the points but has written nothing yet.
        var poor = member("ga-poor");
        assertThat(page(poor, post(giving, article))).contains(">500점 이상<", "나는 " + points("ga-poor") + "점", "나는 0개", "모자람", "조건이 모자랍니다")
                .doesNotContain("giveaway-apply\"");
        assertThat(page(browser(), post(giving, article))).as("a visitor sees only what is asked")
                .contains(">500점 이상<").doesNotContain("giveaway-mine", "조건이 모자랍니다");
        assertThat(page(member("ga-writer"), post(giving, article))).contains(">500점 이상<").doesNotContain("giveaway-mine");
        var seen = appCall("GET", "/api/v1/boards/" + giving.getCode() + "/articles/" + article, appToken("ga-poor", PASSWORD), null).body();
        assertThat((Boolean) JsonPath.read(seen, "$.giveaway.short")).isTrue();
        assertThat((Boolean) JsonPath.read(seen, "$.giveaway.canApply")).isFalse();
        assertThat((String) JsonPath.read(seen, "$.giveaway.conditions[0]")).isEqualTo("포인트 500점 이상");
        assertThat((String) JsonPath.read(seen, "$.giveaway.checks[0].need")).isEqualTo("500점 이상");
        assertThat((String) JsonPath.read(seen, "$.giveaway.checks[0].mine")).isEqualTo(points("ga-poor") + "점");
        assertThat((Boolean) JsonPath.read(seen, "$.giveaway.checks[0].met")).isFalse();
        act(poor, article, "apply");
        assertThat(page(poor, post(giving, article))).contains("포인트가 500점 이상인 회원만 신청할 수 있습니다.");
        var quiet = member("ga-quiet");
        act(quiet, article, "apply");
        assertThat(page(quiet, post(giving, article))).contains("게시글을 1개 이상 쓴 회원만 신청할 수 있습니다.");
        write(quiet, giving, "신청하려고 쓴 글", "본문");
        act(quiet, article, "apply");
        assertThat(page(quiet, post(giving, article))).contains("댓글을 1개 이상 쓴 회원만 신청할 수 있습니다.");
        submitForm(quiet, post(giving, article), post(giving, article) + "/comments", Map.of("content", "신청하려고 쓴 댓글"));
        assertThat(page(quiet, post(giving, article))).as("all met").contains("giveaway-apply", "나는 1개", "채움")
                .doesNotContain("모자람", "조건이 모자랍니다");
        act(quiet, article, "apply");
        assertThat(page(quiet, post(giving, article))).contains(">신청 완료!<", "giveaway-withdraw");
    }

    @Test
    void aMovedPostKeepsItsGiveawayAndADeletedPostTakesItAway() throws Exception {
        var group = openGroup("ga_move_group", "추첨 옮길 그룹");
        var from = boardRepository.save(givingBoard(group, "ga_move_from"));
        var to = boardRepository.save(givingBoard(group, "ga_move_to"));
        for (var board : List.of(from, to)) {
            allow("BOARD", board.getId(), AclPermission.MANAGE,
                    AclSubjectType.USER, userId("ga-c"));
            grantDefaults("BOARD", board.getId());
        }
        var writer = member("ga-writer");
        long article = postId(sendWith(writer, from, "옮길 추첨", "giveaway", form("RANDOM", 1, 0)));
        var a = member("ga-a");
        submitForm(a, post(from, article), post(from, article) + "/giveaway/apply", Map.of());

        var copyPath = post(from, article) + "/copy";
        long moved = postId(submitForm(member("ga-c"), copyPath, copyPath, Map.of("target", to.getCode(), "move", "true")));
        assertThat(page(a, post(to, moved))).as("the giveaway and the application came along")
                .contains("id=\"giveaway\"", "1명", "giveaway-withdraw");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM giveaways WHERE article_id = ?", Integer.class, article))
                .as("none left at the old post").isZero();

        // The move left a comment by the manager, so the manager deletes the post.
        var deleted = submitForm(member("ga-c"), post(to, moved), post(to, moved) + "/delete", Map.of());
        assertThat(deleted.statusCode()).as(deleted.body()).isEqualTo(302);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM giveaways WHERE article_id = ?", Integer.class, moved))
                .isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM giveaway_entries WHERE user_id = ? AND giveaway_id "
                + "NOT IN (SELECT id FROM giveaways)", Integer.class, Long.valueOf(userId("ga-a")))).isZero();
    }

    private static Board givingBoard(com.javaboard.domain.board.BoardGroup group, String code) {
        var board = new Board(group, code,
                new BoardSettings(code, null, 5, DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false));
        board.changeGiveaways(true);
        return board;
    }

    @Test
    void aLadderFillsThePlacesLeftWithMissesThenShowsWhoReachedWhat() throws Exception {
        long article = postWith("ga-writer", "사다리", ladder(3, "\n커피 \n"));
        long before = points("ga-a");
        var a = member("ga-a");
        assertThat(page(a, post(giving, article))).contains("사다리 3명", ">커피<", ">꽝<", "giveaway-apply",
                "aria-label=\"1번 자리\"", "aria-label=\"3번 자리\"").doesNotContain("data-rungs");

        applyAt(a, article, 2);
        var b = member("ga-b");
        assertThat(applyAt(b, article, 2)).contains("다른 회원이 먼저 고른 자리입니다.");
        assertThat(applyAt(b, article, 3)).contains("없는 자리입니다.");
        assertThat(applyAt(b, article, 0)).as("who starts where is seen, not where it leads")
                .contains("신청가", ">신청나<", "내 자리", "2명").doesNotContain("aria-label=\"1번 자리\"", "data-rungs");
        // An app from before lanes were chosen gets the one left.
        assertThat(location(act(member("ga-c"), article, "apply"))).contains("#giveaway");
        assertThat(lanes(article)).containsExactlyInAnyOrderEntriesOf(Map.of("ga-a", 2, "ga-b", 0, "ga-c", 1));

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
    void aLadderNeedsTwoToTenEntrantsNoMoreResultsAndNoPoints() throws Exception {
        assertThat(refusal(ladder(1, "커피"))).contains("사다리 인원은 2~10명으로 입력하세요.");
        assertThat(refusal(ladder(11, "커피"))).contains("사다리 인원은 2~10명으로 입력하세요.");
        assertThat(refusal(ladder(5, " \n"))).contains("사다리 결과를 하나 이상 쓰세요.");
        assertThat(refusal(ladder(2, "커피\n치킨\n피자"))).contains("사다리 결과가 3개로 인원(2명)보다 많습니다.");
        var paid = ladder(2, "커피");
        paid.put("costPoints", "100");
        assertThat(refusal(paid)).contains("사다리는 포인트를 쓰지 않습니다.");
    }

    /** Withdrawing frees the lane, and so does being blocked: the one back finds another at the draw. */
    @Test
    void aLaneIsFreeAgainWhenItsMemberLeaves() throws Exception {
        long article = postWith("ga-writer", "빈 자리 사다리", ladder(3, "커피"));
        var a = member("ga-a");
        applyAt(a, article, 1);
        act(a, article, "withdraw");
        applyAt(member("ga-gone"), article, 1);
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE username = 'ga-gone'");
        try {
            assertThat(page(a, post(giving, article))).contains("aria-label=\"2번 자리\"");
            assertThat(applyAt(a, article, 1)).contains("신청했습니다.");
        } finally {
            jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE username = 'ga-gone'");
        }
        endNow(article);
        assertThat(lanes(article)).containsEntry("ga-a", 1).hasSize(2);
        assertThat(lanes(article).get("ga-gone")).isIn(0, 2);
    }

    /** The post after applying at a lane (0-based). */
    private String applyAt(HttpClient client, long article, int lane) throws Exception {
        submitForm(client, post(giving, article), post(giving, article) + "/giveaway/apply", Map.of("lane", String.valueOf(lane)));
        return page(client, post(giving, article));
    }

    private Map<String, Integer> lanes(long article) {
        var lanes = new LinkedHashMap<String, Integer>();
        jdbcTemplate.query("SELECT u.username, e.ladder_lane FROM giveaway_entries e JOIN giveaways g ON g.id = e.giveaway_id "
                + "JOIN users u ON u.id = e.user_id WHERE g.article_id = ?",
                (org.springframework.jdbc.core.RowCallbackHandler) row -> lanes.put(row.getString(1), row.getInt(2)), article);
        return lanes;
    }

    private String refusal(Map<String, Object> giveaway) throws Exception {
        return sendWith(member("ga-writer"), giving, "안 되는 사다리", "giveaway", giveaway).body();
    }
}
