package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.util.List;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The public boards: reading as the board's permissions allow, writing, replies threaded under their parent, notices,
 * views counted once per session, search and paging, the home page's recent posts, and what is left of a post when its
 * author is purged.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BoardArticleTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board free;
    private Board paging;

    @BeforeAll
    void seed() {
        members(Map.of("art-writer", "글쓴이", "art-other", "다른회원", "art-manager", "게시판지기", "art-leaver", "떠날회원"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("art-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("art-top", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));

        var group = openGroup("art_group", "글 그룹");
        free = board(group, "art_free", "글 자유", true);
        paging = board(group, "art_paging", "글 페이지", true);
        var secret = board(group, "art_secret", "글 비밀", true);
        allow("BOARD", secret.getId(), AclPermission.LIST, AclSubjectType.USER, userId("art-manager"));
        allow("BOARD", secret.getId(), AclPermission.READ, AclSubjectType.USER, userId("art-manager"));
        board(group, "art_closed", "글 닫힘", false);
        // The free board has rules of its own: the same as the group's, and only art-manager manages it.
        grantDefaults("BOARD", free.getId());
        allow("BOARD", free.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("art-manager"));
    }

    @Test
    void aTitleWithMarkupIsShownAsTextEverywhereItAppears() throws Exception {
        var writer = member("art-writer");
        var attack = "\"><img src=x onerror=alert(1)><script>alert(1)</script>";
        long id = write(writer, free, attack, "제목 공격 본문");
        var escaped = "&lt;img src=x onerror=alert(1)&gt;&lt;script&gt;alert(1)&lt;/script&gt;";
        var visitor = browser();
        var pages = Map.of(
                "list", page(visitor, "/boards/art_free"),
                "view", page(visitor, "/boards/art_free/" + id),
                "home", page(visitor, "/"),
                "edit form", page(writer, "/boards/art_free/" + id + "/edit"),
                "search", page(visitor, "/boards/art_free?field=TITLE&q=" + java.net.URLEncoder.encode(attack,
                        java.nio.charset.StandardCharsets.UTF_8)));
        pages.forEach((name, html) -> assertThat(html).as(name).contains(escaped)
                .doesNotContain("<img src=x", "<script>alert(1)", "\"><img"));
        assertThat(pages.get("view")).contains("<title>&quot;&gt;" + escaped);
        assertThat(pages.get("edit form")).contains("value=\"&quot;&gt;" + escaped + "\"");
        assertThat(jdbcTemplate.queryForObject("SELECT title FROM articles WHERE id = ?", String.class, id))
                .as("stored as typed, escaped only when shown").isEqualTo(attack);
    }

    @Test
    void controlCharactersAreRefusedWithAMessageInsteadOfReachingTheDatabase() throws Exception {
        var writer = member("art-writer");
        var path = "/boards/art_free/write";
        long before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles", Long.class);
        // NUL cannot be stored in PostgreSQL text; a line break would break the one-line title.
        var nul = submitForm(writer, path, path, fields("제목\u0000끝", "내용\u0000끝", false));
        assertThat(nul.statusCode()).isEqualTo(200);
        assertThat(nul.body()).contains("제목에 줄바꿈이나 제어 문자는 넣을 수 없습니다.",
                "내용에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.");
        var brokenTitle = submitForm(writer, path, path, fields("둘째\n줄 제목", "내용\u001b[31m", false));
        assertThat(brokenTitle.body()).contains("제목에 줄바꿈이나 제어 문자는 넣을 수 없습니다.",
                "내용에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles", Long.class)).isEqualTo(before);

        long id = write(writer, free, "본문의 줄바꿈과 탭", "줄바꿈\r\n과\t탭은 본문에 그대로");
        assertThat(id).isPositive();
        assertThat(jdbcTemplate.queryForObject("SELECT content FROM articles WHERE id = ?", String.class, id)).isEqualTo("줄바꿈\r\n과\t탭은 본문에 그대로");
    }

    @Test
    void writingWithoutTheFormsCsrfTokenIsRefused() throws Exception {
        var writer = member("art-writer");
        long id = write(writer, free, "위조 대상", "본문");
        long before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles", Long.class);
        // A page on another site can make the member's browser post these forms, but cannot read the token.
        for (var action : java.util.List.of("/boards/art_free/write", "/boards/art_free/" + id + "/edit",
                "/boards/art_free/" + id + "/reply", "/boards/art_free/" + id + "/delete",
                "/boards/art_free/" + id + "/comments")) {
            assertThat(postForm(writer, action, Map.of("title", "위조", "content", "위조")).statusCode())
                    .as(action).isEqualTo(403);
        }
        var forged = postForm(writer, "/boards/art_free/write", Map.of("title", "위조", "content", "위조", "_csrf", "guess"));
        assertThat(forged.statusCode()).isEqualTo(403);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles", Long.class)).isEqualTo(before);
        assertThat(jdbcTemplate.queryForObject("SELECT title FROM articles WHERE id = ?", String.class, id)).isEqualTo("위조 대상");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE article_id = ?", Integer.class, id))
                .isZero();
    }

    /** A form sent after its session ran out goes to the login page (the page's script keeps the post), never posted. */
    @Test
    void aFormSentAfterTheSessionRanOutGoesToTheLoginPage() throws Exception {
        long before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles", Long.class);
        var expired = postForm(browser(), "/boards/art_free/write", Map.of("title", "만료", "content", "본문", "_csrf", "old"));
        assertThat(location(expired)).isEqualTo("/login?expired");
        assertThat(page(browser(), "/login?expired")).contains("로그인이 만료되었습니다. 다시 로그인하세요.");
        assertThat(lastAudit("ACCESS_DENIED")).containsEntry("DETAIL", "CSRF_REJECTED");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles", Long.class)).isEqualTo(before);
        var json = send(request("/boards/art_free/write").header("Content-Type", "application/x-www-form-urlencoded")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString("title=x")));
        assertThat(json.statusCode()).isEqualTo(403);
    }

    @Test
    void otherMembersCanMessageAPostsAuthorFromTheMemberMenu() throws Exception {
        long id = write(member("art-writer"), free, "쪽지 링크", "본문");
        var path = "/boards/art_free/" + id;
        var key = jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = ?", String.class, "art-writer");
        assertThat(page(member("art-other"), path)).contains("member-name",
                "data-member-message=\"/members/" + key + "/message\"", "data-member-posts=\"/members/" + key + "/posts?board=art_free\"");
        assertThat(page(member("art-writer"), path)).as("not to themselves").doesNotContain("data-member-message")
                .contains("data-member-posts");
        assertThat(page(browser(), path)).as("visitors get no menu at all, the name is plain text")
                .contains("쪽지 링크").doesNotContain("member-name", "data-member-message", "data-member-posts");
        assertThat(page(browser(), "/boards/art_free")).as("in the list the name does nothing (common.js)")
                .contains("member-plain").doesNotContain("data-member-posts");
        assertThat(page(member("art-other"), "/boards/art_free")).doesNotContain("member-plain");
        assertThat(page(member("art-other"), path)).as("a long nickname is cut with … and named in full by its tooltip")
                .contains("member-nick inline-block max-w-[12rem] truncate");
        var list = page(browser(), "/boards/art_free");
        assertThat(list.substring(list.indexOf("<main"), list.indexOf("id=\"board-title\"")))
                .as("no board group name over the title (an administrator's view)").doesNotContain("글 그룹");
        var admin = browser();
        login(admin, "art-admin", PASSWORD);
        assertThat(page(admin, path)).as("administrator accounts send messages too")
                .contains("data-member-message=\"/members/" + key + "/message\"", "data-member-posts")
                .as("but report nothing (reports are members' and visitors')").doesNotContain("class=\"report-link");
        var top = browser();
        login(top, "art-top", PASSWORD);
        assertThat(page(top, path)).as("the top administrator has no messages").doesNotContain("data-member-message")
                .contains("data-member-posts");
    }

    /** User decision 2026-12-30: visitors see 글쓰기 where every member may write; elsewhere it would lead to a refusal. */
    @Test
    void aVisitorIsNotSentToSignInWhereMembersMayNotWrite() throws Exception {
        var readOnly = board(free.getGroup(), "art_readonly", "글 읽기만", true);
        for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
            allow("BOARD", readOnly.getId(), permission, AclSubjectType.LEVEL, "1");
        }
        allow("BOARD", readOnly.getId(), AclPermission.WRITE, AclSubjectType.LEVEL, "3");
        assertThat(page(browser(), "/boards/art_readonly")).contains("글 읽기만").doesNotContain("write-link", "aria-label=\"글쓰기\"");
    }

    @Test
    void membersWriteEditAndDeleteTheirOwnPosts() throws Exception {
        var visitor = browser();
        assertThat(page(visitor, "/boards/art_free")).contains("글 자유", "글 그룹").as("writing leads to signing in and back to the form")
                .contains("href=\"/login?next=/boards/art_free/write\" rel=\"nofollow\" class=\"write-link")
                .doesNotContain("data-write-link");
        assertThat(location(get(visitor, "/boards/art_free/write"))).startsWith("/login");

        var writer = member("art-writer");
        assertThat(page(writer, "/boards/art_free")).contains("class=\"write-link");
        var empty = submitForm(writer, "/boards/art_free/write", "/boards/art_free/write", fields(" ", "", false));
        assertThat(empty.statusCode()).isEqualTo(200);
        assertThat(empty.body()).contains("제목을 입력하세요.", "내용을 입력하세요.");

        long id = write(writer, free, "  첫 글  ", "<script>alert(1)</script>\n둘째 줄");
        var view = page(visitor, "/boards/art_free/" + id);
        assertThat(view).contains("첫 글", "글쓴이", "&lt;script&gt;alert(1)&lt;/script&gt;\n둘째 줄")
                .doesNotContain("<script>alert(1)").doesNotContain("class=\"edit-link");
        var audit = lastAudit("ARTICLE_CREATE");
        assertThat(audit).containsEntry("target_id", String.valueOf(id)).containsEntry("target_type", "ARTICLE")
                .containsEntry("board_id", free.getId());
        assertThat(audit.get("detail").toString()).contains("username=art-writer", "board=art_free");

        var other = member("art-other");
        assertThat(page(other, "/boards/art_free/" + id)).doesNotContain("class=\"edit-link", "class=\"delete-button");
        var refused = get(other, "/boards/art_free/" + id + "/edit");
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("직접 쓴 글만 수정할 수 있습니다.");

        assertThat(page(writer, "/boards/art_free/" + id)).contains("class=\"edit-link", "class=\"delete-button")
                .as("삭제 is the first of the buttons on the right")
                .satisfies(inOrder("class=\"list-button", "class=\"delete-button", "class=\"reply-link", "class=\"edit-link", "class=\"list-button"))
                .as("글쓰기 is on the list only (user decision 2026-12-29)")
                .doesNotContain("href=\"/boards/art_free/write\"");
        var edit = "/boards/art_free/" + id + "/edit";
        assertThat(page(writer, edit)).contains("value=\"첫 글\"", "글 수정");
        assertThat(location(submitForm(writer, edit, edit, fields("고친 글", "고친 내용", false)))).endsWith("/" + id);
        assertThat(page(visitor, "/boards/art_free/" + id)).contains("고친 글", "고친 내용");
        assertThat(lastAudit("ARTICLE_UPDATE")).containsEntry("target_id", String.valueOf(id));

        var deleted = submitForm(writer, "/boards/art_free/" + id, "/boards/art_free/" + id + "/delete", Map.of());
        assertThat(location(deleted)).isEqualTo("/boards/art_free?deleted");
        assertThat(get(visitor, "/boards/art_free/" + id).statusCode()).isEqualTo(404);
        assertThat(lastAudit("ARTICLE_DELETE").get("detail").toString()).doesNotContain("moderated");
    }

    @Test
    void repliesSitUnderTheirParentAndKeepItFromBeingDeleted() throws Exception {
        var writer = member("art-writer");
        var other = member("art-other");
        long first = write(writer, free, "스레드 원글", "원글");
        write(writer, free, "나중 글", "나중");
        assertThat(page(other, "/boards/art_free/" + first + "/reply")).contains("value=\"Re: 스레드 원글\"");
        long reply = reply(other, free, first, "첫 답글");
        long nested = reply(writer, free, reply, "답글의 답글");
        long secondReply = reply(other, free, first, "둘째 답글");
        assertThat(lastAudit("ARTICLE_REPLY").get("detail").toString()).contains("parent=" + first);

        assertThat(page(other, "/boards/art_free")).satisfies(inOrder("나중 글", "스레드 원글", "첫 답글", "답글의 답글", "둘째 답글"));
        assertThat(jdbcTemplate.queryForList("SELECT reply_path FROM articles WHERE thread_no = ? ORDER BY reply_path",
                String.class, -first)).containsExactly("", "00", "0000", "01");
        assertThat(page(other, "/boards/art_free/" + nested)).contains("답글의 답글");

        var refused = submitForm(writer, "/boards/art_free/" + first, "/boards/art_free/" + first + "/delete", Map.of());
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("답글이 달린 글은 삭제할 수 없습니다.");
        var stays = submitInPlace(writer, "/boards/art_free/" + first, "/boards/art_free/" + first + "/delete", Map.of());
        assertThat(stays.statusCode()).as("the page's script asks for the reason only").isEqualTo(409);
        assertThat(stays.body()).contains("\"error\":\"답글이 달린 글은 삭제할 수 없습니다.\"").doesNotContain("<html");
        assertThat(location(submitForm(other, "/boards/art_free/" + secondReply,
                "/boards/art_free/" + secondReply + "/delete", Map.of()))).isEqualTo("/boards/art_free?deleted");
        var gone = submitInPlace(writer, "/boards/art_free/" + nested, "/boards/art_free/" + nested + "/delete", Map.of());
        assertThat(gone.statusCode()).isEqualTo(200);
        assertThat(gone.body()).contains("\"message\":\"글을 삭제했습니다.\"");
        assertThat(get(other, "/boards/art_free/" + nested).statusCode()).isEqualTo(404);
    }

    @Test
    void boardManagersPostNoticesAndRemoveOthersPosts() throws Exception {
        var manager = member("art-manager");
        var writer = member("art-writer");
        assertThat(page(manager, "/boards/art_free/write")).contains("name=\"notice\"");
        assertThat(page(writer, "/boards/art_free/write")).doesNotContain("name=\"notice\"");

        long notice = write(manager, free, "필독 공지", "공지 내용", true);
        long ignored = write(writer, free, "공지인 척", "회원 글", true);
        assertThat(jdbcTemplate.queryForObject("SELECT is_notice FROM articles WHERE id = ?", Boolean.class, ignored)).isFalse();
        var list = page(writer, "/boards/art_free");
        assertThat(list).satisfies(inOrder("notice-row", "필독 공지", "공지인 척"));
        assertThat(list).as("and in its own place").satisfies(inOrder("id=\"notice-" + notice, "필독 공지", "공지인 척", "id=\"post-" + notice, "필독 공지"));

        var view = "/boards/art_free/" + ignored;
        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('HOUR', -1, created_at), "
                + "updated_at = DATEADD('HOUR', -1, created_at) WHERE id = ?", ignored);
        assertThat(page(manager, view)).contains("class=\"delete-button", "공지로")
                .as("on somebody else's post 삭제 too is on the managers' line, under the buttons everyone knows")
                .satisfies(inOrder("class=\"list-button", "class=\"post-admin", "class=\"admin-only-mark", "class=\"delete-button", "class=\"notice-button"));
        assertThat(location(submitForm(manager, view, view + "/notice", Map.of("notice", "true")))).isEqualTo(view);
        assertThat(jdbcTemplate.queryForObject("SELECT updated_at = created_at FROM articles WHERE id = ?", Boolean.class, ignored))
                .as("a notice is not an edit").isTrue();
        assertThat(page(writer, view)).doesNotContain("<dt>수정");
        jdbcTemplate.update("UPDATE articles SET updated_at = DATEADD('MINUTE', 10, created_at) WHERE id = ?", ignored);
        assertThat(page(writer, view)).as("an edit shows for a while, with its day")
                .containsPattern("<div class=\"flex gap-1 text-mark\"><dt>수정<span class=\"sm:hidden\">됨</span></dt><dd class=\"max-sm:hidden\">\\d{4}-\\d{2}-\\d{2}( \\d{2}:\\d{2})?</dd>")
                .containsPattern("작성일</dt><dd>(<span class=\"this-year\">\\d{4}-</span>|\\d{4}-)\\d{2}-\\d{2}( \\d{2}:\\d{2})?</dd>");
        jdbcTemplate.update("UPDATE articles SET created_at = DATE_TRUNC('MINUTE', created_at), "
                + "updated_at = DATEADD('SECOND', 40, DATE_TRUNC('MINUTE', created_at)) WHERE id = ?", ignored);
        assertThat(page(writer, view)).as("within the minute it was written: not on a phone")
                .contains("<div class=\"flex gap-1 text-mark max-sm:hidden\"><dt>수정");
        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('DAY', -40, created_at), "
                + "updated_at = DATEADD('DAY', -40, updated_at) WHERE id = ?", ignored);
        assertThat(page(writer, view)).as("not after board.edited_mark_days (3)").doesNotContain("<dt>수정")
                .as("only the day, as in the list").containsPattern("작성일</dt><dd>(<span class=\"this-year\">\\d{4}-</span>|\\d{4}-)\\d{2}-\\d{2}</dd>");
        assertThat(lastAudit("ARTICLE_NOTICE").get("detail").toString()).contains("notice=true");
        assertThat(location(submitForm(manager, view, view + "/notice", Map.of("notice", "false")))).isEqualTo(view);

        assertThat(location(submitForm(manager, view, view + "/delete", Map.of()))).isEqualTo("/boards/art_free?deleted");
        var audit = lastAudit("ARTICLE_DELETE");
        assertThat(audit).containsEntry("target_id", String.valueOf(ignored));
        assertThat(audit.get("detail").toString()).contains("username=art-manager", "moderated=true");

        assertThat(get(writer, "/boards/art_free/" + notice + "/notice").statusCode()).isNotEqualTo(200);
        var refused = submitForm(writer, "/boards/art_free/" + notice, "/boards/art_free/" + notice + "/notice", Map.of("notice", "false"));
        assertThat(refused.statusCode()).isEqualTo(403);
    }

    @Test
    void viewsCountOnceADayPerReaderWithoutASessionAndNeverForRobotsOrTheAuthor() throws Exception {
        long id = write(member("art-writer"), free, "조회 글", "조회");
        var reader = browser();
        var first = get(reader, "/boards/art_free/" + id);
        assertThat(first.headers().allValues(HttpHeaders.SET_COOKIE)).as("reading needs no session")
                .noneMatch(cookie -> cookie.startsWith("SESSION="));
        page(reader, "/boards/art_free/" + id);
        page(browser(), "/boards/art_free/" + id);
        assertThat(jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, id))
                .as("the same address and browser count once").isEqualTo(1);
        pageAsVisitor("Mozilla/5.0 (compatible; Googlebot/2.1)", "/boards/art_free/" + id);
        assertThat(pageAsVisitor("Mozilla/5.0 another-reader", "/boards/art_free/" + id))
                .containsPattern("class=\"article-views[^\"]*\">2<");
        page(member("art-other"), "/boards/art_free/" + id);
        page(member("art-other"), "/boards/art_free/" + id);
        assertThat(jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, id))
                .as("a member counts once whatever the browser; a robot never").isEqualTo(3);
        page(member("art-writer"), "/boards/art_free/" + id);
        assertThat(jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, id))
                .as("the author reading their own post is not counted").isEqualTo(3);
    }

    @Test
    void webAddressesInATextPostAreLinksAndTheRestStaysText() throws Exception {
        long id = write(member("art-writer"), free, "주소 있는 글",
                "자료실 (https://example.com/files?a=1&b=2)\n<b>굵게</b> javascript:alert(1)");
        assertThat(page(browser(), "/boards/art_free/" + id))
                .containsPattern("자료실 \\(<a href=\"https://example.com/files\\?a=1&amp;b=2\"\\s+target=\"_blank\" rel=\"nofollow ugc noopener noreferrer\"")
                .contains(">https://example.com/files?a=1&amp;b=2</a>)\n&lt;b&gt;굵게&lt;/b&gt; javascript:alert(1)</div>")
                .doesNotContain("href=\"javascript");
    }

    @Test
    void aProgramsOutputInATextPostStandsInABoxBetweenTheTextAroundIt() throws Exception {
        long id = write(member("art-writer"), free, "로그 있는 글",
                "CPU  : 2699 v4\n\nID# ATTRIBUTE_NAME          VALUE  RAW\n  5 Reallocated_Sector_Ct   100    0\n\n바꿔야 할까요?");
        assertThat(page(browser(), "/boards/art_free/" + id)).contains(">CPU  : 2699 v4\n\nID# ATTRIBUTE_NAME          VALUE  RAW");
        long asked = write(member("art-writer"), free, "말이 앞뒤에 있는 로그 글",
                "디스크입니다.\n\nID# ATTRIBUTE_NAME          VALUE  RAW\n  5 Reallocated_Sector_Ct   100    0\n\n바꿔야 할까요?");
        assertThat(page(browser(), "/boards/art_free/" + asked)).contains(">디스크입니다.<pre class=\"text-columns\">"
                + "ID# ATTRIBUTE_NAME          VALUE  RAW\n  5 Reallocated_Sector_Ct   100    0</pre>바꿔야 할까요?</div>");
    }

    @Test
    void listsArePagedAndSearchable() throws Exception {
        var writer = member("art-writer");
        for (int i = 1; i <= 6; i++) {
            write(writer, paging, (i % 2 == 0 ? "고양이 " : "강아지 ") + i, i == 3 ? "본문에 고양이" : "본문");
        }
        write(member("art-other"), paging, "다른 사람 글", "본문");

        var first = page(writer, "/boards/art_paging");
        assertThat(first).contains("<span class=\"sr-only\">전체 글</span> 7</span>", "다른 사람 글", "aria-current=\"page\"");
        assertThat(first.split("class=\"article-row", -1)).hasSize(6);
        var second = page(writer, "/boards/art_paging?page=2");
        assertThat(second.split("class=\"article-row", -1)).hasSize(3);
        assertThat(second).contains("강아지 1");
        assertThat(page(writer, "/boards/art_paging?page=99")).as("past the end shows the last page").contains("강아지 1");

        var title = page(writer, "/boards/art_paging?field=TITLE&q=%EA%B3%A0%EC%96%91%EC%9D%B4");
        assertThat(title).contains("검색 결과</span> <span>3</span></span>", "고양이 2", "고양이 4", "고양이 6").doesNotContain("강아지 3");
        var both = page(writer, "/boards/art_paging?field=TITLE_CONTENT&q=%EA%B3%A0%EC%96%91%EC%9D%B4");
        assertThat(both).contains("검색 결과</span> <span>4</span></span>", "강아지 3");
        for (var list : List.of(second, both)) {
            assertThat(list).as("a post has one address, whatever page or search it is opened from")
                    .containsPattern("href=\"/boards/art_paging/\\d+\"").doesNotContainPattern("/boards/art_paging/\\d+\\?");
        }
        var author = page(writer, "/boards/art_paging?field=AUTHOR&q=%EB%8B%A4%EB%A5%B8%ED%9A%8C%EC%9B%90");
        assertThat(author).contains("검색 결과</span> <span>1</span></span>", "다른 사람 글");
        assertThat(page(writer, "/boards/art_paging?field=TITLE&q=100%25")).contains("검색된 글이 없습니다.");
    }

    @Test
    void boardsOpenOnlyToThoseAllowedToReadThem() throws Exception {
        var visitor = browser();
        var secret = get(visitor, "/boards/art_secret");
        assertThat(secret.statusCode()).isEqualTo(403);
        assertThat(secret.body()).contains("이 게시판의 목록을 볼 권한이 없습니다.", "href=\"/login\"");
        assertThat(get(member("art-writer"), "/boards/art_secret").statusCode()).isEqualTo(403);
        assertThat(page(member("art-manager"), "/boards/art_secret")).contains("글 비밀");
        assertThat(get(visitor, "/boards/art_closed").statusCode()).isEqualTo(404);
        assertThat(get(visitor, "/boards/nothing_here").statusCode()).isEqualTo(404);
        assertThat(get(visitor, "/boards/art_free/abc").statusCode()).isEqualTo(404);

        var home = page(visitor, "/");
        assertThat(home).contains("id=\"board-menu\"", "href=\"/boards/art_free\"").doesNotContain("href=\"/boards/art_secret\"",
                "href=\"/boards/art_closed\"");
        // Phones get the menu folded, with the 메뉴 button that site-ui/common.js shows and switches.
        assertThat(home).containsPattern("<button type=\"button\" id=\"board-menu-toggle\" aria-controls=\"board-menu\" "
                + "aria-expanded=\"false\" hidden\\s").containsPattern("id=\"board-menu\"[^>]*class=\"[^\"]*\\bhidden\\b[^\"]*lg:block");
        assertThat(page(visitor, "/boards/art_free")).contains("class=\"board-tabs", "글 페이지");
        // The board being read is marked in the menu; the home page marks none.
        assertThat(page(visitor, "/boards/art_free")).containsPattern(
                "href=\"/boards/art_free\"\\s+aria-current=\"page\"\\s+class=\"block rounded-md px-2 py-1.5 text-sm bg-indigo-50");
        assertThat(home).doesNotContain("text-sm bg-indigo-50");

        var admin = browser();
        login(admin, "art-admin", PASSWORD);
        long byAdmin = write(admin, free, "관리자가 쓴 글", "관리자 본문");
        assertThat(page(admin, "/boards/art_free/" + byAdmin)).as("the board's name sits above the post's card")
                .containsPattern("board-name-link[^>]*>[^<]+</a>\\s*<article");
        assertThat(page(admin, "/boards/art_free/" + byAdmin)).as("administrators write and own their posts")
                .contains("관리자 본문", "/boards/art_free/" + byAdmin + "/edit");
        assertThat(get(admin, "/boards/art_secret").statusCode()).as("by their member account's rules").isEqualTo(403);
        var top = browser();
        login(top, "art-top", PASSWORD);
        assertThat(page(top, "/boards/art_secret")).as("a top administrator manages every board").contains("글 비밀");
        var commented = submitForm(admin, "/boards/art_free/" + byAdmin, "/boards/art_free/" + byAdmin + "/comments",
                java.util.Map.of("content", "관리자 댓글"));
        assertThat(location(commented)).startsWith("/boards/art_free/" + byAdmin + "?c=");
        assertThat(page(visitor, "/boards/art_free/" + byAdmin)).contains("관리자 댓글").doesNotContain("탈퇴한 회원");
    }

    @Test
    void anArrangedMenuWithNothingTheVisitorMaySeeShowsNoMenuAtAll() throws Exception {
        // Only a board visitors may not read: no empty menu and no 메뉴 button (design review 02, R08), and no fallback
        // to every board either, since the administrator arranged the menu.
        var before = jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                com.javaboard.service.board.home.SiteMenu.KEY);
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'art_secret' WHERE setting_key = ?",
                com.javaboard.service.board.home.SiteMenu.KEY);
        try {
            var home = page(browser(), "/");
            assertThat(home).doesNotContain("id=\"board-menu-toggle\"", "id=\"board-menu\"", "href=\"/boards/art_secret\"");
            assertThat(page(member("art-manager"), "/")).as("those who may read it get it")
                    .contains("id=\"board-menu-toggle\"", "href=\"/boards/art_secret\"");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", before,
                    com.javaboard.service.board.home.SiteMenu.KEY);
        }
    }

    @Test
    void theHomePageListsTheNewestPostsOfReadableBoards() throws Exception {
        long id = write(member("art-writer"), free, "홈에 보일 글", "홈");
        var home = page(browser(), "/");
        assertThat(home).contains("class=\"recent-list", "홈에 보일 글", "href=\"/boards/art_free/" + id + "\"",
                "class=\"board-widget");
        assertThat(home).as("no group heading on the page").doesNotContain(">글 그룹</h2>");
        // The new-post "N" comes right after the title, before the author's name.
        var recent = home.substring(home.indexOf("class=\"recent-list"));
        recent = recent.substring(recent.indexOf("홈에 보일 글"));
        // Then the board's name, faint.
        assertThat(recent).satisfies(inOrder("홈에 보일 글</span>", "class=\"fresh-mark", ">N</span>",
                "class=\"recent-board", ">글 자유</span>", ">글쓴이</span>"));
    }

    @Test
    void postsOfAWithdrawnOrPurgedMemberKeepTheirNickname() throws Exception {
        long id = write(member("art-leaver"), free, "떠난 사람의 글", "남는 글");
        assertThat(page(browser(), "/boards/art_free/" + id)).contains("떠날회원").doesNotContain("data-member-gone");
        var leaver = userRepository.findByUsername("art-leaver").orElseThrow();
        leaver.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaver);
        // The nickname stays; its menu says only that the member has withdrawn (no public id to point at).
        assertThat(page(member("art-other"), "/boards/art_free/" + id)).contains("떠날회원", "data-member-gone=\"true\"")
                .doesNotContain("탈퇴한 회원");
        assertThat(page(member("art-other"), "/boards/art_free")).contains("떠날회원", "data-member-gone=\"true\"");

        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaver.getId(), "art-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT author_id FROM articles WHERE id = ?", Long.class, id)).isEqualTo(leaver.getId());
        assertThat(page(member("art-other"), "/boards/art_free/" + id)).contains("떠난 사람의 글", "떠날회원", "data-member-gone=\"true\"");

        var refused = sendJson("DELETE", "/api/admin/boards/" + free.getId(), "art-admin", PASSWORD, "");
        assertProblem(refused, 409, "/api/admin/boards/" + free.getId(),
                "글이 있는 게시판은 삭제할 수 없습니다. 게시판을 닫으면 화면에서 숨길 수 있습니다.");
    }

    @Test
    void aPostThatGainsACommentWhileBeingDeletedStaysWithAPlainMessage() throws Exception {
        var writer = member("art-writer");
        long id = write(writer, free, "지우는 중인 글", "본문");
        // Stands for a comment saved at the same moment: a row the delete does not know still points at the post.
        jdbcTemplate.execute("CREATE TABLE art_race_rows (article_id BIGINT REFERENCES articles (id))");
        try {
            jdbcTemplate.update("INSERT INTO art_race_rows VALUES (?)", id);
            var refused = submitForm(writer, "/boards/art_free/" + id, "/boards/art_free/" + id + "/delete", Map.of());
            assertThat(refused.statusCode()).isEqualTo(409);
            assertThat(refused.body()).contains("그 사이 이 글에 댓글이 달려 지우지 못했습니다. 다시 눌러 주세요.");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE id = ?", Long.class, id)).isOne();
        } finally {
            jdbcTemplate.execute("DROP TABLE art_race_rows");
        }
    }

    /** A title or text of invisible characters only is empty, like an empty one. */
    @Test
    void aPostOfInvisibleCharactersOnlyIsEmpty() throws Exception {
        var writer = member("art-writer");
        var refused = submitForm(writer, "/boards/art_free/write", "/boards/art_free/write",
                fields("\u3000\u3164", "\u200B\u00A0\n", false));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("제목을 입력하세요.", "내용을 입력하세요.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE title = ?", Integer.class,
                "\u3000\u3164")).isZero();
    }
}
