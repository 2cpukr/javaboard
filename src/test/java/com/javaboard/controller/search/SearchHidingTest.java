package com.javaboard.controller.search;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.app.site.AppSearchController;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.search.BoardSearchLogs;
import com.javaboard.service.search.PopularSearches;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hiding without refusing (admin 금지어): posts with a search-hidden word stay on their board but leave board and site
 * search results; the search page's popular keywords (off by default) show only keywords searched by 3 or more people in the last 7
 * days, without popular-hidden or search banned words, on the web and in the app API. Usernames start with "shid-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchHidingTest extends BoardWebTest {

    @Autowired private SettingCache settingCache;

    @Autowired
    private WordFilter wordFilter;
    @Autowired
    private PopularSearches popular;
    @Autowired
    private com.javaboard.config.StorageTimeZone storageTimeZone;

    private long plain;
    private long hidden;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("shid-writer", "숨김쓴이"));
        var board = board(openGroup("shid_group", "숨김 그룹"), "shid_board", "숨김 게시판", true);
        var writer = member("shid-writer");
        plain = write(writer, board, "두리안 추첨합니다", "맛있어요");
        hidden = write(writer, board, "두리안 판매", "도매가광고 문의 주세요");
    }

    private void setList(WordFilterList list, String words) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", words, list.settingKey());
        var event = new SiteSettingChangedEvent(list.settingKey());
        settingCache.onSaved(event);
        popular.onSaved(event);
    }

    private static String q(String words) {
        return URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    @Test
    void postsWithAHiddenWordLeaveSearchResultsButStayOnTheirBoard() throws Exception {
        setList(WordFilterList.SEARCH_HIDDEN, "도매가광고");
        try {
            assertThat(page(browser(), "/search?q=" + q("두리안"))).contains("/boards/shid_board/" + plain + "\"", "class=\"search-total\">1<")
                    .doesNotContain("/boards/shid_board/" + hidden + "\"");
            assertThat(page(browser(), "/boards/shid_board?q=" + q("두리안"))).contains("/boards/shid_board/" + plain)
                    .doesNotContain("/boards/shid_board/" + hidden);
            assertThat(page(browser(), "/boards/shid_board")).as("still listed")
                    .contains("/boards/shid_board/" + plain, "/boards/shid_board/" + hidden);
            assertThat(page(browser(), "/boards/shid_board/" + hidden)).contains("두리안 판매");
        } finally {
            setList(WordFilterList.SEARCH_HIDDEN, "");
        }
        assertThat(page(browser(), "/boards/shid_board?q=" + q("두리안 판매"))).contains("/boards/shid_board/" + hidden);
    }

    @Test
    void everyWordOfAListHidesAsItIsTyped() throws Exception {
        var board = boardRepository.findByCode("shid_board").orElseThrow();
        var writer = member("shid-writer");
        long kept = write(writer, board, "무화과 1000 할인", "보통 글 (광고 아님)");
        long byTitle = write(writer, board, "무화과 100%_할인", "제목에 있는 글");
        long byContent = write(writer, board, "무화과 상자", "본문에 [AD].Best 있는 글");
        setList(WordFilterList.SEARCH_HIDDEN, "없는낱말\n100%_할인\n(광고)\n[ad].best");
        try {
            for (var path : java.util.List.of("/search?q=", "/boards/shid_board?q=")) {
                assertThat(page(browser(), path + q("무화과"))).as(path).contains("/boards/shid_board/" + kept)
                        .doesNotContain("/boards/shid_board/" + byTitle, "/boards/shid_board/" + byContent);
            }
        } finally {
            setList(WordFilterList.SEARCH_HIDDEN, "");
        }
        assertThat(page(browser(), "/search?q=" + q("무화과"))).contains("/boards/shid_board/" + byTitle, "/boards/shid_board/" + byContent);
    }

    @Test
    void popularKeywordsAreCommonAndNotHidden() throws Exception {
        var today = LocalDate.now(storageTimeZone.zone());
        for (var row : Map.of("망고빙수", 90L, "옆집주소", 2L, "숨길키워드", 80L, "금지검색", 70L).entrySet()) {
            jdbcTemplate.update("INSERT INTO daily_search_stats (stat_date, board_id, keyword, search_count) VALUES (?, ?, ?, ?)",
                    today, BoardSearchLogs.SITE_BOARD_ID, row.getKey(), row.getValue());
        }
        assertThat(page(browser(), "/search")).as("off until an administrator turns it on").doesNotContain("id=\"popular-searches\"");
        assertThat(appCall("GET", AppSearchController.POPULAR_PATH, null, null).body()).isEqualTo("{\"keywords\":[]}");
        setPopularSize("10");
        setList(WordFilterList.POPULAR_HIDDEN, "숨길");
        setList(WordFilterList.SEARCH, "금지검색");
        try {
            var search = page(browser(), "/search");
            assertThat(search).contains("id=\"popular-searches\"", ">망고빙수</a>", "href=\"/search?q=")
                    .as("fewer than 3 people, hidden or banned").doesNotContain("옆집주소", "숨길키워드", "금지검색");
            var app = appCall("GET", AppSearchController.POPULAR_PATH, null, null);
            assertThat(app.statusCode()).as("open without signing in").isEqualTo(200);
            assertThat(app.body()).contains("\"망고빙수\"").doesNotContain("옆집주소", "숨길키워드", "금지검색");
        } finally {
            setList(WordFilterList.POPULAR_HIDDEN, "");
            setList(WordFilterList.SEARCH, "");
        }
        assertThat(page(browser(), "/search")).contains(">숨길키워드</a>");
        setPopularSize("0");
    }

    private void setPopularSize(String size) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", size, PopularSearches.KEY);
        popular.onSaved(new SiteSettingChangedEvent(PopularSearches.KEY));
    }
}
