package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollectionFirstPage;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A site collection as the first page costs the same however many posts it has, reads none of their whole text and is not
 * sent again unchanged; neither does the manager's screen cost more. Usernames start with "siteq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.settings.cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s", "javaboard.acl.rules-cache-ttl=60s"})
class SiteCollectionQueriesTest extends SiteCollectionWebTest {

    private static final String LIST = "/admin/site-collections";

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("siteq-writer", "사이트쿼리쓴이", "siteq-second", "사이트쿼리둘째", "siteq-third", "사이트쿼리셋째"));
        board = collected(openGroup("siteq_group", "사이트 쿼리 그룹"), "siteq_board", "사이트 쿼리 게시판");
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
    }

    @Test
    void morePostsRunNoMoreStatements() throws Exception {
        var admin = superAdministrator("siteq-super");
        long id = make(admin, "쿼리 모음", null);
        add(admin, id, member("siteq-writer"), 2);
        openSite(admin, id, true);
        siteSettings().put(SiteCollectionFirstPage.KEY, String.valueOf(id));
        try {
            page(browser(), "/");
            int visitor = statements(browser(), "/");
            int all = statements(browser(), "/site-collections");
            int manage = statements(admin, desk(admin, id));
            add(admin, id, member("siteq-second"), 6);

            assertThat(page(browser(), "/")).contains("<h1>쿼리 모음</h1>", "사이트쿼리둘째");
            assertThat(statements(browser(), "/")).isLessThanOrEqualTo(visitor);
            assertThat(statements(browser(), "/site-collections")).isLessThanOrEqualTo(all);
            assertThat(statements(admin, desk(admin, id))).isLessThanOrEqualTo(manage);
            for (var path : new String[]{"/", "/site-collections", desk(admin, id)}) {
                assertThat(SqlLog.during(() -> page(admin, path))).as(path + ": the start of the text only")
                        .noneMatch(sql -> sql.contains("content_doc") && sql.contains("articles"));
            }

            var first = visit("/", null);
            var again = visit("/", first.headers().firstValue(HttpHeaders.ETAG).orElseThrow());
            assertThat(again.statusCode()).isEqualTo(304);
            press(admin, id, "/posts/" + jdbcTemplate.queryForObject("SELECT MAX(article_id) FROM post_collection_items", Long.class)
                    + "/delete", Map.of());
            assertThat(visit("/", first.headers().firstValue(HttpHeaders.ETAG).orElseThrow()).statusCode())
                    .as("a change shows on the very next page").isEqualTo(200);
        } finally {
            siteSettings().put(SiteCollectionFirstPage.KEY, SiteCollectionFirstPage.LATEST);
        }
    }

    /** The list administrators keep names each manager and counts each collection's posts, in one query for all. */
    @Test
    void moreCollectionsRunNoMoreStatementsOnTheAdminList() throws Exception {
        var admin = superAdministrator("siteq-list-super");
        long first = make(admin, "목록 모음 하나", "siteq-writer");
        add(admin, first, member("siteq-writer"), 2);
        page(admin, LIST);
        int few = statements(admin, LIST);
        make(admin, "목록 모음 둘", "siteq-second");
        make(admin, "목록 모음 셋", "siteq-third");
        make(admin, "목록 모음 넷", null);

        assertThat(statements(admin, LIST)).isLessThanOrEqualTo(few);
        var list = page(admin, LIST);
        assertThat(list).contains(row("목록 모음 하나", "siteq-writer"), row("목록 모음 둘", "siteq-second"),
                "사이트쿼리쓴이", "사이트쿼리둘째", "사이트쿼리셋째");
        var posts = Pattern.compile("collection-row\"[^>]*data-name=\"(목록 모음 [^\"]+)\".*?tabular-nums[^>]*>(\\d+)개<", Pattern.DOTALL)
                .matcher(list).results().map(found -> found.group(1) + ": " + found.group(2)).toList();
        assertThat(posts).containsExactly("목록 모음 하나: 2", "목록 모음 둘: 0", "목록 모음 셋: 0", "목록 모음 넷: 0");
    }

    private static String row(String title, String manager) {
        return "data-name=\"" + title + "\" data-manager=\"" + manager + "\"";
    }

    private HttpResponse<String> visit(String path, String etag) throws Exception {
        var request = htmlRequest(path).GET();
        if (etag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, etag);
        }
        return browser().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void add(HttpClient admin, long id, HttpClient writer, int count) throws Exception {
        for (int i = 0; i < count; i++) {
            pick(admin, id, board, write(writer, board, "사이트 쿼리 글 " + i, "쿼리 본문"));
        }
    }

    /** The fewest of a few loads: background jobs run too. */
    private int statements(HttpClient client, String path) throws Exception {
        int fewest = Integer.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            fewest = Math.min(fewest, SqlLog.during(() -> page(client, path)).size());
        }
        return fewest;
    }
}
