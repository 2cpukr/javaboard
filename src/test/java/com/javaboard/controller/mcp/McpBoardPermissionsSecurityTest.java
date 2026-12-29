package com.javaboard.controller.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: an AI app sees a board by the web's permissions. Where the list is for everyone and the posts for members, a
 * visitor's AI app is given the titles, and never the text or a hint of it; a board without either permission does not
 * exist for it. Usernames start with "mcpl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpBoardPermissionsSecurityTest extends McpTestSupport {

    private static final String TITLE = "그래픽카드 추첨";
    private static final String IN_TEXT = "비밀번호본문";
    private static final String IN_COMMENT = "비밀댓글내용";

    private Board listed;
    private long post;
    private String token;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("mcpl-writer", "엠씨목록이"));
        var group = groupRepository.save(new BoardGroup("mcpl_group", "엠씨 권한 그룹", 0, true));
        listed = board(group, "mcpl_listed", "목록은 누구나", true);
        allow("BOARD", listed.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        var members = board(group, "mcpl_members", "모두 회원만", true);
        for (var permission : List.of(AclPermission.READ, AclPermission.WRITE, AclPermission.COMMENT)) {
            allow("BOARD", listed.getId(), permission, AclSubjectType.LEVEL, "2");
            allow("BOARD", members.getId(), permission, AclSubjectType.LEVEL, "2");
        }
        allow("BOARD", members.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "2");
        var writer = member("mcpl-writer");
        post = write(writer, listed, TITLE, IN_TEXT + " 입니다");
        var path = "/boards/mcpl_listed/" + post;
        submitForm(writer, path, path + "/comments", Map.of("content", IN_COMMENT));
        write(writer, members, "회원만 보는 제목", IN_TEXT);
        open();
        token = accessToken("mcpl-writer", "권한 앱");
    }

    private static String search(String words, String board) {
        return "{\"query\":\"" + words + "\"" + (board == null ? "" : ",\"board\":\"" + board + "\"") + "}";
    }

    @Test
    void aVisitorsAppListsTheTitlesTheWebShowsAndReadsNoPost() throws Exception {
        open();
        var boards = tool(GUEST, null, "list_boards", "{}");
        assertThat(boards).contains("mcpl_listed").doesNotContain("mcpl_members");
        List<Boolean> marked = JsonPath.read(boards, "$.groups[*].boards[?(@.code == 'mcpl_listed')].titles_only");
        assertThat(marked).containsExactly(true);
        assertThat(tool(GUEST, null, "list_posts", "{\"board\":\"mcpl_listed\"}")).contains(TITLE).doesNotContain(IN_TEXT);
        assertThat(toolError(GUEST, null, "read_post", "{\"board\":\"mcpl_listed\",\"id\":" + post + "}"))
                .contains("권한").doesNotContain(IN_TEXT);
        assertThat(toolError(GUEST, null, "list_posts", "{\"board\":\"mcpl_members\"}")).contains("찾을 수 없");
    }

    @Test
    void aVisitorsSearchFindsATitleAndNeverWhatIsInTheText() throws Exception {
        open();
        assertThat(tool(GUEST, null, "search_posts", search("그래픽카드", "mcpl_listed"))).contains(TITLE);
        for (var words : List.of(IN_TEXT, IN_COMMENT)) {
            var found = tool(GUEST, null, "search_posts", search(words, "mcpl_listed"));
            assertThat((List<?>) JsonPath.read(found, "$.results")).as(words).isEmpty();
            assertThat((Integer) JsonPath.read(found, "$.total")).as("the count tells nothing either").isZero();
            assertThat(tool(GUEST, null, "search_posts", search(words, null))).doesNotContain(TITLE, "mcpl_");
        }
    }

    @Test
    void aMembersAppReadsWhatTheMemberReads() throws Exception {
        open();
        var boards = tool(MEMBER, token, "list_boards", "{}");
        assertThat(boards).contains("mcpl_listed", "mcpl_members");
        assertThat((List<?>) JsonPath.read(boards, "$.groups[*].boards[?(@.code =~ /mcpl_.*/)].titles_only")).isEmpty();
        assertThat(tool(MEMBER, token, "read_post", "{\"board\":\"mcpl_listed\",\"id\":" + post + "}")).contains(IN_TEXT, IN_COMMENT);
        assertThat(tool(MEMBER, token, "search_posts", search(IN_TEXT, "mcpl_listed"))).contains(TITLE);
    }

    @Test
    void aBoardClosedToAiAppsShowsNotEvenItsTitles() throws Exception {
        open();
        aiMay(false);
        try {
            assertThat(tool(GUEST, null, "list_boards", "{}")).doesNotContain("mcpl_listed");
            assertThat(toolError(GUEST, null, "list_posts", "{\"board\":\"mcpl_listed\"}")).contains("AI");
            assertThat(toolError(GUEST, null, "search_posts", search("그래픽카드", "mcpl_listed"))).contains("AI");
        } finally {
            aiMay(true);
        }
    }

    private void aiMay(boolean open) {
        transactionTemplate.executeWithoutResult(status -> entityManager.find(Board.class, listed.getId()).changeMcpOpen(open));
        directory.forget();
    }
}
