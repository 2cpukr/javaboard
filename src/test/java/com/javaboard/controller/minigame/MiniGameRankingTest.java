package com.javaboard.controller.minigame;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.minigame.MiniGamePlay;
import com.javaboard.domain.minigame.MiniGamePlayId;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.minigame.MiniGamePlayRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.MiniGameRankings;
import com.javaboard.service.minigame.snail.SnailSettings;
import com.javaboard.service.minigame.sutda.SutdaSettings;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 게임 순위 under the snail race and 섯다: today and last week (Monday to Sunday) by what was won less what was
 * lost, each game its own, ten members, below zero too, ties sharing a place, without administrators and withdrawn members,
 * for signed-in accounts only, and in the app for the games it has. Usernames start with "gamerank-". The points are
 * far above what other tests win, so their rounds of today come after.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MiniGameRankingTest extends BoardWebTest {

    private static final long MANY = 1_000_000;

    @Autowired
    private MiniGamePlayRepository rows;
    @Autowired
    private AdminUserRepository adminUsers;
    @Autowired
    private MiniGamePlays plays;
    @Autowired
    private MiniGameRankings rankings;

    @BeforeAll
    void seed() {
        members(IntStream.rangeClosed(1, 13).boxed().collect(Collectors.toMap(n -> "gamerank-" + n, n -> "게임순위" + n + "번")));
        adminUsers.save(new AdminUser(userRepository.findByUsername("gamerank-13").orElseThrow(), AdminRole.ADMIN));
        siteSettings().set("point.enabled", "true");
        siteSettings().set(SnailSettings.ENABLED_KEY, "true");
        siteSettings().set(SutdaSettings.ENABLED_KEY, "true");
    }

    @AfterEach
    void clean() {
        jdbcTemplate.update("DELETE FROM minigame_plays WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'gamerank-%')");
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE username LIKE 'gamerank-%'");
        rankings.forget();
    }

    @AfterAll
    void off() {
        siteSettings().set(SnailSettings.ENABLED_KEY, "false");
        siteSettings().set(SutdaSettings.ENABLED_KEY, "false");
        siteSettings().set("point.enabled", "false");
    }

    private void won(int member, String game, LocalDate day, long points) {
        var row = new MiniGamePlay(new MiniGamePlayId(Long.valueOf(userId("gamerank-" + member)), day, game));
        row.play();
        row.score(points);
        rows.save(row);
    }

    private static List<String> names(String json, String list) {
        return JsonPath.read(json, "$." + list + "[*].name");
    }

    private String ranking() throws Exception {
        rankings.forget();
        var answer = appCall("GET", "/api/v1/games/snail/ranking", appToken("gamerank-1", PASSWORD), null);
        assertThat(answer.statusCode()).isEqualTo(200);
        return answer.body();
    }

    @Test
    void eachGameShowsTodayAndLastWeekToMembersOnly() throws Exception {
        var today = plays.today();
        var monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
        won(1, "snail", today, MANY + 200);
        won(2, "snail", today, MANY + 1_234);
        won(3, "sutda", today, MANY);
        won(4, "snail", monday, MANY);
        won(4, "snail", monday.plusDays(6), 500);
        won(5, "snail", monday.minusDays(1), MANY * 2);

        var page = page(member("gamerank-1"), "/games/snail");
        assertThat(page).contains("게임 순위").doesNotContain("게임순위3번", "게임순위5번")
                .satisfies(inOrder("data-list=\"today\"", "게임순위2번", "+1,001,234점", "게임순위1번", "+1,000,200점",
                        "data-list=\"week\"", "게임순위4번", "+1,000,500점", "게임 방법"));
        assertThat(page(member("gamerank-1"), "/games/sutda")).contains("게임순위3번").doesNotContain("게임순위2번");
        assertThat(page(browser(), "/games/snail")).doesNotContain("게임 순위", "게임순위");
        assertThat(page(browser(), "/games/sutda")).doesNotContain("게임 순위", "게임순위");
    }

    @Test
    void tenMembersWithTiesSharingAPlace() throws Exception {
        var today = plays.today();
        for (int n = 1; n <= 11; n++) {
            won(n, "snail", today, n <= 2 ? MANY * 2 : MANY - n);
        }
        var json = ranking();
        assertThat(names(json, "today")).hasSize(10).contains("게임순위1번", "게임순위2번").endsWith("게임순위9번", "게임순위10번");
        assertThat(JsonPath.<List<Integer>>read(json, "$.today[*].rank")).startsWith(1, 1, 3, 4);
    }

    /** The first of the day may well be below zero (user decision 2026-12-29). */
    @Test
    void whoLostMoreThanTheyWonIsInItToo() throws Exception {
        var sunday = plays.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(1);
        won(6, "sutda", sunday, -1_010);
        won(7, "sutda", sunday, 0);
        rankings.forget();
        assertThat(page(member("gamerank-1"), "/games/sutda"))
                .satisfies(inOrder("data-list=\"week\"", "게임순위7번", ">0점", "게임순위6번", ">-1,010점"));
    }

    @Test
    void administratorsAndWithdrawnMembersAreLeftOut() throws Exception {
        won(1, "snail", plays.today(), MANY);
        won(2, "snail", plays.today(), MANY);
        won(13, "snail", plays.today(), MANY);
        jdbcTemplate.update("UPDATE users SET status = 'WITHDRAWN' WHERE username = 'gamerank-2'");
        assertThat(names(ranking(), "today")).contains("게임순위1번").doesNotContain("게임순위2번", "게임순위13번", "탈퇴한 회원");
    }

    @Test
    void theAppReadsItSignedInAndOnlyForGamesItHas() throws Exception {
        assertThat(appCall("GET", "/api/v1/games/snail/ranking", null, null).statusCode()).isEqualTo(401);
        var token = appToken("gamerank-1", PASSWORD);
        assertThat(appCall("GET", "/api/v1/games/sutda/ranking", token, null).statusCode()).isEqualTo(404);
        siteSettings().set(SnailSettings.ENABLED_KEY, "false");
        try {
            assertThat(appCall("GET", "/api/v1/games/snail/ranking", token, null).statusCode()).isEqualTo(404);
        } finally {
            siteSettings().set(SnailSettings.ENABLED_KEY, "true");
        }
    }

    /** Points stay for last week's ranking, older rows and those without a score do not. */
    @Test
    void onlyWhatTheRankingNeedsIsKept() {
        var wednesday = LocalDate.of(2020, 1, 15);
        won(1, "snail", LocalDate.of(2020, 1, 5), 100);
        won(2, "snail", LocalDate.of(2020, 1, 6), 100);
        var unranked = new MiniGamePlay(new MiniGamePlayId(Long.valueOf(userId("gamerank-3")), LocalDate.of(2020, 1, 14), "comment-bot"));
        unranked.play();
        rows.save(unranked);
        won(4, "snail", LocalDate.of(2020, 1, 14), -100);
        won(5, "snail", wednesday, 0);
        plays.purgeBefore(wednesday);
        assertThat(jdbcTemplate.queryForList("SELECT u.username FROM minigame_plays p JOIN users u ON u.id = p.user_id "
                + "WHERE u.username LIKE 'gamerank-%' ORDER BY u.username", String.class))
                .containsExactly("gamerank-2", "gamerank-4", "gamerank-5");
    }
}
