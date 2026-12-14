package com.javaboard.controller.search;

import com.javaboard.controller.board.BoardWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Site search keeps the counts and the posts of a page for a while (here 2 minutes, off in other tests): asked again,
 * the same page is not searched again, yet a post made secret or deleted meanwhile never shows. Usernames start with
 * "srchc-".
 */
@TestPropertySource(properties = "javaboard.search.count-cache=2m")
class SiteSearchCacheTest extends BoardWebTest {

    @Test
    void aKeptPageIsReusedButNeverShowsAPostMadeSecretOrDeletedSince() throws Exception {
        members(Map.of("srchc-writer", "캐시쓴이"));
        var board = board(openGroup("srchc_group", "캐시 그룹"), "srchc_open", "캐시 공개", true);
        var writer = member("srchc-writer");
        long kept = write(writer, board, "캐시검색 남는 글", "본문");
        long secret = write(writer, board, "캐시검색 비밀 될 글", "본문");
        long deleted = write(writer, board, "캐시검색 지울 글", "본문");
        var path = "/search?q=" + URLEncoder.encode("캐시검색", StandardCharsets.UTF_8);
        assertThat(page(browser(), path)).contains(post(kept), post(secret), post(deleted));

        jdbcTemplate.update("UPDATE articles SET title = '다른 제목' WHERE id = ?", kept);
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
        jdbcTemplate.update("DELETE FROM articles WHERE id = ?", deleted);
        assertThat(page(browser(), path)).as("the kept page, read again by id")
                .contains(post(kept), "다른 제목").doesNotContain(post(secret), post(deleted));
        assertThat(page(member("srchc-writer"), path)).as("the writer is another viewer: their own secret post shows")
                .contains(post(secret));
    }

    private static String post(long id) {
        return "/boards/srchc_open/" + id + "\"";
    }
}
