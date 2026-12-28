package com.javaboard.controller.board;

import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.ArticleCommentRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 게시판 설정 "비밀 댓글을 볼 수 있는 사람": a new secret comment is also for the post's author and whoever a reply answers, and
 * for nobody else. A board without it is in {@link SecretArticleTest}. Usernames start with "scs-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SecretCommentSharingTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private ArticleCommentRepository comments;

    private Board market;
    private Board always;

    @BeforeAll
    void seed() {
        members(Map.of("scs-seller", "파는이", "scs-buyer", "사는이", "scs-other", "지나는이", "scs-manager", "장터지기"));
        var group = openGroup("scs_group", "비밀 댓글 그룹");
        market = board(group, "scs_market", "흥정 게시판", true);
        always = board(group, "scs_always", "늘 비밀 게시판", true);
        for (var board : List.of(market, always)) {
            grantDefaults("BOARD", board.getId());
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("scs-manager"));
        }
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL', use_report = true, comment_photos = true WHERE id = ?",
                market.getId());
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'ALWAYS' WHERE id = ?", always.getId());
        share(true);
    }

    private void share(boolean shared) {
        jdbcTemplate.update("UPDATE boards SET secret_comments_shared = ? WHERE id IN (?, ?)", shared, market.getId(), always.getId());
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private long secretComment(HttpClient client, Board board, long article, String content, Long parent) throws Exception {
        return comment(client, board, article, content, parent, true, List.of());
    }

    private long comment(HttpClient client, Board board, long article, String content, Long parent, boolean secret,
                         List<Part> files) throws Exception {
        var fields = new LinkedHashMap<>(Map.of("content", content));
        if (secret) {
            fields.put("secret", "true");
        }
        if (parent != null) {
            fields.put("parentId", String.valueOf(parent));
        }
        var path = post(board, article);
        var sent = files.isEmpty() ? submitForm(client, path, path + "/comments", fields)
                : submitMultipart(client, path, path + "/comments", fields, files);
        var matcher = COMMENT_ID.matcher(location(sent));
        assertThat(matcher.find()).as(location(sent)).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    @Test
    void aSecretCommentIsForThePostsAuthorAndAnAnswerForWhomItAnswers() throws Exception {
        var seller = member("scs-seller");
        var buyer = member("scs-buyer");
        var other = member("scs-other");
        long article = write(seller, market, "서버 팝니다", "본문");
        var path = post(market, article);
        long offer = secretComment(buyer, market, article, "십만원에 주세요", null);
        long answer = secretComment(seller, market, article, "십일만원이면 드려요", offer);
        long others = secretComment(other, market, article, "저는 구만원이요", null);

        assertThat(page(seller, path)).contains("십만원에 주세요", "십일만원이면 드려요", "저는 구만원이요");
        assertThat(page(buyer, path)).as("not what others asked").contains("십만원에 주세요", "십일만원이면 드려요")
                .doesNotContain("저는 구만원이요");
        assertThat(page(other, path)).contains("저는 구만원이요", "비밀글입니다.").doesNotContain("십만원에 주세요", "십일만원이면");
        assertThat(page(browser(), path)).doesNotContain("십만원에 주세요", "십일만원이면", "저는 구만원이요");

        // An answer to an open comment goes to its writer too, not to others in the talk.
        long open = comment(other, market, article, "아직 있나요", null, false, List.of());
        secretComment(seller, market, article, "네 전화 주세요", open);
        assertThat(page(other, path)).contains("네 전화 주세요");
        assertThat(page(buyer, path)).doesNotContain("네 전화 주세요");

        // Whoever sees it may report it, and nobody answers what they cannot see.
        assertThat(get(buyer, path + "/comments/" + answer + "/report").statusCode()).isEqualTo(200);
        assertThat(get(buyer, path + "/comments/" + others + "/report").statusCode()).isNotEqualTo(200);
        var before = comments.findByArticle(market.getId(), article).size();
        submitForm(buyer, path, path + "/comments", Map.of("content", "못 보는 것에 답", "parentId", String.valueOf(others)));
        assertThat(comments.findByArticle(market.getId(), article)).hasSize(before);
    }

    @Test
    void theAppShowsThemToTheSamePeople() throws Exception {
        var seller = appToken("scs-seller", PASSWORD);
        var buyer = appToken("scs-buyer", PASSWORD);
        long article = write(member("scs-seller"), market, "앱에서 흥정", "본문");
        var base = "/api/v1/boards/" + market.getCode() + "/articles/" + article + "/comments";
        assertThat(appCall("GET", "/api/v1/boards/" + market.getCode(), seller, null).body())
                .contains("\"secretCommentsShared\":true");
        var sent = appCall("POST", base, buyer, "{\"content\":\"앱 비밀 흥정\",\"secret\":true}");
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
        assertThat(appCall("GET", base, seller, null).body()).contains("앱 비밀 흥정");
        assertThat(appCall("GET", base, buyer, null).body()).contains("앱 비밀 흥정");
        assertThat(appCall("GET", base, appToken("scs-other", PASSWORD), null).body()).doesNotContain("앱 비밀 흥정");
        assertThat(appCall("GET", base, null, null).body()).doesNotContain("앱 비밀 흥정");
    }

    @Test
    void whoReadsACommentIsSettledWhenItIsWritten() throws Exception {
        var seller = member("scs-seller");
        var buyer = member("scs-buyer");
        long article = write(seller, market, "설정을 바꾸는 글", "본문");
        var path = post(market, article);
        share(false);
        try {
            secretComment(buyer, market, article, "켜기 전 비밀", null);
        } finally {
            share(true);
        }
        long after = secretComment(buyer, market, article, "켠 뒤 비밀", null);
        assertThat(page(seller, path)).as("turning it on reveals nothing written before").contains("켠 뒤 비밀")
                .doesNotContain("켜기 전 비밀");
        share(false);
        try {
            assertThat(page(seller, path)).as("nor does turning it off take back what was told").contains("켠 뒤 비밀");
        } finally {
            share(true);
        }

        // Opened and made secret again by its writer it is as before.
        for (var secret : List.of("false", "true")) {
            submitForm(buyer, path, path + "/comments/" + after + "/secret", Map.of("secret", secret));
        }
        assertThat(page(seller, path)).contains("켠 뒤 비밀");
    }

    @Test
    void aCommentLockedByAManagerIsClosedToThePostsAuthor() throws Exception {
        var seller = member("scs-seller");
        var buyer = member("scs-buyer");
        long article = write(seller, market, "징계 댓글 글", "본문");
        var path = post(market, article);
        long bad = comment(buyer, market, article, "지저분한 댓글", null, false, List.of());
        submitForm(member("scs-manager"), path, path + "/comments/" + bad + "/secret", Map.of("secret", "true"));
        assertThat(page(seller, path)).doesNotContain("지저분한 댓글");
        assertThat(page(buyer, path)).contains("지저분한 댓글");
    }

    @Test
    void aBoardWhereAllIsSecretSharesItsCommentsToo() throws Exception {
        var seller = member("scs-seller");
        var manager = member("scs-manager");
        long article = write(seller, always, "늘 비밀인 글", "본문");
        var path = post(always, article);
        long answer = comment(manager, always, article, "운영자의 비밀 답", null, false, List.of());
        assertThat(comments.findById(answer).orElseThrow().isSecret()).isTrue();
        assertThat(page(seller, path)).contains("운영자의 비밀 답");
        assertThat(page(manager, path)).as("no choice, but who reads it").contains("나와 글쓴이, 관리자만 봅니다")
                .doesNotContain("comment-secret-choice");
        share(false);
        try {
            assertThat(page(manager, path)).doesNotContain("comment-secret-note", "관리자만 봅니다");
        } finally {
            share(true);
        }
    }

    @Test
    void searchesAndPhotosFollow() throws Exception {
        var seller = member("scs-seller");
        var buyer = member("scs-buyer");
        var other = member("scs-other");
        long article = write(seller, market, "찾아볼 장터 글", "본문");
        long id = comment(buyer, market, article, "scsword 비밀 사진", null, true,
                List.of(new Part("photo", "사진.png", "image/png", png(300, 200))));
        var answered = write(other, market, "답글을 찾을 글", "본문");
        long open = comment(buyer, market, answered, "공개 물음", null, false, List.of());
        secretComment(other, market, answered, "scsreply 비밀 답글", open);

        for (var search : List.of("/boards/" + market.getCode() + "?field=COMMENT&q=", "/search?q=")) {
            assertThat(page(seller, search + "scsword")).as(search).contains(post(market, article));
            assertThat(page(other, search + "scsword")).as(search).doesNotContain(post(market, article));
            assertThat(page(buyer, search + "scsreply")).as(search).contains(post(market, answered));
            assertThat(page(seller, search + "scsreply")).as(search).doesNotContain(post(market, answered));
        }
        var image = post(market, article) + "/comment-images/" + comments.findById(id).orElseThrow().getImageId();
        assertThat(get(seller, image).statusCode()).isEqualTo(200);
        assertThat(get(other, image).statusCode()).isNotEqualTo(200);
        assertThat(get(browser(), image).statusCode()).isNotEqualTo(200);
    }

    @Test
    void theFormsSayWhoWillReadIt() throws Exception {
        var seller = member("scs-seller");
        var buyer = member("scs-buyer");
        long article = write(seller, market, "안내 글", "본문");
        var path = post(market, article);
        long offer = secretComment(buyer, market, article, "비밀 물음", null);

        assertThat(page(buyer, path)).contains(">나와 글쓴이, 관리자만 봅니다<");
        assertThat(page(member("scs-other"), path)).as("no answer to what one cannot see")
                .doesNotContain("data-reply-to=\"" + offer + "\"");
        assertThat(replyButton(page(seller, path), offer)).contains("data-secret=\"true\"")
                .contains("data-secret-note=\"나와 사는이님, 관리자만 봅니다\"");
        long open = comment(buyer, market, article, "공개 물음", null, false, List.of());
        assertThat(replyButton(page(seller, path), open)).doesNotContain("data-secret=\"");
        assertThat(replyButton(page(member("scs-other"), path), open))
                .contains("data-secret-note=\"나와 글쓴이, 사는이님, 관리자만 봅니다\"");
        share(false);
        try {
            assertThat(replyButton(page(buyer, path), offer)).doesNotContain("data-secret");
        } finally {
            share(true);
        }
    }

    private static String replyButton(String page, long comment) {
        var button = Pattern.compile("<button[^>]*data-reply-to=\"" + comment + "\"[^>]*>").matcher(page);
        assertThat(button.find()).isTrue();
        return button.group();
    }

    @Test
    void aCopyKeepsItsReaders() throws Exception {
        var seller = member("scs-seller");
        long article = write(seller, market, "복사할 흥정 글", "본문");
        long id = secretComment(member("scs-buyer"), market, article, "복사되는 비밀", null);
        var comment = comments.findById(id).orElseThrow();
        var copy = transactionTemplate.execute(status -> comments.findById(id).orElseThrow().copyTo(
                entityManager.find(ArticleComment.class, id).getArticle(), null));
        assertThat(comment.isSharedWith(Long.valueOf(userId("scs-seller")))).isTrue();
        assertThat(copy.isSharedWith(Long.valueOf(userId("scs-seller")))).isTrue();
        assertThat(copy.isSharedWith(Long.valueOf(userId("scs-other")))).isFalse();
        assertThat(copy.isSharedWith(null)).isFalse();
    }
}
