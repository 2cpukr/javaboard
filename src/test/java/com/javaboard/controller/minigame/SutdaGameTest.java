package com.javaboard.controller.minigame;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.repository.minigame.SutdaRoundRepository;
import com.javaboard.service.minigame.sutda.SutdaGame;
import com.javaboard.service.minigame.sutda.SutdaSettings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 섯다 (minigame.sutda.*): off by default (404, no icon), the bet taken when the cards are dealt, the computer's cards
 * not sent before the choice, winning, drawing, losing and folding paid as the rules say, each round settled once, the
 * refusals and the rounds left behind deleted. Usernames start with "sutda-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SutdaGameTest extends BoardWebTest {

    private static final String PAGE = "/games/sutda";

    @Autowired
    private SutdaGame game;
    @Autowired
    private SutdaRoundRepository rounds;

    @BeforeAll
    void seed() {
        members(Map.of("sutda-player", "섯다선수", "sutda-secret", "섯다비밀", "sutda-poor", "섯다가난",
                "sutda-range", "섯다범위", "sutda-limit", "섯다한도", "sutda-old", "섯다지난판", "sutda-tabs", "섯다두탭"));
        set("point.enabled", "true");
        set("point.login", "0");
        set(SutdaSettings.ENABLED_KEY, "true");
    }

    @AfterAll
    void off() {
        set(SutdaSettings.ENABLED_KEY, "false");
        set(SutdaSettings.DAILY_PLAYS_KEY, "20");
        set("point.enabled", "false");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }

    private void points(String username, long points) {
        jdbcTemplate.update("UPDATE users SET points = ? WHERE username = ?", points, username);
    }

    private long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    private String deal(HttpClient client, long bet) throws Exception {
        var answer = submitForm(client, PAGE, PAGE, Map.of("bet", bet));
        return answer.statusCode() == 302 ? page(client, location(answer)) : answer.body();
    }

    /** Presses 가기 ("go") or 죽기 ("fold") on the page as it is; with no cards on it, as an older page would. */
    private String choose(HttpClient client, String choice) throws Exception {
        return choose(client, choice, round(client));
    }

    /** The round the page's buttons are for; empty without cards. */
    private String round(HttpClient client) throws Exception {
        var found = Pattern.compile("name=\"round\" value=\"([^\"]+)\"").matcher(page(client, PAGE));
        return found.find() ? found.group(1) : "";
    }

    private String choose(HttpClient client, String choice, String round) throws Exception {
        var answer = submitForm(client, PAGE, PAGE + "/" + choice, Map.of("round", round));
        assertThat(answer.statusCode()).isEqualTo(302);
        return page(client, location(answer));
    }

    /** Swaps the dealt cards for known ones. */
    private void cards(String username, String cards) {
        assertThat(jdbcTemplate.update("UPDATE sutda_rounds SET cards = ? WHERE user_id = ?", cards, userId(username))).isEqualTo(1);
    }

    @Test
    void offByDefaultHidesThePageAndTheIcon() throws Exception {
        var member = member("sutda-range");
        set(SutdaSettings.ENABLED_KEY, "false");
        try {
            assertThat(get(browser(), PAGE).statusCode()).isEqualTo(404);
            assertThat(page(member, "/attendance")).doesNotContain("data-game=\"sutda\"");
        } finally {
            set(SutdaSettings.ENABLED_KEY, "true");
        }
        assertThat(page(member, "/attendance")).containsPattern("<a href=\"/games/sutda\" title=\"섯다\" [^>]*data-game=\"sutda\">\\s*<svg");
        assertThat(page(browser(), PAGE)).contains("게임 방법", "38광땡", "1.8배를 받아요.", "sutda-login")
                .doesNotContain("sutda-form", "sutda-choice", "data-reveal");
    }

    @Test
    void winningDrawingLosingAndFoldingArePaidByTheRules() throws Exception {
        points("sutda-player", 10_000);
        var player = member("sutda-player");

        assertThat(deal(player, 300)).contains("data-reveal=\"mine\"", "갈까요, 죽을까요?", "가기 (300점 더)", "남은 판 <b>19<",
                "내 포인트 <b>9,700점").doesNotContain("sutda-form");
        cards("sutda-player", "4,14,0,2");
        assertThat(page(player, PAGE)).as("the round waits, the cards standing").contains("38광땡", "3월 광", "8월 광")
                .doesNotContain("data-reveal");
        assertThat(choose(player, "go")).contains("이겼어요!</b> <span>1,080점을 받았어요.", "알리", "data-reveal=\"computers\"",
                "내 포인트 <b>10,480점", "한 판 더", "value=\"300\"");
        assertThat(points("sutda-player")).isEqualTo(10_480);

        deal(player, 200);
        cards("sutda-player", "8,10,9,11");
        assertThat(choose(player, "go")).contains("비겼어요.</b> <span>400점을 돌려받았어요.");
        assertThat(points("sutda-player")).isEqualTo(10_480);

        deal(player, 200);
        cards("sutda-player", "2,14,18,19");
        assertThat(choose(player, "go")).contains("졌어요.</b> <span>400점을 잃었어요.", "망통", "장땡");
        assertThat(points("sutda-player")).isEqualTo(10_080);

        deal(player, 200);
        assertThat(choose(player, "fold")).contains("죽었어요.</b> <span>200점을 잃었어요.");
        assertThat(points("sutda-player")).isEqualTo(9_880);

        // Settled once: the same button again changes nothing.
        assertThat(choose(player, "go")).contains("이미 끝난 판입니다.");
        assertThat(choose(player, "fold")).contains("이미 끝난 판입니다.");
        assertThat(points("sutda-player")).isEqualTo(9_880);

        var entries = jdbcTemplate.queryForList("SELECT h.delta_points, h.ref_action, h.ref_id FROM point_histories h "
                + "JOIN users u ON u.id = h.user_id WHERE u.username = 'sutda-player' ORDER BY h.id");
        assertThat(entries).extracting(entry -> entry.get("DELTA_POINTS"))
                .containsExactly(-300L, -300L, 1080L, -200L, -200L, 400L, -200L, -200L, -200L);
        assertThat(entries).allSatisfy(entry -> assertThat(entry).containsEntry("REF_ACTION", "MINIGAME"));
        assertThat((String) entries.getFirst().get("REF_ID")).startsWith("sutda:").endsWith(":1");
        assertThat((String) entries.getLast().get("REF_ID")).endsWith(":4");
        assertThat(jdbcTemplate.queryForObject("SELECT net_points FROM minigame_plays WHERE user_id = ? AND game = 'sutda'",
                Long.class, userId("sutda-player"))).as("won less lost, for the ranking").isEqualTo(-120);
    }

    /** Two tabs: the round of the older one is over, and the member holds the cards of the next (design review PR 810, D01). */
    @Test
    void anOlderTabsButtonsLeaveTheNextRoundAlone() throws Exception {
        points("sutda-tabs", 10_000);
        var player = member("sutda-tabs");
        deal(player, 300);
        var older = round(player);
        choose(player, "fold");
        deal(player, 500);
        assertThat(points("sutda-tabs")).isEqualTo(9_200);
        for (var round : new String[]{older, ""}) {
            for (var choice : new String[]{"go", "fold"}) {
                assertThat(choose(player, choice, round)).contains("이미 끝난 판입니다.", "가기 (500점 더)", "남은 판 <b>18<");
            }
        }
        // The same number of another day is another round.
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        assertThat(choose(player, "go", today.minusDays(1) + ":2")).contains("이미 끝난 판입니다.");
        assertThat(points("sutda-tabs")).isEqualTo(9_200);
        assertThat(choose(player, "fold")).contains("500점을 잃었어요.");
    }

    @Test
    void theComputersCardsAreNotSentBeforeTheChoice() throws Exception {
        points("sutda-secret", 10_000);
        var player = member("sutda-secret");
        deal(player, 200);
        cards("sutda-secret", "6,12,16,17");
        var waiting = page(player, PAGE);
        var shown = Pattern.compile("hwatu[^\"]*#c(\\d+)").matcher(waiting).results().map(match -> match.group(1)).toList();
        assertThat(shown).containsExactly("6", "12");
        assertThat(waiting).contains("1끗").doesNotContain("구땡");
        assertThat(choose(player, "fold")).contains("#c16", "#c17", "구땡");
    }

    @Test
    void refusedBetsTakeNothing() throws Exception {
        points("sutda-range", 10_000);
        var player = member("sutda-range");
        assertThat(deal(player, 100)).contains("포인트는 200~1000점 사이로 거세요.");
        assertThat(deal(player, 5000)).contains("포인트는 200~1000점 사이로 거세요.");
        assertThat(choose(player, "go")).contains("이미 끝난 판입니다.");
        assertThat(points("sutda-range")).isEqualTo(10_000);

        // A second deal from another tab while a round waits.
        deal(player, 200);
        var token = page(player, PAGE).replaceAll("(?s).*name=\"_csrf\" value=\"([^\"]+)\".*", "$1");
        assertThat(postForm(player, PAGE, Map.of("bet", 200, "_csrf", token)).body()).contains("받은 패로 먼저 가기나 죽기를 고르세요.");
        assertThat(points("sutda-range")).isEqualTo(9_800);
        assertThat(page(player, PAGE)).contains("남은 판 <b>19<");

        points("sutda-poor", 300);
        var poor = member("sutda-poor");
        assertThat(deal(poor, 200)).contains("가기까지 하려면 걸 포인트의 두 배가 있어야 합니다.");
        assertThat(points("sutda-poor")).isEqualTo(300);
        assertThat(page(poor, PAGE)).contains("남은 판 <b>20<", "sutda-form");

        // Spent elsewhere meanwhile: the round waits, and folding still works.
        points("sutda-poor", 400);
        deal(poor, 200);
        points("sutda-poor", 50);
        assertThat(choose(poor, "go")).contains("포인트가 부족합니다.", "sutda-choice");
        assertThat(points("sutda-poor")).isEqualTo(50);
        assertThat(choose(poor, "fold")).contains("죽었어요.");
    }

    @Test
    void theLastRoundOfTheDayMayBeFinished() throws Exception {
        set(SutdaSettings.DAILY_PLAYS_KEY, "1");
        try {
            points("sutda-limit", 10_000);
            var player = member("sutda-limit");
            assertThat(deal(player, 200)).contains("남은 판 <b>0<", "sutda-choice").doesNotContain("sutda-done");
            assertThat(choose(player, "go")).contains("sutda-done").doesNotContain("sutda-form");
        } finally {
            set(SutdaSettings.DAILY_PLAYS_KEY, "20");
        }
    }

    @Test
    void visitorsCannotPlay() throws Exception {
        var visitor = browser();
        assertThat(postForm(visitor, PAGE, Map.of("bet", 200)).statusCode()).isIn(302, 403);
        assertThat(postForm(visitor, PAGE + "/go", Map.of()).statusCode()).isIn(302, 403);
    }

    @Test
    void roundsNeverAnsweredAreDeletedAfterTheNextDay() throws Exception {
        points("sutda-old", 10_000);
        var player = member("sutda-old");
        deal(player, 200);
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        var id = Long.valueOf(userId("sutda-old"));
        jdbcTemplate.update("UPDATE sutda_rounds SET play_date = ? WHERE user_id = ?", today.minusDays(1), id);
        game.purge();
        assertThat(rounds.existsById(id)).as("yesterday's may still be finished").isTrue();
        jdbcTemplate.update("UPDATE sutda_rounds SET play_date = ? WHERE user_id = ?", today.minusDays(2), id);
        game.purge();
        assertThat(rounds.existsById(id)).isFalse();
        assertThat(points("sutda-old")).isEqualTo(9_800);
    }
}
