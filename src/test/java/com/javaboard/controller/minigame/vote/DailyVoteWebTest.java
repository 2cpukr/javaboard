package com.javaboard.controller.minigame.vote;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.minigame.vote.DailyVotePicker;
import com.javaboard.service.minigame.vote.DailyVoteSettings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

/** What the tests of the daily vote share: turning it on, pressing things on its page, and an empty start. Usernames start with "vote". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class DailyVoteWebTest extends BoardWebTest {

    protected static final String PAGE = "/games/vote";

    @Autowired
    protected DailyVotePicker picker;

    void open() {
        set("point.enabled", "true");
        set("point.login", "0");
        set(DailyVoteSettings.ENABLED_KEY, "true");
        // As few as the members of the tests; the defaults are 10, 10 and 1.
        set(DailyVoteSettings.MIN_RECOMMENDS_KEY, "3");
        set(DailyVoteSettings.REPORTS_KEY, "3");
        set(DailyVoteSettings.DAILY_RECOMMENDS_KEY, "3");
    }

    @AfterAll
    void off() {
        clear();
        set(DailyVoteSettings.ENABLED_KEY, "false");
        set(DailyVoteSettings.MIN_RECOMMENDS_KEY, "10");
        set(DailyVoteSettings.REPORTS_KEY, "10");
        set(DailyVoteSettings.DAILY_RECOMMENDS_KEY, "1");
        set("point.enabled", "false");
    }

    @BeforeEach
    void clear() {
        // The schema the tests build has no ON DELETE CASCADE.
        jdbcTemplate.update("DELETE FROM daily_vote_ballots");
        jdbcTemplate.update("DELETE FROM daily_vote_photos");
        jdbcTemplate.update("DELETE FROM daily_vote_marks");
        jdbcTemplate.update("DELETE FROM board_reports WHERE target_type = 'VOTE'");
        jdbcTemplate.update("DELETE FROM daily_votes");
        jdbcTemplate.update("DELETE FROM daily_vote_candidates");
        jdbcTemplate.update("DELETE FROM point_once WHERE ref_type = 'DAILY_VOTE'");
        jdbcTemplate.update("DELETE FROM point_histories WHERE ref_type = 'DAILY_VOTE'");
        jdbcTemplate.update("UPDATE users SET points = 0 WHERE username LIKE 'vote%'");
        // The same question of the stock comes next in every test, never the one the tests give as a member's candidate.
        jdbcTemplate.update("UPDATE daily_vote_questions SET used_on = NULL");
        jdbcTemplate.update("UPDATE daily_vote_questions SET used_on = ? WHERE choice_a = '공랭'", today());
    }

    protected void set(String key, String value) {
        siteSettings().set(key, value);
    }

    protected long id(String username) {
        return jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
    }

    protected long points(String username) {
        return jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = ?", Long.class, username);
    }

    protected long number(String sql, Object... values) {
        return jdbcTemplate.queryForObject(sql, Long.class, values);
    }

    /** Presses something on the page; what the page then says. */
    protected String send(HttpClient client, String path, Map<String, ?> values) throws Exception {
        var answer = submitForm(client, PAGE, path, values);
        return answer.statusCode() == 302 ? page(client, location(answer)) : answer.body();
    }

    protected String add(HttpClient client, String a, String b) throws Exception {
        return send(client, PAGE + "/candidates", Map.of("choiceA", a, "choiceB", b));
    }

    protected long candidate(String a) {
        return number("SELECT id FROM daily_vote_candidates WHERE choice_a = ?", a);
    }

    protected String recommend(String member, long candidate, boolean on) throws Exception {
        return send(member(member), PAGE + "/candidates/" + candidate + "/recommend", Map.of("on", on));
    }

    protected String report(String member, long candidate) throws Exception {
        return send(member(member), PAGE + "/candidates/" + candidate + "/report", Map.of());
    }

    protected String vote(HttpClient client, String choice) throws Exception {
        page(client, PAGE);
        return send(client, PAGE, Map.of("vote", number("SELECT max(id) FROM daily_votes"), "choice", choice));
    }

    protected LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    protected void give(String username, int points) {
        jdbcTemplate.update("UPDATE users SET points = ? WHERE username = ?", points, username);
    }

    /** Accounts stay from one test to the next. */
    protected void makeAdmin() {
        if (number("SELECT count(*) FROM users WHERE username = 'vote-admin'") == 0) {
            menuAdmin("vote-admin", PASSWORD);
        }
    }
}
