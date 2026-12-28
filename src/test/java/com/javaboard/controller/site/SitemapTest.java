package com.javaboard.controller.site;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.board.skin.JobBoardSkin;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * /sitemap.xml lists what a visitor may open, and nothing else: each post left out here is one a visitor is refused. Codes
 * start with "smap_", usernames with "smap-". Nothing is kept between requests in tests ({@code javaboard.sitemap}; what
 * is kept: SitemapCacheTest).
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SitemapTest extends BoardWebTest {

    @Autowired
    private BoardPointSettingsRepository points;

    @Autowired
    private ArticleRepository articles;

    private Board open;
    private Board members;
    private Board own;
    private Board lines;
    private Board jobs;
    private Board paid;

    @BeforeAll
    void seed() {
        members(Map.of("smap-writer", "사이트맵쓴이"));
        var group = openGroup("smap_group", "사이트맵 그룹");
        open = board(group, "smap_open", "사이트맵 공개", true);
        own = board(group, "smap_own", "사이트맵 문의", true);
        jdbcTemplate.update("UPDATE boards SET list_scope = ? WHERE id = ?", ListScope.OWN.name(), own.getId());
        lines = withSkin(board(group, "smap_lines", "사이트맵 한줄", true), OneLineBoardSkin.ID);
        jobs = withSkin(board(group, "smap_jobs", "사이트맵 구인", true), JobBoardSkin.ID);
        paid = board(group, "smap_paid", "사이트맵 유료", true);
        var closed = groupRepository.save(new BoardGroup("smap_members", "사이트맵 회원", 0, true));
        members = board(closed, "smap_members", "사이트맵 회원만", true);
    }

    private Board withSkin(Board board, String skin) {
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", skin, board.getId());
        return board;
    }

    private long post(Board board) {
        var writer = userRepository.findByUsername("smap-writer").orElseThrow();
        return transactionTemplate.execute(status -> {
            var post = articles.save(Article.post(board, writer, "사이트맵 글", "본문", false));
            post.startThread();
            return post.getId();
        });
    }

    private static String path(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    /** Every address the index leads to, as paths on this site; each file must be well-formed. */
    private List<String> listed() throws Exception {
        var paths = new ArrayList<String>();
        for (var file : locations("/sitemap.xml")) {
            paths.addAll(locations(file));
        }
        return paths;
    }

    private List<String> locations(String path) throws Exception {
        var response = get(browser(), path);
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        assertThat(response.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValueSatisfying(type ->
                assertThat(type).startsWith("application/xml"));
        assertThat(response.headers().allValues("Content-Security-Policy")).as("one policy, for the browser's own look of XML")
                .containsExactly("default-src 'none'; style-src 'unsafe-inline'; img-src data:; frame-ancestors 'none'");
        var found = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new InputSource(new StringReader(response.body()))).getElementsByTagName("loc");
        var paths = new ArrayList<String>();
        for (int i = 0; i < found.getLength(); i++) {
            var address = found.item(i).getTextContent();
            assertThat(address).startsWith("http://localhost:" + port + "/");
            paths.add(address.substring(("http://localhost:" + port).length()));
        }
        return paths;
    }

    @Test
    void listsWhatAVisitorMayOpenAndNothingElse() throws Exception {
        var charging = new BoardPointSettings(paid.getId());
        charging.change(true, 0, -5, 0, 0, 0, 0);
        points.save(charging);
        long shown = post(open);
        long secret = post(open);
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        long job = post(jobs);
        long overJob = post(jobs);
        jdbcTemplate.update("UPDATE articles SET extra_1 = ? WHERE id = ?", JobBoardSkin.CLOSED, overJob);
        long lateJob = post(jobs);
        jdbcTemplate.update("UPDATE articles SET extra_date_1 = ? WHERE id = ?", LocalDate.parse("2020-01-01"), lateJob);

        var listed = listed();
        assertThat(listed).contains("/", "/boards/smap_open", "/boards/smap_jobs", "/boards/smap_lines",
                        path(open, shown), path(jobs, job)).doesNotHaveDuplicates()
                .doesNotContain("/boards/smap_members", "/boards/smap_own");
        var closed = List.of(path(open, secret), path(jobs, overJob), path(jobs, lateJob), path(members, post(members)),
                path(own, post(own)), path(paid, post(paid)));
        assertThat(listed()).doesNotContainAnyElementsOf(closed).doesNotContain(path(lines, post(lines)));
        for (var path : closed) {
            var response = get(browser(), path);
            // A job that is over shows a notice in place of its text, which asks search engines not to list it.
            assertThat(response.statusCode() != 200 || response.body().contains("<meta name=\"robots\" content=\"noindex\">"))
                    .as("closed to a visitor: " + path).isTrue();
        }
        for (var path : List.of(path(open, shown), path(jobs, job))) {
            assertThat(page(browser(), path)).as("the address the page calls its own")
                    .contains("<link rel=\"canonical\" href=\"http://localhost:" + port + path + "\"");
        }
    }

    @Test
    void aPostTellsWhenItLastChanged() throws Exception {
        long id = post(open);
        jdbcTemplate.update("UPDATE articles SET updated_at = TIMESTAMP '2026-03-04 09:00:00' WHERE id = ?", id);
        var file = locations("/sitemap.xml").getLast();
        var changed = Instant.parse("2026-03-04T00:00:00Z"); // 09:00 in the storage time zone, Asia/Seoul
        assertThat(get(browser(), file).body()).contains(path(open, id) + "</loc><lastmod>" + changed + "</lastmod>");
    }

    @Test
    void aFileThatDoesNotExistIsNotFound() throws Exception {
        post(open);
        assertThat(get(browser(), "/sitemap-posts-999999999.xml").statusCode()).isEqualTo(404);
    }

    @Test
    void robotsTxtLeadsToIt() throws Exception {
        assertThat(get(browser(), "/robots.txt").body()).endsWith("\n\nSitemap: http://localhost:" + port + "/sitemap.xml\n");
    }
}
