package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.TestPropertySource;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: on a board whose list is for everyone and whose posts are for members ("목록은 누구나, 글은 회원만"), a visitor's
 * search finds posts by what the list shows (title, author) and never by their text or comments, on the web and in the
 * app, also while a member's same search is kept. Usernames start with "lstonly-".
 */
@TestPropertySource(properties = "javaboard.search.count-cache=2m")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ListOnlySearchSecurityTest extends BoardWebTest {

    private static final String WRITER = "lstonly-writer";
    private static final String IN_TEXT = "4821-7733";
    private static final String IN_COMMENT = "5930-1188";

    private Board board;
    private HttpClient writer;
    private long post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of(WRITER, "목록만쓴이"));
        board = board(groupRepository.save(new BoardGroup("lstonly_group", "목록만 그룹", 0, true)), "lstonly_members",
                "글은 회원만", true);
        allow("BOARD", board.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        for (var permission : List.of(AclPermission.READ, AclPermission.WRITE, AclPermission.COMMENT)) {
            allow("BOARD", board.getId(), permission, AclSubjectType.LEVEL, "2");
        }
        writer = member(WRITER);
        post = write(writer, board, "그래픽카드 나눔합니다", "연락처 010-" + IN_TEXT);
        submitForm(writer, link(), link() + "/comments", Map.of("content", "제 번호는 010-" + IN_COMMENT));
    }

    @Test
    void aVisitorFindsPostsByTheirTitleAndAuthorOnly() throws Exception {
        assertThat(get(browser(), link()).statusCode()).as("the post itself is for members").isEqualTo(403);
        for (var words : List.of(IN_TEXT, IN_COMMENT)) {
            for (var field : List.of("", "ALL", "TITLE_CONTENT", "CONTENT", "COMMENT")) {
                assertThat(onTheWeb(writer, field, words)).as("a member, %s %s", field, words)
                        .isEqualTo(switch (field) {
                            case "TITLE_CONTENT", "CONTENT" -> words.equals(IN_TEXT);
                            case "COMMENT" -> words.equals(IN_COMMENT);
                            default -> true;
                        });
                assertThat(onTheWeb(browser(), field, words)).as("a visitor, %s %s", field, words).isFalse();
                assertThat(inTheApp(field, words)).as("a visitor's app, %s %s", field, words).isZero();
            }
        }
        for (var field : List.of("", "ALL", "CONTENT", "TITLE")) {
            assertThat(onTheWeb(browser(), field, "그래픽카드")).as("by title, %s", field).isTrue();
            assertThat(inTheApp(field, "그래픽카드")).as("by title in the app, %s", field).isOne();
        }
        assertThat(onTheWeb(browser(), "AUTHOR", "목록만쓴이")).isTrue();
        assertThat(inTheApp("AUTHOR", "목록만쓴이")).isOne();
    }

    @Test
    void theFormOffersOnlyWhatIsLookedIn() throws Exception {
        var path = "/boards/" + board.getCode();
        assertThat(page(browser(), path)).contains("value=\"TITLE\"", "value=\"AUTHOR\"")
                .doesNotContain("value=\"ALL\"", "value=\"CONTENT\"", "value=\"COMMENT\"", "value=\"TITLE_CONTENT\"");
        assertThat(page(writer, path)).contains("value=\"ALL\"", "value=\"CONTENT\"", "value=\"COMMENT\"", "value=\"AUTHOR\"");
    }

    private String link() {
        return "/boards/" + board.getCode() + "/" + post;
    }

    private static String query(String field, String words) {
        return "?q=" + URLEncoder.encode(words, StandardCharsets.UTF_8) + (field.isEmpty() ? "" : "&field=" + field);
    }

    private boolean onTheWeb(HttpClient client, String field, String words) throws Exception {
        return page(client, "/boards/" + board.getCode() + query(field, words)).contains(link());
    }

    /** How many posts a visitor's app is told of. */
    private int inTheApp(String field, String words) throws Exception {
        var response = appCall("GET", "/api/v1/boards/" + board.getCode() + "/articles" + query(field, words), null, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var body = JsonPath.parse(response.body());
        int listed = body.<List<?>>read("$.rows").size();
        assertThat(body.<Number>read("$.total").intValue()).as("the count tells nothing more").isEqualTo(listed);
        return listed;
    }
}
