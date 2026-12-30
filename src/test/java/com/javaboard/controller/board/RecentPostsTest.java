package com.javaboard.controller.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.BoardPostCounts;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 최근 게시글 ({@code /recent}, "더보기" of the home page's box): the posts of every board the viewer may list together,
 * newest first, twenty a page. Usernames start with "rcp-". Other classes of the same context write posts too, so what is
 * asked for is this class's own, just written.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RecentPostsTest extends BoardWebTest {

    @Autowired
    private BoardPostCounts counts;

    private Board voting;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("rcp-writer", "최근글쓴이", "rcp-reader", "최근글독자"));
        var group = openGroup("rcp_group", "새 글 그룹");
        voting = boardRepository.save(new Board(group, "rcp_voting", new BoardSettings("새 글 추천", null, 5,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(true, false, true))));
        plain = board(group, "rcp_plain", "새 글 보통", true);
    }

    @Test
    @Order(1)
    void theNewPostsOfEveryBoardStandTogetherNewestFirst() throws Exception {
        var writer = member("rcp-writer");
        long first = write(writer, plain, "새 글 하나", "본문");
        long second = write(writer, voting, "새 글 둘", "본문");
        long notice = write(writer, plain, "새 글 셋", "본문");

        assertThat(page(browser(), "/")).as("the ways there: the box's name and 더보기")
                .containsPattern("<h2 id=\"recent-posts-title\"[^>]*><a href=\"/recent\"[^>]*>최근 게시글</a></h2>")
                .contains("aria-label=\"최근 게시글 더보기\"");
        var list = page(member("rcp-reader"), "/recent");
        assertThat(list).contains("<title>최근 게시글 | ", "name=\"robots\" content=\"noindex\"")
                .satisfies(inOrder("href=\"/boards/rcp_plain/" + notice + "\"", ">새 글 보통</span>", "새 글 셋</span>", "최근글쓴이",
                        "href=\"/boards/rcp_voting/" + second + "\"", ">새 글 추천</span>", "새 글 둘</span>",
                        "href=\"/boards/rcp_plain/" + first + "\"", "새 글 하나</span>"));
        // Recommendations stand in the rows of the boards that show them in their own list.
        assertThat(row(list, second)).contains("article-votes");
        assertThat(row(list, first)).doesNotContain("article-votes");
    }

    @Test
    @Order(2)
    void boardsTheViewerMayNotListAndOwnQuestionsStayOut() throws Exception {
        var closed = groupRepository.save(new BoardGroup("rcp_members", "새 글 회원 그룹", 0, true));
        grantMembers(closed);
        var members = board(closed, "rcp_members", "새 글 회원 전용", true);
        var questions = board(groupRepository.findById(plain.getGroup().getId()).orElseThrow(), "rcp_questions", "새 글 문의", true);
        jdbcTemplate.update("UPDATE boards SET list_scope = 'OWN' WHERE id = ?", questions.getId());
        var writer = member("rcp-writer");
        write(writer, members, "회원만 보는 새 글", "본문");
        write(writer, questions, "나만 보는 새 질문", "본문");

        assertThat(page(member("rcp-reader"), "/recent")).contains("회원만 보는 새 글").doesNotContain("나만 보는 새 질문");
        assertThat(page(writer, "/recent")).as("not even the asker's own: they are on their board").doesNotContain("나만 보는 새 질문");
        assertThat(page(browser(), "/recent")).contains("새 글 하나").doesNotContain("회원만 보는 새 글", "나만 보는 새 질문");
    }

    @Test
    @Order(3)
    void itGoesOnPageByPage() throws Exception {
        transactionTemplate.executeWithoutResult(status -> {
            var author = userRepository.findByUsername("rcp-writer").orElseThrow();
            for (int i = 1; i <= 25; i++) {
                var post = Article.post(entityManager.merge(plain), author, "이어 보는 글 " + i + "번", "본문", false);
                entityManager.persist(post);
                post.startThread();
            }
        });
        counts.forget(plain.getId()); // written past the events that keep the count
        var reader = member("rcp-reader");
        var first = page(reader, "/recent");
        assertThat(count(first, "class=\"article-row\"")).isEqualTo(20);
        assertThat(first).satisfies(inOrder("이어 보는 글 25번", "이어 보는 글 24번", "이어 보는 글 6번", "href=\"/recent?page=2\""))
                .doesNotContain("이어 보는 글 5번");
        assertThat(page(reader, "/recent?page=2")).contains("<title>최근 게시글 - 2쪽 | ")
                .satisfies(inOrder("이어 보는 글 5번", "이어 보는 글 1번", "새 글 셋")).doesNotContain("이어 보는 글 6번");
        assertThat(page(reader, "/recent?page=9999")).as("past the end: the last page").contains("class=\"article-row\"");
        assertThat(page(browser(), "/recent?page=0")).contains("이어 보는 글 25번");
        // A phone's home page is the first of them, with the same links under it.
        var phone = send(request("/").setHeader("User-Agent", "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) "
                + "Chrome/140.0.0.0 Mobile Safari/537.36").setHeader("Accept", "text/html").GET()).body();
        assertThat(phone).satisfies(inOrder("id=\"phone-posts\"", "aria-current=\"page\"", "href=\"/recent?page=2\"", ">다음</span></a>"));
    }

    @Test
    @Order(4)
    void theAppGoesOnTheSameWay() throws Exception {
        var visitor = appCall("GET", "/api/v1/recent?page=2", null, null);
        assertThat(visitor.statusCode()).as(visitor.body()).isEqualTo(200);
        assertThat((Integer) JsonPath.read(visitor.body(), "$.page")).isEqualTo(2);
        assertThat((Integer) JsonPath.read(visitor.body(), "$.totalPages")).isGreaterThanOrEqualTo(2);
        assertThat(visitor.body()).satisfies(inOrder("이어 보는 글 5번", "\"boardCode\":\"rcp_plain\"", "이어 보는 글 1번", "새 글 셋"))
                .doesNotContain("이어 보는 글 6번", "회원만 보는 새 글", "나만 보는 새 질문");
        assertThat(appCall("GET", "/api/v1/recent", null, null).body())
                .satisfies(inOrder("이어 보는 글 25번", "이어 보는 글 6번")).doesNotContain("이어 보는 글 5번");
        assertThat(appCall("GET", "/api/v1/recent?page=2", appToken("rcp-reader", PASSWORD), null).body())
                .contains("회원만 보는 새 글").doesNotContain("나만 보는 새 질문");
    }

    /** LIST and READ for members only (level 2), and writing. */
    private void grantMembers(BoardGroup group) {
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ, AclPermission.WRITE}) {
            allow("BOARD_GROUP", group.getId(), permission, AclSubjectType.LEVEL, "2");
        }
    }

    private static String row(String list, long id) {
        int at = list.indexOf("/" + id + "\"");
        return list.substring(at, list.indexOf("</li>", at));
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }
}
