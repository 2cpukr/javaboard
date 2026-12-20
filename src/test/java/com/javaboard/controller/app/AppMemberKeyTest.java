package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The member app points at other members only by public id ({@code authorKey}): writing them a message and their
 * posts on a board, never by username or member number. Usernames start with "appkey-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppMemberKeyTest extends BoardWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("appkey-writer", "앱키쓴이", "appkey-reader", "앱키읽은이"));
        board(openGroup("appkey_group", "앱 공개 ID 그룹"), "appkey_board", "앱 공개 ID 게시판", true);
    }

    @Test
    void aMemberIsReachedByPublicIdOnly() throws Exception {
        var writer = appToken("appkey-writer", PASSWORD);
        var reader = appToken("appkey-reader", PASSWORD);
        var created = appCall("POST", "/api/v1/boards/appkey_board/articles", writer, "{\"title\":\"쓴이 글\",\"content\":\"본문\"}");
        long id = ((Number) JsonPath.read(created.body(), "$.id")).longValue();
        appCall("POST", "/api/v1/boards/appkey_board/articles", reader, "{\"title\":\"읽은이 글\",\"content\":\"본문\"}");
        assertThat(appCall("POST", "/api/v1/boards/appkey_board/articles/" + id + "/comments", writer,
                "{\"content\":\"쓴이 댓글\"}").statusCode()).isEqualTo(201);

        var view = appCall("GET", "/api/v1/boards/appkey_board/articles/" + id, reader, null);
        String key = JsonPath.read(view.body(), "$.article.authorKey");
        // A random public key, not the member number (which, in a small test database, a random key may well contain).
        assertThat(key).hasSize(22).isNotEqualTo(userId("appkey-writer")).doesNotMatch("\\d+");
        assertThat((String) JsonPath.read(view.body(), "$.comments.items[0].authorKey")).isEqualTo(key);
        assertThat(view.body()).doesNotContain("appkey-writer").doesNotContain("\"authorId\"");

        var posts = appCall("GET", "/api/v1/boards/appkey_board/articles?author=" + key, reader, null);
        assertThat(posts.statusCode()).as(posts.body()).isEqualTo(200);
        List<String> titles = JsonPath.read(posts.body(), "$.rows[*].title");
        assertThat(titles).containsExactly("쓴이 글");
        List<String> keys = JsonPath.read(posts.body(), "$.rows[*].authorKey");
        assertThat(keys).containsExactly(key);

        var compose = appCall("GET", "/api/v1/messages/compose?toKey=" + key, reader, null);
        assertThat(compose.statusCode()).as(compose.body()).isEqualTo(200);
        List<String> recipients = JsonPath.read(compose.body(), "$.recipients");
        assertThat(recipients).containsExactly("앱키쓴이");

        for (var wrong : new String[]{userId("appkey-writer"), "appkey-writer", "A".repeat(22)}) {
            assertThat(appCall("GET", "/api/v1/messages/compose?toKey=" + wrong, reader, null).statusCode()).isEqualTo(404);
            assertThat(appCall("GET", "/api/v1/boards/appkey_board/articles?author=" + wrong, reader, null).statusCode())
                    .isEqualTo(404);
        }
    }
}
