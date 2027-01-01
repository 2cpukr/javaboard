package com.javaboard.controller.adcheck;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.adcheck.AdCheckSettings;
import com.javaboard.service.ai.AiImage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.ArgumentCaptor;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TestPictures.png;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

/** AI로 광고 글 찾기 for comments and photos, each only once the administrator turns it on. Usernames start with "adcmt-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdCheckCommentsTest extends AdCheckTestSupport {

    private static final String LIST = "/boards/adcmt_on/";

    private Board on;
    private long article;

    @BeforeAll
    void seed() {
        members(Map.of("adcmt-asker", "질문한이", "adcmt-seller", "댓글광고", "adcmt-manager", "댓글지기"));
        menuAdmin("adcmt-admin", PASSWORD);
        var group = openGroup("adcmt_group", "댓글 광고 그룹");
        on = board(group, "adcmt_on", "댓글 보는 곳", true);
        var off = board(group, "adcmt_off", "댓글 안 보는 곳", true);
        for (var board : List.of(on, off)) {
            grantDefaults("BOARD", board.getId());
        }
        allow("BOARD", on.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("adcmt-manager"));
        jdbcTemplate.update("UPDATE boards SET find_ads = TRUE, secret_mode = 'OPTIONAL', comment_photos = TRUE, use_attachment = TRUE WHERE id = ?", on.getId());
    }

    @BeforeEach
    void aPostToCommentOn() throws Exception {
        answer(NO_AD);
        article = write(member("adcmt-asker"), on, "하드 추천해 주세요", "본문");
        looked();
        siteSettings().put(AdCheckSettings.COMMENTS_KEY, true);
        answer(SURE);
        clearInvocations(ai);
    }

    private String post() {
        return LIST + article;
    }

    private long comment(HttpClient client, String content) throws Exception {
        assertThat(submitForm(client, post(), post() + "/comments", Map.of("content", content)).statusCode()).isEqualTo(302);
        looked();
        return lastComment();
    }

    private long lastComment() {
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM article_comments WHERE article_id = ?", Long.class, article);
    }

    private boolean secret(long comment) {
        return jdbcTemplate.queryForObject("SELECT is_secret FROM article_comments WHERE id = ?", Boolean.class, comment);
    }

    @Test
    void aSureAdvertisementIsClosedAndItsAuthorMayAnswerButNotOpenIt() throws Exception {
        var seller = member("adcmt-seller");
        long id = comment(seller, "여기가 제일 쌉니다");
        assertThat(reports("COMMENT", id)).singleElement().satisfies(report -> assertThat(report)
                .containsEntry("REASON", "광고 의심 90점, 비밀 댓글로 바꿈").containsEntry("BY_AI", true));
        assertThat(secret(id)).isTrue();
        assertThat(told("COMMENT_CLOSED", "adcmt-seller", id)).isOne();
        assertThat(page(seller, "/notifications")).contains("비밀 댓글로 바꿨습니다", "하드 추천해 주세요");
        assertThat(page(browser(), post())).doesNotContain("여기가 제일 쌉니다", "comment-held");
        // Nor does the post's author read it, here or in the notification they got before it was closed.
        var asker = member("adcmt-asker");
        assertThat(page(asker, post())).doesNotContain("여기가 제일 쌉니다", "comment-held");
        assertThat(page(asker, "/notifications")).doesNotContain("여기가 제일 쌉니다");

        var secretPath = post() + "/comments/" + id + "/secret";
        assertThat(page(seller, post())).contains("여기가 제일 쌉니다", "comment-held", "광고가 아닙니다</button>").doesNotContain(secretPath);
        assertThat(submitForm(seller, post(), secretPath, Map.of("secret", "false")).statusCode()).isEqualTo(409);
        submitForm(seller, post(), post() + "/comments/" + id + "/edit", Map.of("content", "고친 말"));
        assertThat(page(seller, post())).contains("여기가 제일 쌉니다").doesNotContain("고친 말");
        assertThat(secret(id)).isTrue();

        var notAd = post() + "/comments/" + id + "/not-ad";
        assertThat(submitForm(asker, post(), notAd, Map.of()).statusCode()).isEqualTo(404);
        assertThat(submitForm(seller, post(), notAd, Map.of()).statusCode()).isEqualTo(302);
        assertThat(page(seller, post())).contains("관리자에게 알렸습니다").doesNotContain("광고가 아닙니다</button>");
        assertThat(page(member("adcmt-manager"), "/boards/adcmt_on/reports")).contains("report-objected");
        assertThat(told("REPORT", "adcmt-manager", (Long) reports("COMMENT", id).getFirst().get("ID"))).isEqualTo(2);
        askedTimes(1);
    }

    @Test
    void noActionOpensItForGoodAndDoneLeavesItClosed() throws Exception {
        var seller = member("adcmt-seller");
        long wrong = comment(seller, "잘못 본 댓글");
        assertThat(status(wrong, "NO_ACTION")).isEqualTo(200);
        assertThat(page(browser(), post())).contains("잘못 본 댓글");
        assertThat(told("COMMENT_REOPENED", "adcmt-seller", wrong)).isOne();
        submitForm(seller, post(), post() + "/comments/" + wrong + "/edit", Map.of("content", "잘못 본 댓글을 고침"));
        looked();
        assertThat(secret(wrong)).as("the AI does not close it again").isFalse();
        askedTimes(1);

        long right = comment(seller, "진짜 광고 댓글");
        assertThat(status(right, "DONE")).isEqualTo(200);
        assertThat(secret(right)).isTrue();
        assertThat(page(seller, post())).contains("관리자가 광고로 확인해").doesNotContain("광고가 아닙니다</button>");
        assertThat(submitForm(seller, post(), post() + "/comments/" + right + "/not-ad", Map.of()).statusCode()).isEqualTo(409);
    }

    private int status(long comment, String status) throws Exception {
        return sendJson("PUT", "/api/admin/reports/" + reports("COMMENT", comment).getFirst().get("ID") + "/status", "adcmt-admin",
                PASSWORD, "{\"status\":\"" + status + "\"}").statusCode();
    }

    @Test
    void aManagerOpensItOnThePost() throws Exception {
        long id = comment(member("adcmt-seller"), "글에서 여는 댓글");
        submitForm(member("adcmt-manager"), post(), post() + "/comments/" + id + "/secret", Map.of("secret", "false"));
        assertThat(secret(id)).isFalse();
        assertThat(told("COMMENT_REOPENED", "adcmt-seller", id)).isOne();
        looked();
        askedTimes(1);
    }

    @Test
    void aSuspiciousOneIsOnlyReported() throws Exception {
        answer(AD);
        long id = comment(member("adcmt-seller"), "조금 수상한 댓글");
        assertThat(reports("COMMENT", id).getFirst()).containsEntry("REASON", "광고 의심 85점");
        assertThat(page(browser(), post())).contains("조금 수상한 댓글");
        assertThat(told("COMMENT_CLOSED", "adcmt-seller", id)).isZero();
    }

    @Test
    void onlyWhereAskedForAndNeverSecretOnesOrThoseOfWhoRunsTheBoard() throws Exception {
        var seller = member("adcmt-seller");
        comment(member("adcmt-manager"), "지기의 댓글");
        submitForm(seller, post(), post() + "/comments", Map.of("content", "비밀 댓글", "secret", "true"));
        looked();
        siteSettings().put(AdCheckSettings.COMMENTS_KEY, false);
        comment(seller, "댓글 보기를 끈 때");
        siteSettings().put(AdCheckSettings.COMMENTS_KEY, true);
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", article);
        comment(member("adcmt-asker"), "비밀글의 댓글");
        askedTimes(0);
    }

    @Test
    void aSecretCommentItsAuthorOpensIsLookedAt() throws Exception {
        var seller = member("adcmt-seller");
        submitForm(seller, post(), post() + "/comments", Map.of("content", "숨겼다 여는 광고", "secret", "true"));
        long id = lastComment();
        submitForm(seller, post(), post() + "/comments/" + id + "/secret", Map.of("secret", "false"));
        looked();
        assertThat(reports("COMMENT", id)).hasSize(1);
        assertThat(secret(id)).isTrue();
    }

    @Test
    void theAppTellsTheAuthorAndTakesTheirAnswer() throws Exception {
        long id = comment(member("adcmt-seller"), "앱에서 보는 광고 댓글");
        var comments = "/api/v1/boards/adcmt_on/articles/" + article + "/comments";
        var token = appToken("adcmt-seller", PASSWORD);
        assertThat(appCall("GET", comments, token, null).body()).contains("\"heldAd\":\"CLOSED\"");
        assertThat(appCall("GET", comments, appToken("adcmt-manager", PASSWORD), null).body()).doesNotContain("heldAd");
        assertThat(appCall("POST", comments + "/" + id + "/not-ad", null, null).statusCode()).isEqualTo(401);
        assertThat(appCall("POST", comments + "/" + id + "/not-ad", appToken("adcmt-asker", PASSWORD), null).statusCode()).isEqualTo(404);
        var answered = appCall("POST", comments + "/" + id + "/not-ad", token, null);
        assertThat(answered.body()).contains("\"state\":\"OBJECTED\"");
        assertThat(appCall("GET", comments, token, null).body()).contains("\"heldAd\":\"OBJECTED\"");
    }

    @SuppressWarnings("unchecked")
    private List<AiImage> shown() {
        ArgumentCaptor<List<AiImage>> images = ArgumentCaptor.captor();
        verify(ai).ask(any(), any(), anyString(), images.capture(), anyInt());
        return images.getValue();
    }

    private void commentWithPhoto() throws Exception {
        submitMultipart(member("adcmt-seller"), post(), post() + "/comments", Map.of("content", "사진 보세요"),
                List.of(new Part("photo", "전단.png", "image/png", png(1200, 600))));
        looked();
    }

    @Test
    void theCommentsPhotoIsShownInTheSizeOfThePage() throws Exception {
        siteSettings().put(AdCheckSettings.PHOTOS_KEY, true);
        answer("{\"score\":85,\"reason\":\"사진 속 전화번호\",\"photo\":true}");
        commentWithPhoto();
        assertThat(shown()).singleElement().satisfies(image -> {
            assertThat(image.mediaType()).startsWith("image/");
            assertThat(image.bytes()).isNotEmpty();
        });
        assertThat(reports("COMMENT", lastComment()).getFirst()).containsEntry("REASON", "광고 의심 85점, 사진");
    }

    @Test
    void photosStayHereUnlessTurnedOn() throws Exception {
        commentWithPhoto();
        assertThat(shown()).isEmpty();
    }

    @Test
    void aPostShowsItsFirstThreePhotos() throws Exception {
        siteSettings().put(AdCheckSettings.PHOTOS_KEY, true);
        var path = LIST + "write";
        var sent = submitMultipart(member("adcmt-seller"), path, path, fields("사진만 있는 글", "사진", false), List.of(
                new Part("files", "1.png", "image/png", png(40, 20)), new Part("files", "2.png", "image/png", png(41, 20)),
                new Part("files", "메모.txt", "text/plain", "메모".getBytes()), new Part("files", "3.png", "image/png", png(42, 20)),
                new Part("files", "4.png", "image/png", png(43, 20))));
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(302);
        looked();
        assertThat(shown()).hasSize(3).allSatisfy(image -> assertThat(image.mediaType()).isEqualTo("image/png"));
    }
}
