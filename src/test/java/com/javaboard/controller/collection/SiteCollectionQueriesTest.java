package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The site's 모음 costs the same however many posts it has, reads none of their whole text and is not
 * sent again unchanged; neither do its managers' screens cost more. Usernames start with "siteq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.settings.cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s", "javaboard.acl.rules-cache-ttl=60s"})
class SiteCollectionQueriesTest extends SiteCollectionWebTest {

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
        managers(admin, "siteq-third");
        var manager = member("siteq-third");
        add(admin, member("siteq-writer"), 2);
        openSite(admin, true);
        page(browser(), SITE);
        int visitor = statements(browser(), SITE);
        int reader = statements(manager, SITE);
        int desk = statements(manager, DESK);
        int adminDesk = statements(admin, ADMIN_DESK);
        add(manager, member("siteq-second"), 6);

        assertThat(page(browser(), SITE)).contains("사이트쿼리둘째");
        assertThat(statements(browser(), SITE)).isLessThanOrEqualTo(visitor);
        assertThat(statements(manager, SITE)).isLessThanOrEqualTo(reader);
        assertThat(statements(manager, DESK)).isLessThanOrEqualTo(desk);
        assertThat(statements(admin, ADMIN_DESK)).isLessThanOrEqualTo(adminDesk);
        for (var path : new String[]{SITE, ADMIN_DESK}) {
            assertThat(SqlLog.during(() -> page(admin, path))).as(path + ": the start of the text only")
                    .noneMatch(sql -> sql.contains("content_doc") && sql.contains("articles"));
        }

        var first = visit(SITE, null);
        var again = visit(SITE, first.headers().firstValue(HttpHeaders.ETAG).orElseThrow());
        assertThat(again.statusCode()).isEqualTo(304);
        press(admin, "/posts/" + jdbcTemplate.queryForObject("SELECT MAX(article_id) FROM post_collection_items", Long.class)
                + "/delete", Map.of());
        assertThat(visit(SITE, first.headers().firstValue(HttpHeaders.ETAG).orElseThrow()).statusCode())
                .as("a change shows on the very next page").isEqualTo(200);
    }

    @Test
    void moreManagersRunNoMoreStatementsOnTheAdminList() throws Exception {
        var admin = superAdministrator("siteq-list-super");
        managers(admin, "siteq-writer");
        page(admin, ADMIN_LIST);
        int one = statements(admin, ADMIN_LIST);
        managers(admin, "siteq-second", "siteq-third");
        assertThat(page(admin, ADMIN_LIST)).contains("사이트쿼리쓴이", "사이트쿼리둘째", "사이트쿼리셋째");
        assertThat(statements(admin, ADMIN_LIST)).isLessThanOrEqualTo(one);
    }

    /** Where the members' open collections are is read once for a while, not for each name or page. */
    @Test
    void theNicknameMenusReadTheOpenCollectionsOnce() throws Exception {
        siteSettings().put(CollectionSwitch.KEY, "true");
        var writer = member("siteq-writer");
        write(writer, board, "메뉴 쿼리 글", "본문");
        var list = "/boards/" + board.getCode();
        var reader = member("siteq-second");
        page(reader, list);
        assertThat(SqlLog.during(() -> page(reader, list))).noneMatch(sql -> sql.contains("post_collections"));
        put(writer, board, write(writer, board, "메뉴 쿼리 모음 글", "본문"));
        open(writer, true);
        assertThat(page(reader, list)).as("opened: at once").contains("data-member-collection=\"" + address("siteq-writer") + "\"");
    }

    private HttpResponse<String> visit(String path, String etag) throws Exception {
        var request = htmlRequest(path).GET();
        if (etag != null) {
            request.header(HttpHeaders.IF_NONE_MATCH, etag);
        }
        return browser().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void add(HttpClient admin, HttpClient writer, int count) throws Exception {
        for (int i = 0; i < count; i++) {
            pick(admin, board, write(writer, board, "사이트 쿼리 글 " + i, "쿼리 본문"));
        }
    }

    /** The fewest of a few loads: background jobs run too. */
    /** But for the member levels, which are kept in memory on a real site (not in tests). */
    private int statements(HttpClient client, String path) throws Exception {
        int fewest = Integer.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            fewest = Math.min(fewest, (int) SqlLog.during(() -> page(client, path)).stream()
                    .filter(sql -> !sql.contains(" from member_levels ")).count());
        }
        return fewest;
    }
}
