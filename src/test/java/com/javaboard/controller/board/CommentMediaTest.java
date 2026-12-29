package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.CommentImageRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A comment's photo or video link (게시판 설정 "댓글에 넣기"): icon buttons only on boards that take them, one photo or
 * one link per comment, the photo shown to those who see the comment and gone with it, videos playing in their site's
 * player with the address under them. Usernames start with "cm-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CommentMediaTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private CommentImageRepository images;

    @Autowired
    private ArticleCommentRepository comments;

    private Board media;
    private Board plain;

    @BeforeAll
    void seed() {
        members(Map.of("cm-writer", "사진댓글러", "cm-other", "사진구경꾼", "cm-manager", "사진지기"));
        var group = openGroup("cm_group", "댓글 사진 그룹");
        media = board(group, "cm_media", "사진 댓글", true);
        media.changeCommentMedia(true, true);
        media = boardRepository.save(media);
        grantDefaults("BOARD", media.getId());
        plain = board(group, "cm_plain", "글자 댓글", true);
        grantDefaults("BOARD", plain.getId());
        for (var board : List.of(media, plain)) {
            allow("BOARD", board.getId(), com.javaboard.domain.security.AclPermission.MANAGE,
                    com.javaboard.domain.security.AclSubjectType.USER, userId("cm-manager"));
        }
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private HttpResponse<String> comment(HttpClient client, Board board, long article, Map<String, String> fields,
                                         List<Part> parts) throws Exception {
        return submitMultipart(client, post(board, article), post(board, article) + "/comments", fields, parts);
    }

    private static long commentId(HttpResponse<String> response) {
        var matcher = COMMENT_ID.matcher(location(response));
        assertThat(matcher.find()).as(location(response)).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    private static Part photo() throws Exception {
        return new Part("photo", "사진.png", "image/png", png(900, 600));
    }

    /** The error shown on the post page after a refused comment. */
    private String refusal(HttpClient client, HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).isEqualTo(302);
        return page(client, location(response).replaceFirst("#.*$", ""));
    }

    @Test
    void onlyBoardsThatTakeThemShowTheIconsAndTheFormSendsFiles() throws Exception {
        var writer = member("cm-writer");
        long onMedia = write(writer, media, "아이콘 보이는 글", "본문입니다");
        long onPlain = write(writer, plain, "아이콘 없는 글", "본문입니다");
        var page = page(writer, post(media, onMedia));
        assertThat(page).contains("enctype=\"multipart/form-data\"", "aria-label=\"사진 넣기\"",
                "aria-label=\"동영상 링크 넣기\"", "name=\"videoUrl\"", "/site-ui/comment-media");
        assertThat(page(writer, post(plain, onPlain))).doesNotContain("comment-media", "multipart/form-data", "photo-turn");
        assertThat(page(browser(), post(media, onMedia))).as("visitors write no comments").doesNotContain("comment-media", "photo-turn");
    }

    @Test
    void theFormSaysHowLargeAPhotoMayBeOnItsBoard() throws Exception {
        var writer = member("cm-writer");
        var path = post(media, write(writer, media, "사진 크기 글", "본문입니다"));
        var limit = media.getAttachments().maxBytes();
        assertThat(page(writer, path)).contains("data-max-bytes=\"" + limit + "\"");
        jdbcTemplate.update("UPDATE boards SET attachment_max_kb = 300 WHERE id = ?", media.getId());
        try {
            assertThat(page(writer, path)).contains("data-max-bytes=\"" + 300 * 1024 + "\"");
        } finally {
            jdbcTemplate.update("UPDATE boards SET attachment_max_kb = ? WHERE id = ?", limit / 1024, media.getId());
        }
    }

    @Test
    void aPhotoSentInPlaceIsKeptOrRefusedLikeInAForm() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "그 자리에서 보낸 사진 글", "본문입니다");
        var path = post(media, article);
        var sent = submitMultipart(writer, path, path + "/comments", Map.of("content", "그 자리에서 보낸 사진"), List.of(photo()),
                request(path + "/comments"));
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(200);
        assertThat(comments.findByArticle(media.getId(), article)).singleElement()
                .satisfies(comment -> assertThat(comment.getImageId()).isNotNull());

        var refused = submitMultipart(writer, path, path + "/comments", Map.of("content", "가짜 사진"),
                List.of(new Part("photo", "가짜.png", "image/png", "그림 아님".getBytes())), request(path + "/comments"));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat((String) com.jayway.jsonpath.JsonPath.read(refused.body(), "$.error")).contains("이미지 파일(PNG, JPEG, GIF, WebP)만");
        assertThat(comments.findByArticle(media.getId(), article)).hasSize(1);
    }

    @Test
    void aPhotoIsShownToReadersAndGoesWithItsComment() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "사진 댓글 글", "본문입니다");
        long id = commentId(comment(writer, media, article, Map.of("content", "랙 사진입니다"), List.of(photo())));
        var imageId = comments.findById(id).orElseThrow().getImageId();
        assertThat(imageId).isNotNull();
        var address = post(media, article) + "/comment-images/" + imageId;
        assertThat(page(member("cm-other"), post(media, article))).contains(address + "?size=small", "alt=\"댓글 사진\"");
        var small = get(browser(), address + "?size=small");
        assertThat(small.statusCode()).isEqualTo(200);
        assertThat(small.headers().firstValue("Content-Type").orElse("")).startsWith("image/");
        assertThat(get(browser(), post(media, article + 999) + "/comment-images/" + imageId).statusCode()).isEqualTo(404);

        var delete = submitForm(writer, post(media, article), post(media, article) + "/comments/" + id + "/delete", Map.of());
        assertThat(delete.statusCode()).isEqualTo(302);
        assertThat(images.findById(imageId)).isEmpty();
        assertThat(page(writer, post(media, article))).doesNotContain("alt=\"댓글 사진\"");
        assertThat(get(browser(), address).statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> edit(HttpClient client, Board board, long article, long comment, Map<String, String> fields,
                                      List<Part> parts) throws Exception {
        return submitMultipart(client, post(board, article), post(board, article) + "/comments/" + comment + "/edit", fields, parts);
    }

    private Long imageOf(long comment) {
        return comments.findById(comment).orElseThrow().getImageId();
    }

    @Test
    void anEditKeepsDeletesOrPutsInThePhoto() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "고칠 사진 글", "본문입니다");
        long id = commentId(comment(writer, media, article, Map.of("content", "고칠 사진입니다"), List.of(photo())));
        var first = imageOf(id);
        var page = page(writer, post(media, article));
        assertThat(page).contains("name=\"removePhoto\"", "aria-label=\"사진 삭제\"");
        assertThat(page(member("cm-other"), post(media, article))).as("only for its author").doesNotContain("removePhoto");

        edit(writer, media, article, id, Map.of("content", "글자만 고쳤습니다", "removePhoto", "false"), List.of());
        assertThat(imageOf(id)).isEqualTo(first);

        edit(writer, media, article, id, Map.of("content", "사진도 바꿨습니다", "removePhoto", "true"), List.of(photo()));
        var second = imageOf(id);
        assertThat(second).isNotNull().isNotEqualTo(first);
        assertThat(images.findById(first)).as("the photo before is deleted").isEmpty();

        var stolen = edit(member("cm-other"), media, article, id, Map.of("content", "남의 사진 지우기", "removePhoto", "true"), List.of());
        assertThat(stolen.statusCode()).isEqualTo(403);
        var fake = edit(writer, media, article, id, Map.of("content", "가짜 사진", "removePhoto", "true"),
                List.of(new Part("photo", "가짜.png", "image/png", "그림 아님".getBytes())));
        assertThat(refusal(writer, fake)).contains("이미지 파일(PNG, JPEG, GIF, WebP)만");
        assertThat(imageOf(id)).as("refused, nothing changes").isEqualTo(second);
        assertThat(images.findById(second)).isPresent();

        edit(writer, media, article, id, Map.of("content", "사진을 뺐습니다", "removePhoto", "true"), List.of());
        assertThat(imageOf(id)).isNull();
        assertThat(images.findById(second)).isEmpty();
        assertThat(get(browser(), post(media, article) + "/comment-images/" + second).statusCode()).isEqualTo(404);
    }

    @Test
    void whereTheBoardStoppedTakingPhotosAnEditOnlyDeletesOne() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, plain, "사진을 끈 게시판 글", "본문입니다");
        jdbcTemplate.update("UPDATE boards SET comment_photos = TRUE WHERE id = ?", plain.getId());
        long id;
        try {
            id = commentId(comment(writer, plain, article, Map.of("content", "예전에 넣은 사진"), List.of(photo())));
        } finally {
            jdbcTemplate.update("UPDATE boards SET comment_photos = FALSE WHERE id = ?", plain.getId());
        }
        assertThat(page(writer, post(plain, article))).contains("aria-label=\"사진 삭제\"", "/site-ui/comment-media")
                .doesNotContain("aria-label=\"사진 넣기\"");
        var added = edit(writer, plain, article, id, Map.of("content", "바꿔 보기"), List.of(photo()));
        assertThat(refusal(writer, added)).contains("이 게시판 댓글에는 사진을 넣을 수 없습니다");
        edit(writer, plain, article, id, Map.of("content", "사진을 뺐습니다", "removePhoto", "true"), List.of());
        assertThat(imageOf(id)).isNull();
    }

    @Test
    void aCommentWithAVideoTakesNoPhotoWhenEdited() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "영상 댓글 고치기 글", "본문입니다");
        long id = commentId(comment(writer, media, article, Map.of("content", "영상 댓글입니다", "videoUrl", "https://youtu.be/dQw4w9WgXcQ"), List.of()));
        var refused = edit(writer, media, article, id, Map.of("content", "사진도 넣기"), List.of(photo()));
        assertThat(refusal(writer, refused)).contains("동영상 링크가 있는 댓글에는 사진을 넣을 수 없습니다");
        edit(writer, media, article, id, Map.of("content", "글자만", "removePhoto", "true"), List.of());
        assertThat(comments.findById(id).orElseThrow().getVideoUrl()).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
    }

    private String videoOf(long comment) {
        return comments.findById(comment).orElseThrow().getVideoUrl();
    }

    @Test
    void anEditPutsInChangesOrDeletesTheVideoLink() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "링크 고칠 글", "본문입니다");
        long id = commentId(comment(writer, media, article, Map.of("content", "링크 없는 댓글입니다"), List.of()));
        edit(writer, media, article, id, Map.of("content", "링크를 넣었습니다", "videoUrl", "https://youtu.be/dQw4w9WgXcQ"), List.of());
        assertThat(videoOf(id)).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(page(writer, post(media, article))).contains("name=\"removeVideo\"", "aria-label=\"동영상 링크 삭제\"",
                "data-video=\"https://www.youtube.com/watch?v=dQw4w9WgXcQ\"");
        assertThat(page(member("cm-other"), post(media, article))).as("only for its author").doesNotContain("removeVideo");

        edit(writer, media, article, id, Map.of("content", "글자만 고쳤습니다", "removeVideo", "false", "videoUrl", ""), List.of());
        assertThat(videoOf(id)).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        var stolen = edit(member("cm-other"), media, article, id, Map.of("content", "남의 링크 지우기", "removeVideo", "true"), List.of());
        assertThat(stolen.statusCode()).isEqualTo(403);
        var unknown = edit(writer, media, article, id, Map.of("content", "다른 사이트", "removeVideo", "true",
                "videoUrl", "https://evil.example/watch?v=dQw4w9WgXcQ"), List.of());
        assertThat(refusal(writer, unknown)).contains("동영상 주소만 넣을 수 있습니다");
        assertThat(videoOf(id)).as("refused, nothing changes").isNotNull();

        edit(writer, media, article, id, Map.of("content", "사진으로 바꿨습니다", "removeVideo", "true"), List.of(photo()));
        assertThat(videoOf(id)).isNull();
        var picture = imageOf(id);
        assertThat(picture).isNotNull();
        var both = edit(writer, media, article, id, Map.of("content", "링크도 넣기", "videoUrl", "https://youtu.be/dQw4w9WgXcQ"), List.of());
        assertThat(refusal(writer, both)).contains("사진이 있는 댓글에는 동영상 링크를 넣을 수 없습니다");
        edit(writer, media, article, id, Map.of("content", "링크로 바꿨습니다", "removePhoto", "true",
                "videoUrl", "https://www.youtube.com/shorts/dQw4w9WgXcQ"), List.of());
        assertThat(videoOf(id)).isEqualTo("https://www.youtube.com/shorts/dQw4w9WgXcQ");
        assertThat(images.findById(picture)).as("the photo before is deleted").isEmpty();
        edit(writer, media, article, id, Map.of("content", "링크를 뺐습니다", "removeVideo", "true"), List.of());
        assertThat(videoOf(id)).isNull();
    }

    @Test
    void whereTheBoardStoppedTakingLinksAnEditOnlyDeletesOne() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, plain, "링크를 끈 게시판 글", "본문입니다");
        jdbcTemplate.update("UPDATE boards SET comment_videos = TRUE WHERE id = ?", plain.getId());
        long id;
        try {
            id = commentId(comment(writer, plain, article, Map.of("content", "예전에 넣은 링크", "videoUrl", "https://youtu.be/dQw4w9WgXcQ"), List.of()));
        } finally {
            jdbcTemplate.update("UPDATE boards SET comment_videos = FALSE WHERE id = ?", plain.getId());
        }
        assertThat(page(writer, post(plain, article))).contains("aria-label=\"동영상 링크 삭제\"", "/site-ui/comment-media")
                .doesNotContain("aria-label=\"동영상 링크 넣기\"");
        var added = edit(writer, plain, article, id, Map.of("content", "바꿔 보기", "removeVideo", "true",
                "videoUrl", "https://youtu.be/aaaaaaaaaaa"), List.of());
        assertThat(refusal(writer, added)).contains("이 게시판 댓글에는 동영상 링크를 넣을 수 없습니다");
        edit(writer, plain, article, id, Map.of("content", "링크를 뺐습니다", "removeVideo", "true"), List.of());
        assertThat(videoOf(id)).isNull();
    }

    @Test
    void theAppChangesAndDeletesAVideoLink() throws Exception {
        var token = appToken("cm-writer", PASSWORD);
        var writer = member("cm-writer");
        long article = write(writer, media, "앱에서 링크 고칠 글", "본문입니다");
        long id = commentId(comment(writer, media, article, Map.of("content", "앱에서 고칠 링크"), List.of()));
        var address = "/api/v1/boards/" + media.getCode() + "/articles/" + article + "/comments/" + id;
        assertThat(appCall("PUT", address, token, "{\"content\":\"앱에서 넣은 링크\",\"videoUrl\":\"https://youtu.be/dQw4w9WgXcQ\"}").statusCode()).isEqualTo(204);
        assertThat(videoOf(id)).isNotNull();
        assertThat(appCall("PUT", address, token, "{\"content\":\"옛 앱은 글자만\"}").statusCode()).isEqualTo(204);
        assertThat(videoOf(id)).isNotNull();
        assertThat(appCall("PUT", address, token, "{\"content\":\"앱에서 뺀 링크\",\"removeVideo\":true}").statusCode()).isEqualTo(204);
        assertThat(videoOf(id)).isNull();
    }

    @Test
    void theAppChangesAndDeletesAPhoto() throws Exception {
        var token = appToken("cm-writer", PASSWORD);
        var writer = member("cm-writer");
        long article = write(writer, media, "앱에서 고칠 글", "본문입니다");
        long id = commentId(comment(writer, media, article, Map.of("content", "앱에서 고칠 사진"), List.of(photo())));
        var first = imageOf(id);
        var address = "/api/v1/boards/" + media.getCode() + "/articles/" + article + "/comments/" + id;
        assertThat(appCall("PUT", address, token, "{\"content\":\"옛 앱은 글자만\"}").statusCode()).isEqualTo(204);
        assertThat(imageOf(id)).isEqualTo(first);
        var changed = appMultipart("PUT", address, token, List.of(new Part("comment", null, "application/json",
                "{\"content\":\"앱에서 바꾼 사진\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8)), photo()));
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(204);
        assertThat(imageOf(id)).isNotNull().isNotEqualTo(first);
        assertThat(images.findById(first)).isEmpty();
        assertThat(appCall("PUT", address, token, "{\"content\":\"앱에서 뺀 사진\",\"removePhoto\":true}").statusCode()).isEqualTo(204);
        assertThat(imageOf(id)).isNull();
    }

    @Test
    void deletingThePostDeletesItsCommentsPhotos() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "지울 글", "본문입니다");
        long id = commentId(comment(writer, media, article, Map.of("content", "지울 사진입니다"), List.of(photo())));
        var imageId = comments.findById(id).orElseThrow().getImageId();
        var deleted = submitForm(writer, post(media, article), post(media, article) + "/delete", Map.of());
        assertThat(deleted.statusCode()).as(deleted.body()).isEqualTo(302);
        assertThat(images.findById(imageId)).isEmpty();
    }

    @Test
    void theAppSendsAPhotoOrAVideoLinkAndGetsThemBack() throws Exception {
        var token = appToken("cm-writer", PASSWORD);
        long article = write(member("cm-writer"), media, "앱 댓글 글", "본문입니다");
        var base = "/api/v1/boards/" + media.getCode() + "/articles/" + article + "/comments";
        var board = appCall("GET", "/api/v1/boards/" + media.getCode(), token, null);
        assertThat(board.body()).contains("\"commentPhotos\":true", "\"commentVideos\":true").doesNotContain("fileMaxBytes");

        var withPhoto = appMultipart("POST", base, token, List.of(
                new Part("comment", null, "application/json",
                        "{\"content\":\"앱 사진 댓글\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8)), photo()));
        assertThat(withPhoto.statusCode()).as(withPhoto.body()).isEqualTo(201);
        var both = appMultipart("POST", base, token, List.of(
                new Part("comment", null, "application/json",
                        "{\"content\":\"둘 다 넣은 댓글\",\"videoUrl\":\"https://youtu.be/dQw4w9WgXcQ\"}"
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8)), photo()));
        assertThat(both.statusCode()).isEqualTo(400);
        assertThat(both.body()).contains("하나만 넣어 주세요");
        var video = appCall("POST", base, token,
                "{\"content\":\"앱 영상 댓글\",\"videoUrl\":\"https://www.youtube.com/shorts/dQw4w9WgXcQ\"}");
        assertThat(video.statusCode()).as(video.body()).isEqualTo(201);

        var list = appCall("GET", base, appToken("cm-other", PASSWORD), null).body();
        Number imageId = com.jayway.jsonpath.JsonPath.read(list, "$.items[0].imageId");
        assertThat(list).contains("\"url\":\"https://www.youtube.com/shorts/dQw4w9WgXcQ\"",
                "\"embedUrl\":\"https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ\"", "\"vertical\":true",
                "\"linkText\":\"유튜브에서 보기\"");
        var image = appCall("GET", "/api/v1/boards/" + media.getCode() + "/" + article + "/comment-images/" + imageId
                + "?size=small", token, null);
        assertThat(image.statusCode()).isEqualTo(200);

        var refused = appMultipart("POST", "/api/v1/boards/" + plain.getCode() + "/articles/"
                + write(member("cm-writer"), plain, "앱 글자 댓글 글", "본문입니다") + "/comments", token, List.of(
                new Part("comment", null, "application/json",
                        "{\"content\":\"사진 안 받는 곳\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8)), photo()));
        assertThat(refused.statusCode()).isEqualTo(400);

        // A program or a script renamed to a picture is refused by its content, whatever its name or type says.
        for (var fake : List.of(new Part("photo", "사진.png", "image/png", "MZ\u0090\u0000program".getBytes()),
                new Part("photo", "사진.gif", "image/gif", "<?php system($_GET['c']); ?>".getBytes()))) {
            var renamed = appMultipart("POST", base, token, List.of(new Part("comment", null, "application/json",
                    "{\"content\":\"가짜 사진 댓글\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8)), fake));
            assertThat(renamed.statusCode()).isEqualTo(400);
            assertThat(renamed.body()).contains("이미지 파일(PNG, JPEG, GIF, WebP)만");
        }
    }

    @Test
    void videosPlayInTheirSitesPlayerWithTheAddressUnder() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "동영상 댓글 글", "본문입니다");
        comment(writer, media, article, Map.of("content", "유튜브 영상입니다",
                "videoUrl", "https://youtu.be/dQw4w9WgXcQ?si=zzq9track"), List.of());
        comment(writer, media, article, Map.of("content", "틱톡 영상입니다",
                "videoUrl", "https://www.tiktok.com/@some.user/video/7234567890123456789?lang=ko"), List.of());
        comment(writer, media, article, Map.of("content", "릴스 영상입니다",
                "videoUrl", "https://www.instagram.com/reel/C9xAbCdEf12/?igsh=abc"), List.of());
        var response = get(member("cm-other"), post(media, article));
        assertThat(response.body()).contains(
                "src=\"https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ\"",
                "href=\"https://www.youtube.com/watch?v=dQw4w9WgXcQ\"", "유튜브에서 보기",
                "src=\"https://www.tiktok.com/player/v1/7234567890123456789?loop=1\"",
                "href=\"https://www.tiktok.com/@some.user/video/7234567890123456789\"", "틱톡에서 보기",
                "src=\"https://www.instagram.com/reel/C9xAbCdEf12/embed/\"", "인스타그램에서 보기")
                .doesNotContain("zzq9track", "igsh=");
        assertThat(response.headers().firstValue("Content-Security-Policy").orElse(""))
                .contains("https://www.tiktok.com", "https://www.instagram.com");
    }

    @Test
    void oneThingPerCommentFromKnownSitesOnBoardsThatTakeIt() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "거절 글", "본문입니다");
        var both = comment(writer, media, article, Map.of("content", "둘 다 넣기",
                "videoUrl", "https://youtu.be/dQw4w9WgXcQ"), List.of(photo()));
        assertThat(refusal(writer, both)).contains("사진과 동영상 링크는 함께 넣을 수 없습니다");
        var other = comment(writer, media, article, Map.of("content", "다른 사이트",
                "videoUrl", "https://evil.example/watch?v=dQw4w9WgXcQ"), List.of());
        assertThat(refusal(writer, other)).contains("동영상 주소만 넣을 수 있습니다");
        var notPicture = comment(writer, media, article, Map.of("content", "가짜 사진"),
                List.of(new Part("photo", "가짜.png", "image/png", "그림 아님".getBytes())));
        assertThat(refusal(writer, notPicture)).contains("이미지 파일(PNG, JPEG, GIF, WebP)만");

        long onPlain = write(writer, plain, "안 받는 게시판 글", "본문입니다");
        var photoRefused = comment(writer, plain, onPlain, Map.of("content", "사진 안 됨"), List.of(photo()));
        assertThat(refusal(writer, photoRefused)).contains("이 게시판 댓글에는 사진을 넣을 수 없습니다");
        var videoRefused = comment(writer, plain, onPlain, Map.of("content", "영상 안 됨",
                "videoUrl", "https://youtu.be/dQw4w9WgXcQ"), List.of());
        assertThat(refusal(writer, videoRefused)).contains("이 게시판 댓글에는 동영상 링크를 넣을 수 없습니다");
        assertThat(comments.findByArticle(plain.getId(), onPlain)).isEmpty();
    }

    @Test
    void aSecretCommentsPhotoIsOnlyForThoseWhoSeeIt() throws Exception {
        var secretBoard = board(openGroup("cm_secret_group", "비밀 사진 그룹"), "cm_secret", "비밀 사진", true);
        secretBoard.changeCommentMedia(true, false);
        secretBoard = boardRepository.save(secretBoard);
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", secretBoard.getId());
        grantDefaults("BOARD", secretBoard.getId());
        var writer = member("cm-writer");
        long article = write(writer, secretBoard, "비밀 댓글 글", "본문입니다");
        long id = commentId(comment(writer, secretBoard, article, Map.of("content", "비밀 사진입니다", "secret", "true"),
                List.of(photo())));
        var address = post(secretBoard, article) + "/comment-images/" + comments.findById(id).orElseThrow().getImageId();
        assertThat(get(writer, address).statusCode()).isEqualTo(200);
        assertThat(get(member("cm-other"), address).statusCode()).isEqualTo(404);
        assertThat(page(member("cm-other"), post(secretBoard, article))).doesNotContain("/comment-images/");
    }

    @Test
    void aMovedPostKeepsItsCommentsPhotosAndVideos() throws Exception {
        var writer = member("cm-writer");
        long article = write(writer, media, "옮길 글", "본문입니다");
        long photoComment = commentId(comment(writer, media, article, Map.of("content", "옮길 사진입니다"), List.of(photo())));
        comment(writer, media, article, Map.of("content", "옮길 영상입니다", "videoUrl", "https://youtu.be/dQw4w9WgXcQ"), List.of());
        var original = comments.findById(photoComment).orElseThrow().getImageId();
        var path = post(media, article) + "/copy";
        var moved = submitForm(member("cm-manager"), path, path, Map.of("target", plain.getCode(), "move", "true"));
        long copy = postId(moved);
        assertThat(images.findById(original)).isEmpty();
        var copied = comments.findByArticle(plain.getId(), copy);
        var photoCopy = copied.stream().filter(c -> c.getImageId() != null).findFirst().orElseThrow().getImageId();
        assertThat(copied).anySatisfy(c -> assertThat(c.getVideoUrl()).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertThat(get(member("cm-other"), post(plain, copy) + "/comment-images/" + photoCopy).statusCode()).isEqualTo(200);
    }
}
