package com.javaboard.controller.board;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comments under posts: writing, replying (two levels), editing and deleting as the board's permissions allow; a
 * deleted comment with replies shown as "삭제된 댓글입니다." or hidden as the board says, with its replies kept, and the
 * page come back to after deleting; the answers to a comment sent in place; posts with other members' comments; comments
 * of a purged member. Usernames start with "cmt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardCommentTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private com.javaboard.service.board.comment.CommentReplyLimit replyLimit;

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board shown;
    private Board hidden;
    private Board quiet;
    private Board membersOnly;

    @BeforeAll
    void seed() {
        members(Map.of("cmt-writer", "댓글쓴이", "cmt-other", "다른댓글러", "cmt-manager", "댓글지기", "cmt-leaver", "떠날댓글러"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("cmt-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var group = openGroup("cmt_group", "댓글 그룹");
        shown = board(group, "cmt_shown", "댓글 표시", true, DeletedCommentDisplay.SHOW_TEXT);
        grantDefaults("BOARD", shown.getId());
        allow("BOARD", shown.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("cmt-manager"));
        hidden = board(group, "cmt_hidden", "댓글 숨김", true, DeletedCommentDisplay.HIDE);
        // Members may post here but not comment.
        quiet = board(group, "cmt_quiet", "댓글 없음", true);
        allow("BOARD", quiet.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "1");
        allow("BOARD", quiet.getId(), AclPermission.READ, AclSubjectType.LEVEL, "1");
        allow("BOARD", quiet.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
        // Members only: visitors may not list or read.
        membersOnly = board(group, "cmt_members", "회원 게시판", true);
        allow("BOARD", membersOnly.getId(), AclPermission.LIST, AclSubjectType.LEVEL, "2");
        allow("BOARD", membersOnly.getId(), AclPermission.READ, AclSubjectType.LEVEL, "2");
        allow("BOARD", membersOnly.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "2");
    }

    private static String post(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    private HttpResponse<String> send(HttpClient client, Board board, long article, String action, Map<String, String> fields)
            throws Exception {
        return submitForm(client, post(board, article), post(board, article) + action, fields);
    }

    private long comment(HttpClient client, Board board, long article, String content) throws Exception {
        return commentId(send(client, board, article, "/comments", Map.of("content", content)));
    }

    private long replyTo(HttpClient client, Board board, long article, long parent, String content) throws Exception {
        return commentId(send(client, board, article, "/comments", Map.of("content", content, "parentId", String.valueOf(parent))));
    }

    private static long commentId(HttpResponse<String> response) {
        var matcher = COMMENT_ID.matcher(location(response));
        assertThat(matcher.find()).as(location(response)).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    private int rows(long commentId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE id = ?", Integer.class, commentId);
    }

    @Test
    void commentsWithControlCharactersAreSentBackWithAMessage() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "제어 문자 글", "본문");
        var refused = send(writer, shown, article, "/comments", Map.of("content", "널\u0000문자"));
        assertThat(location(refused)).endsWith("#comment-form");
        assertThat(page(writer, post(shown, article))).contains("댓글에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?",
                Integer.class, article)).isZero();

        long kept = comment(writer, shown, article, "첫 줄\n둘째 줄");
        assertThat(jdbcTemplate.queryForObject("SELECT content FROM article_comments WHERE id = ?", String.class, kept))
                .isEqualTo("첫 줄\n둘째 줄");
        assertThat(page(writer, post(shown, article))).as("a comment tells its day, also today")
                .containsPattern("comment-time[^>]*>(<span class=\"this-year\">\\d{4}-</span>|\\d{4}-)\\d{2}-\\d{2} \\d{2}:\\d{2}<");
        jdbcTemplate.update("UPDATE article_comments SET created_at = DATEADD('DAY', -1, created_at) WHERE id = ?", kept);
        assertThat(page(writer, post(shown, article))).as("only the day from the next day on, as in the lists")
                .containsPattern("comment-time[^>]*>(<span class=\"this-year\">\\d{4}-</span>|\\d{4}-)\\d{2}-\\d{2}<");
    }

    @Autowired
    private SiteAnalytics analytics;

    @Test
    void googleAnalyticsGetsTheBoardsNameInsteadOfTheTitleOfAMembersOnlyPost() throws Exception {
        var writer = member("cmt-writer");
        long open = write(writer, shown, "공개 글 제목", "본문");
        long closed = write(writer, membersOnly, "분석에 안 갈 제목", "본문");
        setAnalytics("G-AB12CD34EF");
        try {
            // By default: public posts send their title, members-only posts their board's name.
            assertThat(analyticsTag(page(writer, post(shown, open)))).doesNotContain("data-title");
            assertThat(analyticsTag(page(writer, post(membersOnly, closed))))
                    .contains("data-title=\"회원 게시판 | ").doesNotContain("분석에 안 갈 제목");
            // The two settings turn each the other way.
            setting(SiteAnalytics.PUBLIC_TITLES_KEY, "false");
            setting(SiteAnalytics.MEMBER_TITLES_KEY, "true");
            assertThat(analyticsTag(page(writer, post(shown, open)))).contains("data-title=\"댓글 표시 | ");
            assertThat(analyticsTag(page(writer, post(membersOnly, closed)))).doesNotContain("data-title");
        } finally {
            setAnalytics("");
            setting(SiteAnalytics.PUBLIC_TITLES_KEY, "true");
            setting(SiteAnalytics.MEMBER_TITLES_KEY, "false");
        }
    }

    /** The site's analytics script tag (fragments/head.html). */
    private static String analyticsTag(String page) {
        int at = page.indexOf("data-id=\"G-");
        assertThat(at).as("analytics on the page").isPositive();
        return page.substring(page.lastIndexOf("<script", at), page.indexOf("</script>", at));
    }

    private void setAnalytics(String id) {
        setting(SiteAnalytics.KEY, id);
    }

    private void setting(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
        settingCache.onSaved(new com.javaboard.service.settings.SiteSettingChangedEvent(key));
    }

    @Test
    void aReplysReplyFormStartsWithTheNicknameWhichTheThreadShowsApart() throws Exception {
        var writer = member("cmt-writer");
        var other = member("cmt-other");
        long article = write(writer, shown, "골뱅이 글", "본문");
        long parent = comment(writer, shown, article, "골뱅이 댓글");
        long reply = replyTo(other, shown, article, parent, "첫 답");
        var page = page(writer, post(shown, article));
        assertThat(page).as("a reply's 답글 form names whom it answers, a comment's does not")
                .contains("data-toggle=\"reply-form-" + reply + "\"", "data-toggle=\"reply-form-" + parent + "\"",
                        "data-reply-to=\"" + reply + "\" data-reply-start=\"@다른댓글러 \"", "data-reply-to=\"" + parent + "\"")
                .doesNotContain("data-reply-to=\"" + parent + "\" data-reply-start")
                .as("one form for every comment's answer, made where 답글 is pressed (site-ui/board.js)")
                .containsOnlyOnce("<template id=\"reply-form\"").containsOnlyOnce("name=\"parentId\"")
                .satisfies(inOrder("<template id=\"reply-form\"", "id=\"reply-form-new\"", "name=\"_csrf\"", "name=\"parentId\"", "</template>"));

        replyTo(writer, shown, article, reply, "@다른댓글러 고마워요");
        replyTo(writer, shown, article, reply, "@없는사람 안녕");
        var after = page(other, post(shown, article));
        assertThat(after).contains("<span class=\"comment-mention mr-1 text-slate-400\">@다른댓글러</span> 고마워요")
                .contains("@없는사람 안녕").doesNotContain("comment-mention mr-1 text-slate-400\">@없는사람");

        var token = appToken("cmt-other", PASSWORD);
        assertThat(appCall("GET", "/api/v1/boards/cmt_shown/articles/" + article + "/comments", token, null).body())
                .contains("\"content\":\"@다른댓글러 고마워요\"");
    }

    @Test
    void webAddressesInACommentAreLinksAndTheRestStaysText() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "주소 댓글 글", "본문");
        long parent = comment(writer, shown, article, "설명서는 https://example.com/a?b=1&c=2, <b>굵게</b> javascript:alert(1)");
        long reply = replyTo(member("cmt-other"), shown, article, parent, "주소 없는 답");
        replyTo(writer, shown, article, reply, "@다른댓글러 https://example.com/b 보세요");

        assertThat(page(browser(), post(shown, article)))
                .containsPattern("설명서는 <a href=\"https://example.com/a\\?b=1&amp;c=2\"\\s+target=\"_blank\" rel=\"nofollow ugc noopener noreferrer\"")
                .contains(">https://example.com/a?b=1&amp;c=2</a>, &lt;b&gt;굵게&lt;/b&gt; javascript:alert(1)</div>", ">주소 없는 답</div>")
                .containsPattern("text-slate-400\">@다른댓글러</span> <a href=\"https://example.com/b\"[^>]*>https://example.com/b</a> 보세요</div>")
                .doesNotContain("href=\"javascript");
    }

    @Test
    void aProgramsOutputInACommentStandsInABoxAlsoRightAfterTheNickname() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "로그 댓글 글", "본문");
        var output = "NAME   STATE   READ\ntank   ONLINE     0\n<b>x</b>   https://example.com/a   0";
        long parent = comment(writer, shown, article, "이렇게 나옵니다.\n\n" + output + "\n\n괜찮은 건가요?");
        long reply = replyTo(member("cmt-other"), shown, article, parent, "두 칸  띄운 답");
        replyTo(writer, shown, article, reply, "@다른댓글러 " + output);

        var box = "\">NAME   STATE   READ\ntank   ONLINE     0\n&lt;b&gt;x&lt;/b&gt;   <a href=\"https://example.com/a\"";
        assertThat(page(browser(), post(shown, article))).contains(
                ">이렇게 나옵니다.<pre class=\"text-columns" + box, "</a>   0</pre>괜찮은 건가요?</div>", ">두 칸  띄운 답</div>",
                "@다른댓글러</span><pre class=\"text-columns is-last" + box, "</a>   0</pre></div>");
    }

    @Test
    void aRefusedReplyComesBackOpenUnderItsCommentWithWhatWasTyped() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "거절된 답글 글", "본문");
        long parent = comment(writer, shown, article, "답글을 받을 댓글");
        long last = comment(writer, shown, article, "다음 댓글");
        var refused = send(writer, shown, article, "/comments",
                Map.of("content", "너무긴답글" + "가".repeat(3_000), "parentId", String.valueOf(parent)));
        assertThat(page(writer, location(refused).replaceFirst("#.*$", ""))).contains("class=\"comment-error")
                .satisfies(inOrder("id=\"comment-" + parent + "\"", "id=\"reply-form-" + parent + "\"",
                        "name=\"parentId\" value=\"" + parent + "\"", ">너무긴답글가", "id=\"comment-" + last + "\"",
                        "<template id=\"reply-form\""));
    }

    @Test
    void aCommentTakesOnlyAsManyRepliesAsTheSiteAllowsThenAsksForANewComment() throws Exception {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '2' WHERE setting_key = ?", com.javaboard.service.board.comment.CommentReplyLimit.KEY);
        settingCache.onSaved(new com.javaboard.service.settings.SiteSettingChangedEvent(com.javaboard.service.board.comment.CommentReplyLimit.KEY));
        try {
            var writer = member("cmt-writer");
            var other = member("cmt-other");
            long article = write(writer, shown, "답글 제한 글", "본문");
            long parent = comment(writer, shown, article, "답글 받을 댓글");
            long first = replyTo(other, shown, article, parent, "첫 답글");
            assertThat(page(other, post(shown, article))).as("room for one more")
                    .contains("data-toggle=\"reply-form-" + parent + "\"");
            replyTo(writer, shown, article, first, "둘째 답글(답글에 단 답글도 같은 댓글로 셈)");

            var full = page(other, post(shown, article));
            assertThat(full).doesNotContain("data-toggle=\"reply-form-" + parent + "\"", "data-toggle=\"reply-form-" + first + "\"")
                    .satisfies(inOrder("comment-" + parent, "첫 답글", "둘째 답글")).doesNotContain("답글이 가득 찼습니다");
            var refused = send(other, shown, article, "/comments", Map.of("content", "셋째 답글", "parentId", String.valueOf(parent)));
            assertThat(page(other, location(refused).replaceFirst("#.*$", ""))).contains("이 댓글에는 답글이 가득 찼습니다(최대 2개). 새 댓글로 써 주세요.");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE parent_id = ?", Integer.class, parent))
                    .isEqualTo(2);

            var token = appToken("cmt-other", PASSWORD);
            var app = appCall("POST", "/api/v1/boards/cmt_shown/articles/" + article + "/comments", token,
                    "{\"content\":\"앱 답글\",\"parentId\":" + parent + "}");
            assertThat(app.statusCode()).as("the app is held to the same limit").isEqualTo(409);
            assertThat(appCall("GET", "/api/v1/boards/cmt_shown/articles/" + article + "/comments", token, null).body())
                    .contains("첫 답글").doesNotContain("\"canReply\"");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '30' WHERE setting_key = ?", com.javaboard.service.board.comment.CommentReplyLimit.KEY);
            settingCache.onSaved(new com.javaboard.service.settings.SiteSettingChangedEvent(com.javaboard.service.board.comment.CommentReplyLimit.KEY));
        }
    }

    @Test
    void theHomePageKeepsItsNewestPostsUntilTheBoardChanges() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "홈캐시 확인 글", "본문");
        assertThat(page(writer, "/")).contains("홈캐시 확인 글");
        // A change the application does not make (straight in the database) waits for the kept copy to go.
        jdbcTemplate.update("UPDATE articles SET title = '홈캐시 바뀐 제목' WHERE id = ?", article);
        assertThat(page(writer, "/")).contains("홈캐시 확인 글").doesNotContain("홈캐시 바뀐 제목");
        // A comment leaves the home page's copy alone (design review 03 B1); a new post on the board clears it.
        comment(writer, shown, article, "캐시 두는 댓글");
        assertThat(page(writer, "/")).contains("홈캐시 확인 글").doesNotContain("홈캐시 바뀐 제목");
        write(writer, shown, "홈캐시 새 글", "본문");
        assertThat(page(writer, "/")).contains("홈캐시 바뀐 제목", "홈캐시 새 글").doesNotContain("홈캐시 확인 글");
    }

    @Test
    void commentsComeInPagesWithTheirRepliesAndALinkOpensThePageOfItsComment() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "댓글 많은 글", "본문");
        var ids = new java.util.ArrayList<Long>();
        for (int i = 1; i <= 7; i++) {
            ids.add(comment(writer, shown, article, "페이지댓글" + i + "끝"));
        }
        long reply = replyTo(writer, shown, article, ids.getFirst(), "첫 댓글의 답글");
        // A new comment goes to the page that holds it.
        assertThat(location(send(writer, shown, article, "/comments", Map.of("content", "페이지댓글8끝"))))
                .contains("?c=");
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = '5' WHERE setting_key = 'comment.page_size'"))
                .isEqualTo(1);
        try {
            var first = page(writer, post(shown, article));
            assertThat(first).satisfies(inOrder("페이지댓글1끝", "첫 댓글의 답글", "페이지댓글5끝"))
                    .doesNotContain("페이지댓글6끝").contains("comment-count\">9<", "class=\"comment-pages",
                            "?cpage=2#comments");
            var second = page(writer, post(shown, article) + "?cpage=2");
            assertThat(second).contains("페이지댓글6끝", "페이지댓글8끝", "comment-count\">9<")
                    .doesNotContain("페이지댓글1끝", "첫 댓글의 답글");
            // A link to a comment (notifications, my comments) opens its page; a reply is on its comment's page.
            assertThat(page(writer, post(shown, article) + "?c=" + ids.get(6))).contains("페이지댓글7끝");
            assertThat(page(writer, post(shown, article) + "?c=" + reply)).contains("첫 댓글의 답글");
            // The list it came from is kept on the comment page links.
            assertThat(page(writer, post(shown, article) + "?page=3")).contains("?page=3&amp;cpage=2#comments");

            // Site setting comment.order: latest comments first; replies stay under their comment, oldest first.
            assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = 'newest' WHERE setting_key = 'comment.order'"))
                    .isEqualTo(1);
            assertThat(page(writer, post(shown, article))).satisfies(inOrder("페이지댓글8끝", "페이지댓글7끝", "페이지댓글4끝"))
                    .doesNotContain("페이지댓글3끝", "첫 댓글의 답글");
            assertThat(page(writer, post(shown, article) + "?c=" + reply))
                    .satisfies(inOrder("페이지댓글3끝", "페이지댓글1끝", "첫 댓글의 답글"));
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '50' WHERE setting_key = 'comment.page_size'");
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'oldest' WHERE setting_key = 'comment.order'");
        }
        assertThat(page(writer, post(shown, article))).contains("페이지댓글8끝").doesNotContain("class=\"comment-pages");
    }

    @Test
    void membersCommentReplyAndEditTheirOwnComments() throws Exception {
        var writer = member("cmt-writer");
        var other = member("cmt-other");
        long article = write(writer, shown, "댓글 받을 글", "본문");
        var visitorPage = page(browser(), post(shown, article));
        assertThat(visitorPage).contains("id=\"comments\"", "class=\"comment-sign-in")
                .doesNotContain("id=\"comment-form\"", "아직 댓글이 없습니다.");

        long first = comment(writer, shown, article, "<b>첫</b> 댓글\n둘째 줄");
        var audit = lastAudit("COMMENT_CREATE");
        assertThat(audit).containsEntry("target_type", "COMMENT").containsEntry("target_id", String.valueOf(first))
                .containsEntry("board_id", shown.getId());
        assertThat(audit.get("detail").toString()).contains("username=cmt-writer", "board=cmt_shown", "article=" + article)
                .doesNotContain("첫");
        long reply = replyTo(other, shown, article, first, "답글 하나");
        long nested = replyTo(writer, shown, article, reply, "답글에 단 답글");
        long second = comment(other, shown, article, "둘째 댓글");
        assertThat(lastAudit("COMMENT_CREATE").get("detail").toString()).doesNotContain("parent=");
        // Two levels only: a reply to a reply joins the same comment.
        assertThat(jdbcTemplate.queryForObject("SELECT parent_id FROM article_comments WHERE id = ?", Long.class, nested))
                .isEqualTo(first);

        var view = page(writer, post(shown, article));
        assertThat(view).satisfies(inOrder("&lt;b&gt;첫&lt;/b&gt; 댓글\n둘째 줄", "답글 하나", "답글에 단 답글", "둘째 댓글"))
                .contains("댓글 <span class=\"comment-count\">4</span>", "id=\"comment-form\"")
                .doesNotContain("<b>첫</b>");
        assertThat(view.split(" comment-reply\"", -1)).as("two replies, indented").hasSize(3);
        assertThat(view).contains("data-toggle=\"edit-form-" + first + "\"").doesNotContain("data-toggle=\"edit-form-" + second + "\"");
        assertThat(page(writer, "/boards/cmt_shown")).contains("class=\"comment-mark", "<i>[</i>4<i>]</i>");

        // Only the author edits a comment.
        var refused = send(other, shown, article, "/comments/" + first + "/edit", Map.of("content", "남의 댓글 고침"));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("직접 쓴 댓글만 수정할 수 있습니다.");
        assertThat(location(send(writer, shown, article, "/comments/" + first + "/edit", Map.of("content", "고친 댓글"))))
                .endsWith("?c=" + first);
        assertThat(page(other, post(shown, article))).contains("고친 댓글");
        assertThat(lastAudit("COMMENT_UPDATE")).containsEntry("target_id", String.valueOf(first));

        // An empty comment goes back to the form with the reason; nothing is saved.
        var empty = send(writer, shown, article, "/comments", Map.of("content", "   "));
        assertThat(location(empty)).endsWith(post(shown, article) + "#comment-form");
        assertThat(page(writer, post(shown, article))).contains("id=\"comment-form-content-error\" role=\"alert\"",
                "aria-describedby=\"comment-form-content-error\"").containsOnlyOnce(">댓글 내용을 입력하세요.</p>");
        assertThat(page(writer, post(shown, article))).as("shown once").doesNotContain("comment-error");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?", Integer.class, article))
                .isEqualTo(4);
    }

    @Test
    void aRefusedReplyOrEditSaysWhyUnderItsOwnBoxOrAboveTheCommentsWithoutOne() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "거절 이유 글", "본문");
        long first = comment(writer, shown, article, "처음 댓글");
        var long2001 = "가".repeat(2_001);

        var reply = send(writer, shown, article, "/comments", Map.of("content", long2001, "parentId", String.valueOf(first)));
        assertThat(page(writer, location(reply))).contains("id=\"reply-form-" + first + "-content-error\"")
                .doesNotContain("id=\"comment-form-content-error\"", "id=\"edit-form-" + first + "-content-error\"")
                .containsOnlyOnce("class=\"comment-error");
        var edit = send(writer, shown, article, "/comments/" + first + "/edit", Map.of("content", long2001));
        assertThat(page(writer, location(edit))).contains("id=\"edit-form-" + first + "-content-error\"")
                .containsOnlyOnce("class=\"comment-error");

        // The comment being answered is not on the page: there is no reply form to say it at.
        var unplaced = send(writer, shown, article, "/comments", Map.of("content", long2001, "parentId", "999999999"));
        assertThat(page(writer, location(unplaced))).containsOnlyOnce("class=\"comment-error border-b")
                .doesNotContain("-content-error\"");
    }

    @Test
    void aDeletedCommentWithRepliesShowsAsDeletedAndGoesWithItsLastReply() throws Exception {
        var writer = member("cmt-writer");
        var other = member("cmt-other");
        long article = write(writer, shown, "삭제 표시 글", "본문");
        long parent = comment(writer, shown, article, "지워질 댓글");
        long reply = replyTo(other, shown, article, parent, "남는 답글");
        long alone = comment(writer, shown, article, "답글 없는 댓글");

        assertThat(location(send(writer, shown, article, "/comments/" + alone + "/delete", Map.of()))).endsWith("#comments");
        assertThat(rows(alone)).as("no replies: removed").isZero();

        send(writer, shown, article, "/comments/" + parent + "/delete", Map.of());
        assertThat(lastAudit("COMMENT_DELETE").get("detail").toString()).contains("kept=replies").doesNotContain("moderated");
        assertThat(jdbcTemplate.queryForMap("SELECT is_deleted, content FROM article_comments WHERE id = ?", parent))
                .containsEntry("is_deleted", true).containsEntry("content", "");
        var view = page(browser(), post(shown, article));
        assertThat(view).satisfies(inOrder("삭제된 댓글입니다.", "남는 답글")).doesNotContain("지워질 댓글")
                .contains("댓글 <span class=\"comment-count\">1</span>");
        // A deleted comment takes no replies and cannot be deleted again.
        var refused = send(writer, shown, article, "/comments", Map.of("content", "늦은 답글", "parentId", String.valueOf(parent)));
        assertThat(location(refused)).endsWith("?c=" + parent);
        // The refusal shows on the page the redirect opens (the comment's page, ?c=).
        assertThat(page(writer, post(shown, article) + "?c=" + parent)).contains("삭제된 댓글에는 답글을 달 수 없습니다.");
        assertThat(send(writer, shown, article, "/comments/" + parent + "/delete", Map.of()).statusCode()).isEqualTo(404);

        send(other, shown, article, "/comments/" + reply + "/delete", Map.of());
        assertThat(rows(reply)).isZero();
        assertThat(rows(parent)).as("the deleted comment goes with its last reply").isZero();
        assertThat(page(browser(), post(shown, article))).contains("class=\"comment-sign-in").doesNotContain("삭제된 댓글입니다.");
    }

    @Test
    void deletingACommentComesBackToItsPage() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "여러 쪽 댓글 지우기", "본문");
        var path = post(shown, article);
        var ids = new java.util.ArrayList<Long>();
        for (int i = 1; i <= 7; i++) {
            ids.add(comment(writer, shown, article, "지우기 전 댓글 " + i));
        }
        setting("comment.page_size", "5");
        try {
            var second = path + "?cpage=2";
            assertThat(page(writer, second)).contains("name=\"cpage\" value=\"2\"");
            assertThat(page(writer, path)).doesNotContain("name=\"cpage\"");

            // As a page sends it, and the plain way.
            var inPlace = submitInPlace(writer, second, path + "/comments/" + ids.getLast() + "/delete", Map.of("cpage", "2"));
            assertThat((String) JsonPath.read(inPlace.body(), "$.address")).isEqualTo(second);
            // The only one left on the last page: the page is still asked for, and what is the last one now opens.
            var deleted = send(writer, shown, article, "/comments/" + ids.get(5) + "/delete", Map.of("cpage", "2"));
            assertThat(location(deleted)).endsWith(second + "#comments");
            assertThat(page(writer, second)).contains("지우기 전 댓글 5").doesNotContain("지우기 전 댓글 6", "지우기 전 댓글 7");

            var onFirst = send(writer, shown, article, "/comments/" + ids.getFirst() + "/delete", Map.of());
            assertThat(location(onFirst)).endsWith(path + "#comments");
        } finally {
            setting("comment.page_size", "50");
        }
    }

    @Test
    void aCommentSentInPlaceAnswersWhereItIsOrWhyItWasRefused() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "그 자리에서 보낸 댓글 글", "본문");
        var path = post(shown, article);
        var sent = submitInPlace(writer, path, path + "/comments", Map.of("content", "그 자리에서 보낸 댓글"));
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(200);
        String address = JsonPath.read(sent.body(), "$.address");
        assertThat(address).matches(Pattern.quote(path) + "\\?c=\\d+");
        assertThat(page(writer, address)).contains("그 자리에서 보낸 댓글");

        var refused = submitInPlace(writer, path, path + "/comments", Map.of("content", "가".repeat(2_001)));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat((String) JsonPath.read(refused.body(), "$.error")).contains("2,000자");
        assertThat((Object) JsonPath.read(refused.body(), "$.address")).isNull();
        assertThat(page(writer, path)).as("told where it was sent, not on the page opened next").doesNotContain("comment-error");

        // Who may comment is asked the same way as for a form.
        var forbidden = post(quiet, write(writer, quiet, "그 자리에서도 못 다는 글", "본문"));
        assertThat(submitInPlace(writer, forbidden, forbidden + "/comments", Map.of("content", "몰래 보낸 댓글")).statusCode())
                .isEqualTo(403);
        var visitor = submitInPlace(browser(), "/login", path + "/comments", Map.of("content", "방문자가 보낸 댓글"));
        assertThat(visitor.statusCode()).isNotEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE content IN "
                + "('몰래 보낸 댓글', '방문자가 보낸 댓글')", Integer.class)).isZero();
    }

    @Test
    void aCommentIsChangedAndDeletedInPlaceByItsAuthorOnly() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "그 자리에서 고치고 지우는 글", "본문");
        var path = post(shown, article);
        long comment = comment(writer, shown, article, "그 자리에서 고칠 댓글");
        var edit = path + "/comments/" + comment + "/edit";
        var delete = path + "/comments/" + comment + "/delete";

        var refused = submitInPlace(writer, path, edit, Map.of("content", "가".repeat(2_001)));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat((String) JsonPath.read(refused.body(), "$.error")).contains("2,000자");
        assertThat(page(writer, path)).contains("그 자리에서 고칠 댓글").doesNotContain("comment-error");
        var edited = submitInPlace(writer, path, edit, Map.of("content", "그 자리에서 고친 댓글"));
        assertThat((String) JsonPath.read(edited.body(), "$.address")).isEqualTo(path + "?c=" + comment);
        assertThat(page(writer, path)).contains("그 자리에서 고친 댓글");

        var other = member("cmt-other");
        for (var act : List.of(edit, delete)) {
            assertThat(submitInPlace(other, path, act, Map.of("content", "남이 고친 댓글")).statusCode()).as(act).isEqualTo(403);
            assertThat(submitInPlace(browser(), "/login", act, Map.of("content", "방문자")).statusCode()).as(act).isNotEqualTo(200);
        }
        assertThat(page(other, path)).contains("그 자리에서 고친 댓글");

        var deleted = submitInPlace(writer, path, delete, Map.of());
        assertThat((String) JsonPath.read(deleted.body(), "$.address")).isEqualTo(path);
        assertThat(rows(comment)).isZero();
        var again = submitInPlace(writer, path, delete, Map.of());
        assertThat(again.statusCode()).isEqualTo(404);
        assertThat((String) JsonPath.read(again.body(), "$.error")).as("said beside the button").isNotBlank();
    }

    @Test
    void visitorsAreSentToSignInAndBackToTheCommentBoxWithoutTheScriptsForWriting() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "방문자가 보는 댓글 칸", "본문");
        assertThat(page(browser(), post(shown, article))).contains("id=\"comment-write\"", "data-return-to=\"#comment-write\"",
                "/site-ui/comments-").doesNotContain("/site-ui/unsent-text", "/site-ui/form-errors", "/site-ui/comment-send");
        assertThat(page(writer, post(shown, article))).contains("id=\"comment-write\"", "/site-ui/comments-",
                "/site-ui/unsent-text-", "/site-ui/form-errors-", "/site-ui/comment-send-");
    }

    @Test
    void onAHidingBoardADeletedCommentLeavesNoTraceButItsRepliesStay() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, hidden, "숨김 글", "본문");
        long parent = comment(writer, hidden, article, "숨겨질 댓글");
        replyTo(member("cmt-other"), hidden, article, parent, "다른 회원의 답글");
        send(writer, hidden, article, "/comments/" + parent + "/delete", Map.of());

        var view = page(browser(), post(hidden, article));
        assertThat(view).contains("다른 회원의 답글").doesNotContain("삭제된 댓글입니다.", "숨겨질 댓글", "id=\"comment-" + parent + "\"");
        assertThat(rows(parent)).isOne();
    }

    @Test
    void commentingFollowsTheBoardPermissionsAndManagersRemoveOthersComments() throws Exception {
        var writer = member("cmt-writer");
        long silent = write(writer, quiet, "댓글 못 다는 글", "본문");
        assertThat(page(writer, post(quiet, silent))).contains("이 게시판에 댓글을 쓸 권한이 없습니다.")
                .doesNotContain("id=\"comment-form\"", "class=\"comment-sign-in");
        var refused = send(writer, quiet, silent, "/comments", Map.of("content", "몰래 댓글"));
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("이 게시판에 댓글을 쓸 권한이 없습니다.");
        // Visitors see no form on the post (so the token comes from the sign-in page) and are sent to sign in.
        var visitor = submitForm(browser(), "/login", post(quiet, silent) + "/comments", Map.of("content", "방문자"));
        assertThat(location(visitor)).startsWith("/login");

        long article = write(writer, shown, "관리 글", "본문");
        long comment = comment(writer, shown, article, "관리될 댓글");
        assertThat(page(member("cmt-other"), post(shown, article))).doesNotContain("comment-delete-button", "admin-only-mark");
        assertThat(page(writer, post(shown, article))).as("the writer's own 삭제 has no 관리자 전용 mark")
                .contains("delete-button").doesNotContain("admin-only-mark");
        assertThat(send(member("cmt-other"), shown, article, "/comments/" + comment + "/delete", Map.of()).statusCode())
                .isEqualTo(403);
        // A comment id under another post is not found.
        assertThat(submitForm(writer, post(quiet, silent), post(quiet, silent) + "/comments/" + comment + "/delete", Map.of())
                .statusCode()).isEqualTo(404);

        var manager = member("cmt-manager");
        assertThat(page(manager, post(shown, article))).contains("comment-delete-button", "class=\"admin-only-mark", "title=\"관리자 전용\"");
        send(manager, shown, article, "/comments/" + comment + "/delete", Map.of());
        assertThat(rows(comment)).isZero();
        assertThat(lastAudit("COMMENT_DELETE").get("detail").toString()).contains("username=cmt-manager", "moderated=true");
    }

    @Test
    void postsWithOtherMembersCommentsStayUnlessAManagerDeletesThem() throws Exception {
        var writer = member("cmt-writer");
        long withOthers = write(writer, shown, "남의 댓글 달린 글", "본문");
        long othersComment = comment(member("cmt-other"), shown, withOthers, "남의 댓글");
        var refused = submitForm(writer, post(shown, withOthers), post(shown, withOthers) + "/delete", Map.of());
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("다른 회원의 댓글이 달린 글은 삭제할 수 없습니다.");

        long ownOnly = write(writer, shown, "내 댓글만 달린 글", "본문");
        long ownComment = comment(writer, shown, ownOnly, "내 댓글");
        replyTo(writer, shown, ownOnly, ownComment, "내 답글");
        assertThat(location(submitForm(writer, post(shown, ownOnly), post(shown, ownOnly) + "/delete", Map.of())))
                .isEqualTo("/boards/cmt_shown?deleted");
        assertThat(rows(ownComment)).isZero();

        var manager = member("cmt-manager");
        assertThat(location(submitForm(manager, post(shown, withOthers), post(shown, withOthers) + "/delete", Map.of())))
                .isEqualTo("/boards/cmt_shown?deleted");
        assertThat(rows(othersComment)).isZero();
    }

    @Test
    void commentsOfAPurgedMemberKeepTheirNickname() throws Exception {
        long article = write(member("cmt-writer"), shown, "떠난 댓글러 글", "본문");
        long comment = comment(member("cmt-leaver"), shown, article, "떠나도 남는 댓글");
        assertThat(page(browser(), post(shown, article))).contains("떠날댓글러");
        var leaver = userRepository.findByUsername("cmt-leaver").orElseThrow();
        leaver.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaver);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaver.getId(), "cmt-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT author_id FROM article_comments WHERE id = ?", Long.class, comment))
                .isEqualTo(leaver.getId());
        assertThat(page(member("cmt-other"), post(shown, article))).contains("떠나도 남는 댓글", "떠날댓글러", "data-member-gone=\"true\"");
    }

    @Test
    void thePostsOwnAuthorIsMarkedOnTheirCommentsAndRepliesOnly() throws Exception {
        var writer = member("cmt-writer");
        var other = member("cmt-other");
        long article = write(writer, shown, "글쓴이 표시 글", "본문");
        long others = comment(other, shown, article, "다른 회원 댓글");
        long reply = replyTo(writer, shown, article, others, "글쓴이 답글");
        long own = comment(writer, shown, article, "글쓴이 댓글");
        for (var viewer : new HttpClient[]{browser(), other, writer}) {
            var page = page(viewer, post(shown, article));
            assertThat(page.split("class=\"writer-mark", -1)).as("a mark on each of the author's two").hasSize(3);
            assertThat(page).satisfies(inOrder("id=\"comment-" + others + "\"", "id=\"comment-" + reply + "\"", "aria-label=\"글쓴이\"",
                    "글쓴이 답글", "id=\"comment-" + own + "\"", "aria-label=\"글쓴이\"", "글쓴이 댓글"));
        }

        var comments = appCall("GET", "/api/v1/boards/cmt_shown/articles/" + article + "/comments",
                appToken("cmt-other", PASSWORD), null).body();
        assertThat(JsonPath.<java.util.List<Integer>>read(comments, "$.items[?(@.byWriter == true)].id"))
                .containsExactly((int) reply, (int) own);
    }

    /** Invisible characters only (full-width or no-break space, zero-width space, Hangul filler) are an empty comment. */
    @Test
    void aCommentOfInvisibleCharactersOnlyIsEmpty() throws Exception {
        var writer = member("cmt-writer");
        long article = write(writer, shown, "빈 댓글 글", "본문");
        var refused = send(writer, shown, article, "/comments", Map.of("content", "\u3000\u00A0\u200B\u3164 \n"));
        assertThat(location(refused)).endsWith("#comment-form");
        assertThat(page(writer, post(shown, article))).contains("댓글 내용을 입력하세요.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?",
                Integer.class, article)).isZero();
    }
}
