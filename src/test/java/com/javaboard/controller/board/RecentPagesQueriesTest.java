package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.BoardPostCounts;
import com.javaboard.support.SqlLog;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 최근 게시글 is read once for the members who may list the same boards ({@code RecentPages}): each still sees which posts
 * are their own, a new post at once, and nothing of a board they may not list. Usernames start with "rpq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.board.visitor-cache=true"})
class RecentPagesQueriesTest extends BoardWebTest {

    @Autowired
    private BoardPostCounts counts;

    private Board board;
    private HttpClient writer;
    private HttpClient reader;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("rpq-writer", "모아글쓴이", "rpq-reader", "모아독자", "rpq-chosen", "모아특별"));
        board = board(openGroup("rpq_group", "모아 그룹"), "rpq_board", "모아 게시판", true);
        var closed = groupRepository.save(new BoardGroup("rpq_closed", "모아 닫힌 그룹", 0, true));
        for (var permission : List.of(AclPermission.LIST, AclPermission.READ, AclPermission.WRITE)) {
            allow("BOARD_GROUP", closed.getId(), permission, AclSubjectType.USER, userId("rpq-chosen"));
        }
        writer = member("rpq-writer");
        reader = member("rpq-reader");
        write(member("rpq-chosen"), board(closed, "rpq_closed", "모아 닫힌 게시판", true), "몇 사람만 보는 글", "본문");
        for (int i = 1; i <= 21; i++) {
            write(writer, board, "모아 글 " + i, "본문");
        }
    }

    private static List<String> postReads(SqlLog.Work work) throws Exception {
        return SqlLog.during(work).stream().filter(sql -> sql.contains(" from articles ")).toList();
    }

    @Test
    void aPageKeptForOneMemberIsReadFromMemoryForAnother() throws Exception {
        page(writer, "/recent");
        assertThat(postReads(() -> assertThat(page(reader, "/recent")).contains("모아 글 21"))).isEmpty();
        page(writer, "/recent?page=2");
        assertThat(postReads(() -> assertThat(page(reader, "/recent?page=2")).contains("모아 글 1<"))).isEmpty();
    }

    @Test
    void ownPostsAreMarkedForTheirAuthorAlone() throws Exception {
        String mine = "$.rows[?(@.article.mine == true)]";
        assertThat((List<?>) JsonPath.read(recent("rpq-writer"), mine)).isNotEmpty();
        assertThat((List<?>) JsonPath.read(recent("rpq-reader"), mine)).isEmpty();
        assertThat((List<?>) JsonPath.read(recent("rpq-writer"), mine)).isNotEmpty();
    }

    private String recent(String username) throws Exception {
        return appCall("GET", "/api/v1/recent", appToken(username, PASSWORD), null).body();
    }

    @Test
    void aNewAnEditedAndADeletedPostShowAtOnce() throws Exception {
        page(reader, "/recent");
        long id = write(writer, board, "막 쓴 모아 글", "본문");
        assertThat(page(reader, "/recent")).contains("막 쓴 모아 글");
        var path = "/boards/rpq_board/" + id;
        submitForm(writer, path + "/edit", path + "/edit", fields("고친 모아 글", "본문", false));
        assertThat(page(reader, "/recent")).contains("고친 모아 글").doesNotContain("막 쓴 모아 글");
        submitForm(writer, path, path + "/delete", Map.of());
        assertThat(page(reader, "/recent")).doesNotContain("고친 모아 글");
    }

    @Test
    void aBoardNotListedForAMemberStaysOutOfTheirPage() throws Exception {
        var chosen = member("rpq-chosen");
        for (int round = 1; round <= 2; round++) {
            assertThat(page(chosen, "/recent?page=2") + page(chosen, "/recent")).contains("몇 사람만 보는 글");
            assertThat(page(reader, "/recent?page=2") + page(reader, "/recent")).doesNotContain("몇 사람만 보는 글");
        }
    }

    @Test
    void pastTheEndWithTooHighACountShowsTheLastPage() throws Exception {
        page(reader, "/recent?page=2");
        counts.forget(board.getId());
        counts.of(board.getId(), () -> 900);
        assertThat(page(reader, "/recent?page=40")).contains("class=\"article-row\"").contains("모아 글 1<");
    }
}
