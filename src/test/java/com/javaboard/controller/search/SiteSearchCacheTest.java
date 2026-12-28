package com.javaboard.controller.search;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.board.skin.JobBoardSkin;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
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

    /** 구인 past its date: found by its title still, but its text is no longer shown to others. */
    @Test
    void aKeptPageShowsNoTextOfAJobPostClosedSince() throws Exception {
        members(Map.of("srchc-poster", "캐시구인"));
        var jobs = board(openGroup("srchc_jobs_group", "캐시 구인 그룹"), "srchc_jobs", "캐시 구인", true);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE id = ?", JobBoardSkin.ID, jobs.getId());
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        var form = fields("캐시마감 구인", "캐시마감 연락처 xyz", false);
        form.put("extras[deadline]", today.plusDays(3).toString());
        long id = postId(submitForm(member("srchc-poster"), "/boards/srchc_jobs/write", "/boards/srchc_jobs/write", form));
        var path = "/search?q=" + URLEncoder.encode("캐시마감", StandardCharsets.UTF_8);
        assertThat(page(browser(), path)).contains("/boards/srchc_jobs/" + id + "\"", "xyz");

        jdbcTemplate.update("UPDATE articles SET extra_date_1 = ? WHERE id = ?", Date.valueOf(today.minusDays(1)), id);
        assertThat(page(browser(), path)).contains("/boards/srchc_jobs/" + id + "\"").doesNotContain("xyz");
    }

    private static String post(long id) {
        return "/boards/srchc_open/" + id + "\"";
    }
}
