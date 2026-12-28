package com.javaboard.controller.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.board.SecretAccess;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Secret posts and comments (비밀글): the board's mode (OFF, OPTIONAL, ALWAYS), only the item's own author,
 * administrators and board managers see it (not the author of the post a secret comment is under), replies do not
 * inherit it, moderators lock and unlock any post or comment without marking it edited, and searches leave out what
 * the viewer may not see. Usernames start with "secret-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SecretArticleTest extends BoardWebTest {

    private static final String ADMIN = "secret-admin";
    /** The lock, then tags only, then the title's "자물쇠확인 " (marked in the search's results). */
    private static final String LOCK_BEFORE = "class=\"secret-mark[^>]*>\\s*<svg[^>]*><path[^>]*></svg></span>(\\s*<[^>]*>)*자물쇠확인(</mark>)? ";
    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board optional;
    private Board always;
    private Board off;

    @BeforeAll
    void seed() {
        members(Map.of("secret-writer", "비밀글쓴이", "secret-other", "남의글보는이", "secret-manager", "비밀관리자",
                "secret-commenter", "비밀댓글쓴이"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(
                new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN)));
        var group = openGroup("secret_group", "비밀글 그룹");
        optional = board(group, "secret_optional", "비밀글 선택 게시판", true);
        always = board(group, "secret_always", "항상 비밀글 게시판", true);
        off = board(group, "secret_off", "비밀글 안 쓰는 게시판", true);
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL', use_scrap = true WHERE id = ?", optional.getId());
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'ALWAYS' WHERE id = ?", always.getId());
        for (var board : new Board[]{optional, always, off}) {
            grantDefaults("BOARD", board.getId());
            allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("secret-manager"));
        }
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private long write(HttpClient client, Board board, String title, boolean secret, boolean notice) throws Exception {
        var fields = new LinkedHashMap<>(fields(title, title + " 본문", notice));
        if (secret) {
            fields.put("secret", "true");
        }
        var path = "/boards/" + board.getCode() + "/write";
        return postId(submitForm(client, path, path, fields));
    }

    private long comment(HttpClient client, Board board, long article, String content, boolean secret, Long parent)
            throws Exception {
        var fields = new LinkedHashMap<String, String>();
        fields.put("content", content);
        if (secret) {
            fields.put("secret", "true");
        }
        if (parent != null) {
            fields.put("parentId", String.valueOf(parent));
        }
        var matcher = COMMENT_ID.matcher(location(submitForm(client, post(board, article), post(board, article) + "/comments", fields)));
        assertThat(matcher.find()).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    private boolean secret(String table, long id) {
        return jdbcTemplate.queryForObject("SELECT is_secret FROM " + table + " WHERE id = ?", Boolean.class, id);
    }

    private int status(HttpClient client, String path) throws Exception {
        return get(client, path).statusCode();
    }

    @Test
    void theAuthorsOwnListsAndTheSearchShowTheLockBeforeTheTitle() throws Exception {
        var writer = member("secret-writer");
        long hidden = write(writer, optional, "자물쇠확인 비밀글", true, false);
        write(writer, optional, "자물쇠확인 보통글", false, false);
        submitForm(writer, post(optional, hidden), post(optional, hidden) + "/scrap", Map.of());

        for (var path : List.of("/my", "/my/articles", "/my/scraps", "/search?q=" + URLEncoder.encode("자물쇠확인", StandardCharsets.UTF_8),
                post(optional, hidden),
                "/admin/members/" + userId("secret-writer") + "/activity")) {
            var html = page(path.startsWith("/admin") ? admin() : writer, path);
            assertThat(html).as(path).containsPattern(LOCK_BEFORE + "비밀글");
            assertThat(html).as(path + ": not on an open post").doesNotContainPattern(LOCK_BEFORE + "보통글");
        }
    }

    private HttpClient admin() throws Exception {
        var client = browser();
        login(client, ADMIN, PASSWORD);
        return client;
    }

    private HttpResponse<String> ask(HttpClient client, String path) throws Exception {
        return client.send(request(path).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** What a list asks when a secret post's title is pressed (SecretPostController): only a refusal for being secret is told there. */
    @Test
    void aListIsToldWhyASecretPostWouldNotOpen() throws Exception {
        var writer = member("secret-writer");
        long hidden = write(writer, optional, "목록에서 누른 비밀글", true, false);
        var asked = post(optional, hidden) + "?refusal";
        for (var reader : List.of(browser(), member("secret-other"))) {
            var answer = ask(reader, asked);
            assertThat(answer.statusCode()).isEqualTo(200);
            assertThat(answer.body()).contains(SecretAccess.REFUSED).doesNotContain("목록에서 누른");
            assertThat(answer.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        }
        for (var reader : List.of(writer, member("secret-manager"), admin())) {
            assertThat(ask(reader, asked).statusCode()).as("it opens").isEqualTo(204);
        }
        assertThat(jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, hidden))
                .as("asking is not reading").isZero();
        long open = write(writer, optional, "누구나 보는 글", false, false);
        assertThat(ask(browser(), post(optional, open) + "?refusal").statusCode()).isEqualTo(204);
        assertThat(ask(browser(), post(optional, 999_999_999) + "?refusal").statusCode()).as("its own page says it").isEqualTo(204);
    }

    @Test
    void onlyTheAuthorAndModeratorsSeeASecretPost() throws Exception {
        var writer = member("secret-writer");
        long hidden = write(writer, optional, "선택한 비밀글", true, false);
        assertThat(secret("articles", hidden)).isTrue();
        var other = member("secret-other");

        assertThat(page(other, "/boards/" + optional.getCode())).as("the list shows its title with a lock")
                .contains("선택한 비밀글", "secret-mark");
        // Without a layout only the first 12 boards have a box, and other classes' boards may come first.
        siteSettings().set("home.rows", "recent\n" + optional.getCode());
        var home = page(other, "/");
        var lockThenTitle = "title-line[^>]*><span class=\"secret-mark[^>]*>\\s*<svg[^>]*><path[^>]*></svg></span><span class=\"post-title[^>]*>선택한 비밀글<";
        int newest = home.indexOf("id=\"recent-posts\"");
        assertThat(home.substring(newest, home.indexOf("</section>", newest))).as("before it in the newest posts").containsPattern(lockThenTitle);
        assertThat(home.substring(home.indexOf("data-board=\"" + optional.getCode()))).as("and in the board's box").containsPattern(lockThenTitle);
        var refused = get(other, post(optional, hidden));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains(SecretAccess.REFUSED).doesNotContain("선택한 비밀글 본문");
        assertThat(status(browser(), post(optional, hidden))).as("visitors").isEqualTo(403);
        assertThat(page(writer, post(optional, hidden))).contains("선택한 비밀글 본문", "secret-mark")
                .doesNotContain("secret-button");
        assertThat(page(member("secret-manager"), post(optional, hidden))).contains("선택한 비밀글 본문", "secret-button");
        assertThat(page(admin(), post(optional, hidden))).contains("선택한 비밀글 본문", "secret-button");

        submitForm(other, "/boards/" + optional.getCode(), post(optional, hidden) + "/scrap", Map.of());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_scraps WHERE article_id = ?", Integer.class,
                hidden)).as("no scrap of a post the member cannot see").isZero();
        assertThat(status(other, post(optional, hidden) + "/reply")).as("no reply to it either").isEqualTo(403);

        long reply = reply(writer, optional, hidden, "공개 답글");
        assertThat(secret("articles", reply)).as("a reply does not take its parent's secrecy").isFalse();
        assertThat(page(other, post(optional, reply))).contains("공개 답글");

        long notice = write(member("secret-manager"), optional, "잠깐 잠근 공지", true, true);
        assertThat(page(other, "/boards/" + optional.getCode())).contains("잠깐 잠근 공지");
        assertThat(status(other, post(optional, notice))).as("a notice may be secret").isEqualTo(403);
    }

    @Test
    void theBoardModeDecides() throws Exception {
        var writer = member("secret-writer");
        var other = member("secret-other");
        long always = write(writer, this.always, "항상 비밀글", false, false);
        assertThat(secret("articles", always)).isTrue();
        assertThat(status(other, post(this.always, always))).isEqualTo(403);
        assertThat(page(writer, "/boards/" + this.always.getCode() + "/write")).contains("secret-always")
                .doesNotContain("secret-choice");

        long open = write(writer, off, "비밀글 안 되는 글", true, false);
        assertThat(secret("articles", open)).as("OFF ignores the request").isFalse();
        assertThat(page(writer, "/boards/" + off.getCode() + "/write")).doesNotContain("secret-choice", "secret-always");
        assertThat(page(writer, "/boards/" + optional.getCode() + "/write")).contains("secret-choice");

        long chosen = write(writer, optional, "고쳐서 비밀글", false, false);
        var edit = post(optional, chosen) + "/edit";
        var fields = new LinkedHashMap<>(fields("고쳐서 비밀글", "본문", false));
        fields.put("secret", "true");
        submitForm(writer, edit, edit, fields);
        assertThat(secret("articles", chosen)).as("the author chooses on an OPTIONAL board").isTrue();
    }

    @Test
    void moderatorsLockAnyPostWithoutMarkingItEdited() throws Exception {
        var writer = member("secret-writer");
        var other = member("secret-other");
        long article = write(writer, off, "징계할 글", false, false);
        var path = post(off, article);

        assertThat(submitForm(writer, path, path + "/secret", Map.of("secret", "true")).statusCode())
                .as("only moderators").isEqualTo(403);
        assertThat(secret("articles", article)).isFalse();

        var manager = member("secret-manager");
        assertThat(location(submitForm(manager, path, path + "/secret", Map.of("secret", "true")))).isEqualTo(path);
        assertThat(secret("articles", article)).as("even where authors cannot choose").isTrue();
        assertThat(status(other, path)).isEqualTo(403);
        assertThat(page(writer, path)).contains("징계할 글 본문").doesNotContain("<dt>수정");
        assertThat(lastAudit("ARTICLE_SECRET")).containsEntry("target_id", String.valueOf(article))
                .containsEntry("board_id", off.getId());

        assertThat(page(admin(), "/admin/boards/" + off.getId() + "/notices")).contains("secret-toggle", "비밀글 해제");
        assertThat(sendJson("PUT", "/api/admin/boards/" + off.getId() + "/articles/" + article + "/secret", ADMIN, PASSWORD,
                "{\"secret\":false}").statusCode()).isEqualTo(200);
        assertThat(secret("articles", article)).isFalse();
        assertThat(lastAudit("BOARD_SECRET_UPDATE")).containsEntry("target_id", String.valueOf(article));
        assertThat(page(other, path)).contains("징계할 글 본문");
    }

    @Test
    void aRefusedSecretCommentIsStillSecretInTheFormThatComesBack() throws Exception {
        var commenter = member("secret-commenter");
        var path = post(optional, write(member("secret-writer"), optional, "비밀 댓글이 거절되는 글", false, false));
        assertThat(secretTick(page(commenter, path))).doesNotContain("checked");
        for (boolean secret : new boolean[]{true, false}) {
            var fields = new LinkedHashMap<String, String>(Map.of("content", "가".repeat(2_001)));
            if (secret) {
                fields.put("secret", "true");
            }
            submitForm(commenter, path, path + "/comments", fields);
            assertThat(secretTick(page(commenter, path)).contains("checked=\"checked\"")).isEqualTo(secret);
            assertThat(secretTick(page(commenter, path))).as("a page opened anew").doesNotContain("checked=");
        }
    }

    /** The "비밀글" tick of the form under the comments. */
    private static String secretTick(String page) {
        var tick = Pattern.compile("<form id=\"comment-form\".*?(<input type=\"checkbox\" name=\"secret\"[^>]*>)<span[^>]*>비밀글</span>\\s*"
                + "<span[^>]*>나와 관리자만 봅니다</span>", Pattern.DOTALL).matcher(page);
        assertThat(tick.find()).isTrue();
        return tick.group(1);
    }

    @Test
    void secretCommentsAreTheirAuthorsAndModeratorsOnly() throws Exception {
        var writer = member("secret-writer");
        long article = write(writer, optional, "댓글 받을 글", false, false);
        var path = post(optional, article);
        var commenter = member("secret-commenter");
        long hidden = comment(commenter, optional, article, "글쓴이도 못 보는 댓글", true, null);
        assertThat(secret("article_comments", hidden)).isTrue();

        assertThat(page(writer, path)).as("not even the post's author").contains("비밀글입니다.", "comment-secret")
                .doesNotContain("글쓴이도 못 보는 댓글");
        assertThat(page(commenter, path)).contains("글쓴이도 못 보는 댓글", "comment-secret-button");
        assertThat(page(member("secret-manager"), path)).contains("글쓴이도 못 보는 댓글");

        int before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?", Integer.class, article);
        var fields = Map.of("content", "볼 수 없는 댓글에 답글", "parentId", String.valueOf(hidden));
        submitForm(writer, path, path + "/comments", fields);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?", Integer.class,
                article)).as("no reply to a secret comment one cannot see").isEqualTo(before);

        long open = comment(writer, optional, article, "공개 답댓글", false, null);
        long answer = comment(commenter, optional, article, "비밀 댓글의 공개 답글", false, hidden);
        assertThat(secret("article_comments", answer)).as("not inherited").isFalse();
        assertThat(page(member("secret-other"), path)).contains("공개 답댓글", "비밀 댓글의 공개 답글");
        assertThat(secret("article_comments", open)).isFalse();

        // As the post's page sends it: the answer says where the comment is.
        var shown = submitInPlace(commenter, path, path + "/comments/" + hidden + "/secret", Map.of("secret", "false"));
        assertThat((String) JsonPath.read(shown.body(), "$.address")).isEqualTo(path + "?c=" + hidden);
        assertThat(page(writer, path)).contains("글쓴이도 못 보는 댓글");
        assertThat(lastAudit("COMMENT_SECRET")).containsEntry("target_id", String.valueOf(hidden));

        long offArticle = write(writer, off, "비밀 댓글 안 되는 글", false, false);
        long offComment = comment(commenter, off, offArticle, "비밀 요청이 무시되는 댓글", true, null);
        assertThat(secret("article_comments", offComment)).isFalse();
        var offPath = post(off, offArticle);
        assertThat(submitForm(commenter, offPath, offPath + "/comments/" + offComment + "/secret", Map.of("secret", "true"))
                .statusCode()).as("authors choose only on OPTIONAL boards").isEqualTo(403);
        assertThat(submitInPlace(commenter, offPath, offPath + "/comments/" + offComment + "/secret", Map.of("secret", "true"))
                .statusCode()).isEqualTo(403);
        assertThat(secret("article_comments", offComment)).isFalse();
        submitForm(member("secret-manager"), offPath, offPath + "/comments/" + offComment + "/secret", Map.of("secret", "true"));
        assertThat(secret("article_comments", offComment)).as("moderators always").isTrue();
        assertThat(page(writer, offPath)).doesNotContain("수정됨");
        jdbcTemplate.update("UPDATE article_comments SET updated_at = DATEADD('MINUTE', 10, created_at) WHERE id = ?", offComment);
        assertThat(page(writer, offPath)).as("an edit shows for a while").contains("수정됨");
        jdbcTemplate.update("UPDATE article_comments SET created_at = DATEADD('DAY', -40, created_at), "
                + "updated_at = DATEADD('DAY', -40, updated_at) WHERE id = ?", offComment);
        assertThat(page(writer, offPath)).as("not after board.edited_mark_days (3)").doesNotContain("수정됨");
    }

    @Test
    void searchesLeaveOutWhatTheViewerMayNotSee() throws Exception {
        var writer = member("secret-writer");
        var other = member("secret-other");
        long hidden = write(writer, optional, "zqsecretpost 제목", true, false);
        long open = write(writer, optional, "공개된 검색 글", false, false);
        comment(member("secret-commenter"), optional, open, "zqsecretcomment 비밀", true, null);
        var board = "/boards/" + optional.getCode();

        assertThat(page(other, board + "?field=ALL&q=zqsecretpost")).doesNotContain(post(optional, hidden) + "\"");
        assertThat(page(writer, board + "?field=ALL&q=zqsecretpost")).contains(post(optional, hidden));
        assertThat(page(member("secret-manager"), board + "?field=ALL&q=zqsecretpost")).contains(post(optional, hidden));
        assertThat(page(other, board + "?field=COMMENT&q=zqsecretcomment")).doesNotContain("공개된 검색 글");
        assertThat(page(member("secret-commenter"), board + "?field=COMMENT&q=zqsecretcomment")).contains("공개된 검색 글");

        assertThat(page(other, "/search?q=zqsecretpost")).doesNotContain(post(optional, hidden));
        assertThat(page(writer, "/search?q=zqsecretpost")).contains(post(optional, hidden));
        assertThat(page(other, "/search?q=zqsecretcomment")).doesNotContain("공개된 검색 글");
    }
}
