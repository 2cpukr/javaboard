package com.javaboard.controller.admin.search;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.search.BoardSearchLogs;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Board searches are recorded for the search statistics: every first-page search (robots never) in
 * {@code search_logs} without anything identifying the person, each keyword once per person, day and board in
 * {@code daily_search_stats}, shown to administrators with the menu on /admin/search-stats; old rows go after the
 * retention period.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchStatsTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private BoardSearchLogs searchLogs;

    private Board cats;
    private Board dogs;

    @BeforeAll
    void seed() {
        members(Map.of("search-member", "검색회원"));
        var group = openGroup("search_group", "검색 그룹");
        cats = board(group, "search_cats", "고양이 게시판", true);
        dogs = board(group, "search_dogs", "강아지 게시판", true);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("search-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("search-plain-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    @BeforeEach
    void clear() {
        searchLogs.flush();
        jdbcTemplate.update("DELETE FROM search_logs");
        jdbcTemplate.update("DELETE FROM daily_search_stats");
    }

    private static String newBrowser() {
        return "Mozilla/5.0 Search-" + UUID.randomUUID();
    }

    private void search(HttpClient client, String userAgent, Board board, String query) throws Exception {
        searchRaw(client, userAgent, board, "field=TITLE_CONTENT&q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
    }

    private void searchRaw(HttpClient client, String userAgent, Board board, String queryString) throws Exception {
        var page = client.send(htmlRequest("/boards/" + board.getCode() + "?" + queryString)
                .setHeader(HttpHeaders.USER_AGENT, userAgent).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).as(page.body()).isEqualTo(200);
        // Searches are written in batches; the test writes them at once.
        searchLogs.flush();
    }

    private long people(Board board, String keyword) {
        var counts = jdbcTemplate.queryForList("SELECT search_count FROM daily_search_stats WHERE board_id = ? AND keyword = ?",
                Long.class, board.getId(), keyword);
        return counts.isEmpty() ? 0 : counts.getFirst();
    }

    private int logRows() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM search_logs", Integer.class);
    }

    @Test
    void everyFirstPageSearchIsLoggedWithoutWhoSearched() throws Exception {
        var browser = newBrowser();
        searchRaw(browser(), browser, cats, "field=TITLE&q=" + URLEncoder.encode("  고양이 사료통 ", StandardCharsets.UTF_8));
        searchRaw(browser(), browser, cats, "page=2&field=TITLE&q=" + URLEncoder.encode("고양이 사료통", StandardCharsets.UTF_8));
        searchRaw(browser(), browser, cats, "field=TITLE&q=");
        search(browser(), "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)", cats, "고양이");
        assertThat(logRows()).isEqualTo(1);
        var row = jdbcTemplate.queryForMap("SELECT * FROM search_logs");
        assertThat(row).containsEntry("BOARD_ID", cats.getId()).containsEntry("SEARCH_FIELD", "TITLE")
                .containsEntry("KEYWORD", "고양이 사료통").containsEntry("IS_MEMBER", false)
                .containsEntry("RESULT_COUNT", 0)
                .containsOnlyKeys("ID", "BOARD_ID", "SEARCH_FIELD", "KEYWORD", "IS_MEMBER", "RESULT_COUNT", "CREATED_AT");

        var member = member("search-member");
        search(member, newBrowser(), dogs, "산책길");
        assertThat(jdbcTemplate.queryForObject("SELECT is_member FROM search_logs WHERE keyword = '산책길'", Boolean.class)).isTrue();
    }

    @Test
    void eachPersonCountsOnceADayPerBoardAndKeyword() throws Exception {
        var first = newBrowser();
        search(browser(), first, cats, "Cat  Food");
        search(browser(), first, cats, "cat food");
        search(browser(), first, dogs, "cat food");
        search(browser(), newBrowser(), cats, "CAT FOOD");
        var member = member("search-member");
        search(member, newBrowser(), cats, "cat food");
        search(member, newBrowser(), cats, "cat food");
        // An author search is logged but is not a keyword.
        searchRaw(browser(), first, cats, "field=AUTHOR&q=" + URLEncoder.encode("검색회원", StandardCharsets.UTF_8));

        assertThat(logRows()).isEqualTo(7);
        assertThat(people(cats, "cat food")).isEqualTo(3);
        assertThat(people(dogs, "cat food")).isEqualTo(1);
        assertThat(people(cats, "검색회원")).isZero();
    }

    @Test
    void administratorsReadPopularKeywordsAndRecentSearches() throws Exception {
        for (int i = 0; i < 3; i++) {
            search(browser(), newBrowser(), cats, "츄르간식");
        }
        search(browser(), newBrowser(), cats, "캣타워");
        search(browser(), newBrowser(), dogs, "산책줄");
        var admin = browser();
        login(admin, "search-admin", PASSWORD);

        var all = get(admin, "/admin/search-stats").body();
        assertThat(all.indexOf(">츄르간식<")).isPositive().isLessThan(all.indexOf(">캣타워<"));
        assertThat(all).contains("산책줄", "이 기간 검색 5회 중 최근 50건", "고양이 게시판", "제목+내용", "비회원",
                "검색 기록은 90일 동안 보관합니다");
        assertThat(all.split("class=\"popular-row\"", -1)).hasSize(4);

        var dogsOnly = get(admin, "/admin/search-stats?board=" + dogs.getId()).body();
        assertThat(dogsOnly).contains("산책줄", "이 기간 검색 1회").doesNotContain(">츄르간식<");
        var past = get(admin, "/admin/search-stats?from=2020-01-01&to=2020-01-31").body();
        assertThat(past).contains("이 기간에 검색한 내역이 없습니다.", "value=\"2020-01-01\"");

        var plain = browser();
        login(plain, "search-plain-admin", PASSWORD);
        assertThat(get(plain, "/admin/search-stats").statusCode()).isEqualTo(403);
        assertThat(get(plain, "/admin/dashboard").body()).doesNotContain("/admin/search-stats");
    }

    @Test
    void eachSearchKeepsItsResultCountAndKeywordsWithoutResultsAreListed() throws Exception {
        var member = member("search-member");
        write(member, dogs, "리드줄 추천", "튼튼한 리드줄");
        write(member, dogs, "리드줄 후기", "가벼운 리드줄");
        search(browser(), newBrowser(), dogs, "리드줄");
        search(browser(), newBrowser(), dogs, "개껌류");
        search(browser(), newBrowser(), dogs, "개껌류");
        search(browser(), newBrowser(), cats, "Hairball");
        var site = browser().send(htmlRequest("/search?q=" + URLEncoder.encode("리드줄", StandardCharsets.UTF_8))
                .setHeader(HttpHeaders.USER_AGENT, newBrowser()).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(site.statusCode()).isEqualTo(200);
        searchLogs.flush();
        assertThat(jdbcTemplate.queryForList("SELECT keyword || ':' || result_count FROM search_logs ORDER BY id", String.class))
                .containsExactly("리드줄:2", "개껌류:0", "개껌류:0", "Hairball:0", "리드줄:2");

        var admin = browser();
        login(admin, "search-admin", PASSWORD);
        var page = get(admin, "/admin/search-stats").body();
        assertThat(page).contains("결과가 없는 검색어", "class=\"recent-results");
        assertThat(page.split("class=\"missing-row\"", -1)).hasSize(3);
        assertThat(page.indexOf(">개껌류<")).isPositive().isLessThan(page.indexOf(">hairball<"));
        assertThat(get(admin, "/admin/search-stats?board=" + cats.getId()).body()).contains(">hairball<")
                .doesNotContain(">개껌류<");
    }

    @Test
    void searchRowsGoAfterTheRetentionPeriodButTheKeywordCountsStay() throws Exception {
        search(browser(), newBrowser(), cats, "오래된 검색어");
        search(browser(), newBrowser(), cats, "새로운 검색어");
        jdbcTemplate.update("UPDATE search_logs SET created_at = ? WHERE keyword = '오래된 검색어'",
                Timestamp.from(Instant.now().minus(100, ChronoUnit.DAYS)));
        searchLogs.removeOldLogs();
        assertThat(jdbcTemplate.queryForList("SELECT keyword FROM search_logs", String.class)).containsExactly("새로운 검색어");
        assertThat(people(cats, "오래된 검색어")).isEqualTo(1);

        var refused = sendJson("PUT", "/api/admin/settings", "search-admin", PASSWORD, """
                {"settingKey":"search.log_retention_days","settingValue":"0","valueType":"NUMBER"}""");
        assertThat(refused.statusCode()).isEqualTo(400);
        var saved = sendJson("PUT", "/api/admin/settings", "search-admin", PASSWORD, """
                {"settingKey":"search.log_retention_days","settingValue":"1","valueType":"NUMBER"}""");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        try {
            assertThat(searchLogs.retentionDays()).isEqualTo(1);
        } finally {
            sendJson("PUT", "/api/admin/settings", "search-admin", PASSWORD, """
                    {"settingKey":"search.log_retention_days","settingValue":"90","valueType":"NUMBER"}""");
        }
    }
}
