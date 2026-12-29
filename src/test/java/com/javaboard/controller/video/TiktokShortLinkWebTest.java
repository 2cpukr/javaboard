package com.javaboard.controller.video;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.support.FakeTiktok;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TikTok's short addresses from a phone, in comments (web and app) and for the editor: signed-in members only, and in
 * comments only on boards that take video links (off at first). Usernames start with "tt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TiktokShortLinkWebTest extends BoardWebTest {

    private static final FakeTiktok TIKTOK = new FakeTiktok();
    private static final String SHORT = "https://vt.tiktok.com/ZSvideo1/";
    private static final String ASK = "/editor/video?url=";

    @Autowired
    private ArticleCommentRepository comments;

    private Board videos;
    private Board plain;

    @DynamicPropertySource
    static void tiktok(DynamicPropertyRegistry registry) {
        registry.add("javaboard.video.tiktok-site", TIKTOK::site);
    }

    @AfterAll
    void stop() {
        TIKTOK.close();
    }

    @BeforeAll
    void seed() {
        members(Map.of("tt-writer", "틱톡댓글러"));
        var group = openGroup("tt_group", "틱톡 그룹");
        videos = board(group, "tt_videos", "영상 댓글", true);
        videos.changeCommentMedia(false, true);
        videos = boardRepository.save(videos);
        grantDefaults("BOARD", videos.getId());
        plain = board(group, "tt_plain", "글자 댓글", true);
        grantDefaults("BOARD", plain.getId());
    }

    @Test
    void aCommentKeepsTheVideoBehindTheShortAddress() throws Exception {
        var writer = member("tt-writer");
        long article = write(writer, videos, "틱톡 댓글 글", "본문입니다");
        var path = "/boards/" + videos.getCode() + "/" + article;
        var sent = submitMultipart(writer, path, path + "/comments", Map.of("content", "폰에서 공유", "videoUrl", SHORT), List.of());
        assertThat(location(sent)).contains("?c=");
        var written = path + "/comments/" + location(sent).replaceFirst(".*\\?c=", "") + "/edit";
        submitMultipart(writer, path, written, Map.of("content", "지웠다가", "removeVideo", "true"), List.of());
        assertThat(comments.findByArticle(videos.getId(), article)).allSatisfy(c -> assertThat(c.getVideoUrl()).isNull());
        submitMultipart(writer, path, written, Map.of("content", "고치며 다시 공유", "videoUrl", SHORT), List.of());
        var token = appToken("tt-writer", PASSWORD);
        var fromApp = appCall("POST", "/api/v1/boards/" + videos.getCode() + "/articles/" + article + "/comments", token,
                "{\"content\":\"앱에서 공유\",\"videoUrl\":\"" + SHORT + "\"}");
        assertThat(fromApp.statusCode()).as(fromApp.body()).isEqualTo(201);

        assertThat(comments.findByArticle(videos.getId(), article)).hasSize(2)
                .allSatisfy(c -> assertThat(c.getVideoUrl()).isEqualTo("https://www.tiktok.com/@/video/" + FakeTiktok.VIDEO));
        assertThat(page(browser(), path)).contains("src=\"https://www.tiktok.com/player/v1/" + FakeTiktok.VIDEO + "?loop=1\"")
                .doesNotContain("who-shared-it", "vt.tiktok.com");

        var gone = submitMultipart(writer, path, path + "/comments",
                Map.of("content", "지워진 영상", "videoUrl", "https://vt.tiktok.com/ZSgone11/"), List.of());
        assertThat(page(writer, location(gone).replaceFirst("#.*$", ""))).contains("동영상을 찾지 못했습니다", "지워진 영상");
        assertThat(comments.findByArticle(videos.getId(), article)).hasSize(2);
    }

    @Test
    void aBoardWithoutVideoLinksRefusesItAndDoesNotAskTiktok() throws Exception {
        var writer = member("tt-writer");
        long article = write(writer, plain, "안 받는 글", "본문입니다");
        var path = "/boards/" + plain.getCode() + "/" + article;
        var before = TIKTOK.asked.size();
        var sent = submitMultipart(writer, path, path + "/comments", Map.of("content", "영상 안 됨", "videoUrl", SHORT), List.of());
        assertThat(page(writer, location(sent).replaceFirst("#.*$", ""))).contains("동영상 링크를 넣을 수 없습니다");
        assertThat(comments.findByArticle(plain.getId(), article)).isEmpty();
        assertThat(TIKTOK.asked).hasSize(before);
    }

    @Test
    void theEditorAsksForMembersOnly() throws Exception {
        var before = TIKTOK.asked.size();
        assertThat(get(browser(), ASK + SHORT).statusCode()).isNotEqualTo(200);
        assertThat(appCall("GET", "/api/v1" + ASK + SHORT, null, null).statusCode()).isEqualTo(401);
        assertThat(TIKTOK.asked).hasSize(before);

        var web = getJson(member("tt-writer"), ASK + SHORT);
        assertThat(web.statusCode()).as(web.body()).isEqualTo(200);
        assertThat(web.body()).contains("\"id\":\"" + FakeTiktok.VIDEO + "\"");
        var token = appToken("tt-writer", PASSWORD);
        assertThat(appCall("GET", "/api/v1" + ASK + SHORT, token, null).body()).contains(FakeTiktok.VIDEO);
        var refused = appCall("GET", "/api/v1" + ASK + "https://vt.tiktok.com/ZSgone11/", token, null);
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("동영상을 찾지 못했습니다");
    }
}
