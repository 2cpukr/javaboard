package com.javaboard.controller.search;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.search.BoardSearchLogs;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Site search ({@code /search}) and board search: every word must be found in a post's title, content or comments,
 * relevance (title before content) or newest order, tabs per readable board, results only from boards the visitor
 * may read, words marked but always escaped, and site searches kept in the search statistics as board 0. Usernames
 * start with "srch-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteSearchTest extends BoardWebTest {

    @Autowired
    private BoardSearchLogs searchLogs;

    private Board members;
    private long both;
    private long split;
    private long single;
    private long inComment;
    private long secret;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("srch-writer", "검색쓴이", "srch-reader", "검색읽은이"));
        var group = openGroup("srch_group", "검색 그룹");
        var open = board(group, "srch_open", "검색 공개", true);
        members = board(group, "srch_members", "검색 회원", true);
        // Everyone may list the members' board, only members read it.
        allow("BOARD", members.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow("BOARD", members.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("BOARD", members.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
        var writer = member("srch-writer");
        split = write(writer, open, "스프링 이야기", "오늘은 자바빈 없이 지나간 하루");
        both = write(writer, open, "자바빈 스프링 입문 <b>굵게</b>", "부트 설정");
        single = write(writer, open, "스프링만 있는 글", "내용");
        inComment = write(writer, open, "기타 글", "내용");
        var path = "/boards/srch_open/" + inComment;
        submitForm(writer, path, path + "/comments", Map.of("content", "고양이 사진 올립니다"));
        secret = write(writer, members, "회원끼리 스프링 자바빈", "비밀");
    }

    private static String q(String words) {
        return URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    private String search(HttpClient client, String query) throws Exception {
        return page(client, "/search?q=" + q(query));
    }

    @Test
    void searchResultsAreNotForSearchEngines() throws Exception {
        var noindex = "<meta name=\"robots\" content=\"noindex\">";
        assertThat(search(browser(), "스프링")).contains(noindex);
        assertThat(page(browser(), "/boards/srch_open?q=" + q("스프링"))).contains(noindex);
        assertThat(page(browser(), "/boards/srch_open")).doesNotContain(noindex);
        assertThat(page(browser(), "/boards/srch_open/" + single)).doesNotContain(noindex);
    }

    @Test
    void everyWordIsFoundAndTitleMatchesComeFirst() throws Exception {
        var visitor = search(browser(), "스프링 자바빈");
        assertThat(visitor).contains("class=\"search-total\">2<")
                .satisfies(inOrder("/boards/srch_open/" + both + "\"", "/boards/srch_open/" + split + "\""))
                .doesNotContain("/boards/srch_open/" + single + "\"", "/boards/srch_members/" + secret + "\"")
                .contains("<mark class=\"search-mark", ">스프링</mark>", "&lt;b&gt;굵게&lt;/b&gt;")
                .doesNotContain("<b>굵게</b>");

        var member = search(member("srch-reader"), "스프링 자바빈");
        assertThat(member).contains("class=\"search-total\">3<", "/boards/srch_members/" + secret + "\"")
                .satisfies(inOrder("search-tab", "검색 공개", "2", "search-tab", "검색 회원", "1"));
        var onlyMembers = page(member("srch-reader"), "/search?q=" + q("스프링 자바빈") + "&board=" + members.getId());
        assertThat(onlyMembers).contains("/boards/srch_members/" + secret + "\"").doesNotContain("/boards/srch_open/" + both + "\"");
        var newest = page(browser(), "/search?q=" + q("스프링 자바빈") + "&sort=RECENT");
        assertThat(newest).satisfies(inOrder("/boards/srch_open/" + both + "\"", "/boards/srch_open/" + split + "\""));
        var visitorOnMembers = page(browser(), "/search?q=" + q("스프링 자바빈") + "&board=" + members.getId());
        assertThat(visitorOnMembers).as("a board the visitor cannot read is ignored")
                .doesNotContain("/boards/srch_members/" + secret + "\"").contains("class=\"search-total\">2<");
    }

    @Test
    void commentsAreSearchedOnTheSiteAndOnTheBoard() throws Exception {
        assertThat(search(browser(), "고양이")).contains("/boards/srch_open/" + inComment + "\"", "댓글에서 찾음");
        assertThat(page(browser(), "/boards/srch_open?q=" + q("고양이"))).contains("기타 글", "제목+내용+댓글");
        assertThat(page(browser(), "/boards/srch_open?field=TITLE_CONTENT&q=" + q("고양이"))).doesNotContain("기타 글");
        assertThat(page(browser(), "/boards/srch_open?field=TITLE&q=" + q("자바빈 스프링")))
                .contains("자바빈 스프링 입문").doesNotContain("스프링 이야기");
    }

    @Test
    void wordsShorterThanThreeLettersAreRefusedWithoutPgBigm() throws Exception {
        // H2 has no pg_bigm: even with the setting on, every word needs three letters, on the site and on a board.
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = 'search.bigram_enabled'");
        try {
            assertThat(search(browser(), "스프링 이야")).contains("검색어는 낱말마다 3글자 이상 입력하세요.")
                    .doesNotContain("search-results");
            assertThat(page(browser(), "/boards/srch_open?q=" + q("이야"))).contains("검색어는 낱말마다 3글자 이상 입력하세요.")
                    .doesNotContain("검색 결과");
            assertThat(search(browser(), "스프링")).doesNotContain("검색어는 낱말마다");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = 'search.bigram_enabled'");
        }
    }

    @Test
    void theHeaderHasTheSearchBoxAndSiteSearchesAreCounted() throws Exception {
        assertThat(page(browser(), "/")).contains("action=\"/search\"", "id=\"header-search-query\"");
        assertThat(page(browser(), "/search")).contains("id=\"page-search-query\"").doesNotContain("search-results");
        assertThat(search(browser(), "없는단어없는단어")).contains("검색된 글이 없습니다.");
        search(browser(), "통계용 검색어");
        searchLogs.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM search_logs WHERE board_id = 0 AND search_field = 'SITE' "
                + "AND keyword = '통계용 검색어'", Integer.class)).isEqualTo(1);
    }

    @Test
    void countsStopAtTheLimitAndShowAPlus() throws Exception {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '2' WHERE setting_key = 'search.count_limit'");
        try {
            var capped = search(browser(), "스프링");
            assertThat(capped).contains("class=\"search-total\">2+<").satisfies(inOrder("search-tab", "검색 공개", "2+"))
                    .contains("/boards/srch_open/", "href=\"/search?q=" + q("스프링") + "&amp;page=2\"", ">더 찾기</a>");
            assertThat(page(browser(), "/search?q=" + q("스프링") + "&page=2")).as("counted on: there are no more than three")
                    .contains("class=\"search-total\">3<", "/boards/srch_open/" + single + "\"").doesNotContain("더 찾기");

            jdbcTemplate.update("UPDATE boards SET page_rows = 2 WHERE code = 'srch_open'");
            assertThat(page(browser(), "/boards/srch_open?q=" + q("스프링"))).contains("<span>2+</span></span>", ">더 찾기</a>")
                    .contains("/boards/srch_open/" + single, "/boards/srch_open/" + both).doesNotContain("/boards/srch_open/" + split);
            assertThat(page(browser(), "/boards/srch_open?q=" + q("스프링") + "&page=2")).contains("<span>3</span></span>")
                    .contains("/boards/srch_open/" + split).doesNotContain("더 찾기", "/boards/srch_open/" + single);
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '500' WHERE setting_key = 'search.count_limit'");
            jdbcTemplate.update("UPDATE boards SET page_rows = 20 WHERE code = 'srch_open'");
        }
        assertThat(search(browser(), "스프링")).contains("class=\"search-total\">3<").doesNotContain("3+");
    }
}
