package com.javaboard.controller.posting;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.posting.PostingKind;
import com.javaboard.service.posting.PostingLimits;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Writing limits: rules of several time windows for members (deleted posts still count; board managers and
 * administrators are not limited), new members' extra rules, the wait after signing up for posts, comments and
 * messages; all of them told before writing, where it starts. New members' daily messages, and visitors per IP and all together (a purged member's rows are not a
 * visitor's). Usernames start with "lim-"; the
 * settings (off in tests) are put back after each test.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostingLimitTest extends BoardWebTest {

    @Autowired

    private SettingCache settingCache;


    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private MessageService messages;

    @Autowired
    private PostingLimits limits;

    @Autowired
    private StorageTimeZone storageTimeZone;

    private Board board;
    private User admin;

    @BeforeAll
    void seed() {
        members(Map.of("lim-writer", "제한작가", "lim-deleter", "제한삭제", "lim-manager", "제한지기", "lim-commenter", "제한댓글",
                "lim-new", "제한새회원", "lim-old", "제한옛회원", "lim-waiter", "제한대기", "lim-sender", "제한발신",
                "lim-receiver", "제한수신", "lim-rush", "제한동시"));
        members(Map.of("lim-early", "제한미리", "lim-talker", "제한수다", "lim-app", "제한앱"));
        admin = userRepository.save(new User("lim-admin", passwordEncoder.encode(PASSWORD)));
        adminUserRepository.save(new AdminUser(admin, AdminRole.ADMIN));
        board = board(openGroup("lim_group", "제한 그룹"), "lim_board", "제한 게시판", true);
        grantDefaults("BOARD", board.getId());
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("lim-manager"));
        joinedDaysAgo("lim-writer", 30);
        joinedDaysAgo("lim-deleter", 30);
        joinedDaysAgo("lim-manager", 30);
        joinedDaysAgo("lim-commenter", 30);
        joinedDaysAgo("lim-old", 30);
        joinedDaysAgo("lim-receiver", 30);
        joinedDaysAgo("lim-rush", 30);
    }

    @AfterEach
    void turnOff() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '' WHERE setting_key LIKE 'posting.%_limits'");
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key LIKE 'posting.%_wait' "
                + "OR setting_key = 'posting.new_member_days'");
        setting("posting.new_member_message_daily_limit", "5");
        RequestContextHolder.resetRequestAttributes();
    }

    private void setting(String key, String value) {
        siteSettings().set(key, value);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
    }

    private void joinedDaysAgo(String username, int days) {
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE username = ?",
                stored(Instant.now().minus(Duration.ofDays(days))), username);
    }

    /** A time as the database stores it (wall clock of the storage time zone). */
    private LocalDateTime stored(Instant instant) {
        return LocalDateTime.ofInstant(instant, storageTimeZone.zone());
    }

    private HttpResponse<String> writeForm(HttpClient client, String title) throws Exception {
        // Sent from a page opened before the limit was reached: the form itself no longer opens.
        return submitForm(client, "/my", "/boards/" + board.getCode() + "/write", fields(title, "본문", false));
    }

    /** As the page's script asks when the button is pressed. */
    private HttpResponse<String> ask(HttpClient client, String path) throws Exception {
        return client.send(request(path + "?refusal").build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String post(long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    @Test
    void membersWriteUpToEachWindowAndDeletingDoesNotGiveItBack() throws Exception {
        setting("posting.article_limits", "1분 2\n1일 10");
        var writer = member("lim-writer");
        write(writer, board, "첫 글", "본문");
        long second = write(writer, board, "둘째 글", "본문");
        var refused = writeForm(writer, "제한 셋째 글");
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("1분에 2개까지 쓸 수 있습니다.", "다시 쓸 수 있습니다.", "value=\"제한 셋째 글\"");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE title = '제한 셋째 글'", Integer.class)).isZero();

        submitForm(writer, post(second), post(second) + "/delete", Map.of());
        assertThat(writeForm(writer, "지우고 다시").body()).as("deleted posts still count").contains("1분에 2개까지");
        // Replies count as posts.
        var reply = submitForm(writer, "/my", post(second - 1) + "/reply", fields("답글", "본문", false));
        assertThat(reply.body()).contains("1분에 2개까지");

        var manager = member("lim-manager");
        for (int i = 0; i < 3; i++) {
            write(manager, board, "관리자 글 " + i, "본문");
        }
    }

    @Test
    void commentsHaveTheirOwnRulesAndKeepWhatWasTyped() throws Exception {
        setting("posting.comment_limits", "1분 1");
        var commenter = member("lim-commenter");
        long article = write(commenter, board, "댓글 받을 글", "본문");
        submitForm(commenter, post(article), post(article) + "/comments", Map.of("content", "첫 댓글"));
        var refused = submitForm(commenter, post(article), post(article) + "/comments", Map.of("content", "제한 둘째 댓글"));
        assertThat(location(refused)).endsWith("#comment-form");
        assertThat(page(commenter, post(article))).contains("1분에 1개까지 쓸 수 있습니다.", "제한 둘째 댓글");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE content = '제한 둘째 댓글'",
                Integer.class)).isZero();
    }

    /** Told before anything is written: where 글쓰기 and 답글 are pressed, and by the form's own address. */
    @Test
    void whoMayNotWriteYetIsToldBeforeTheFormOpens() throws Exception {
        var early = member("lim-early");
        long article = write(early, board, "미리 알릴 글", "본문");
        var write = "/boards/" + board.getCode() + "/write";
        assertThat(ask(early, write).statusCode()).as("free to write").isEqualTo(204);

        // The rule that lasts longest is the one told: after it the member really may write.
        setting("posting.article_limits", "1분 1\n1시간 1");
        for (var path : List.of(write, post(article) + "/reply")) {
            var asked = ask(early, path);
            assertThat(asked.statusCode()).as(path).isEqualTo(200);
            assertThat(asked.body()).contains("1시간에 1개까지 쓸 수 있습니다.").containsPattern("\\d\\d:\\d\\d부터 다시 쓸 수 있습니다.");
            var form = get(early, path);
            assertThat(form.statusCode()).as(path).isEqualTo(429);
            assertThat(form.body()).contains("1시간에 1개까지 쓸 수 있습니다.").doesNotContain("name=\"title\"");
        }
        assertThat(get(early, post(article) + "/edit").statusCode()).as("changing a post is not limited").isEqualTo(200);
        assertThat(get(member("lim-manager"), write).statusCode()).as("board manager").isEqualTo(200);
    }

    @Test
    void theCommentBoxIsClosedUntilTheMemberMayComment() throws Exception {
        var talker = member("lim-talker");
        long article = write(talker, board, "댓글 칸이 닫힐 글", "본문");
        assertThat(page(talker, post(article))).doesNotContain("class=\"write-wait\"");
        submitForm(talker, post(article), post(article) + "/comments", Map.of("content", "첫 댓글입니다"));
        setting("posting.comment_limits", "1시간 1");
        assertThat(page(talker, post(article))).contains("class=\"write-wait\"", "1시간에 1개까지 쓸 수 있습니다.")
                .containsPattern("data-wait=\"\\d+\"").containsPattern("<form[^>]*id=\"comment-form\"[^>]*hidden");
        assertThat(page(member("lim-manager"), post(article))).as("not limited").doesNotContain("class=\"write-wait\"");
        assertThat(page(browser(), post(article))).as("visitor").doesNotContain("class=\"write-wait\"");
    }

    @Test
    void theMessageFormDoesNotOpenBeforeAMessageMayBeSent() throws Exception {
        var early = member("lim-early");
        assertThat(get(early, "/messages/write").statusCode()).isEqualTo(200);
        setting("posting.message_wait", "1일");
        var refused = get(early, "/messages/write");
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).contains("가입 후 1일이 지나야 쪽지를 쓸 수 있습니다.")
                .as("on to the other tabs").contains("href=\"/messages/inbox\"");
        setting("posting.message_wait", "0");
        setting("posting.new_member_days", "3");
        setting("posting.new_member_message_daily_limit", "1");
        messages.send(Long.valueOf(userId("lim-early")), form("제한수신"));
        assertThat(get(early, "/messages/write").body()).contains("보낼 수 있는 쪽지(1통)를 넘습니다.");
    }

    /** The app is told the same before writing: 글쓰기 asks, the post brings the comment box's wait, 쪽지 쓰기 does not open. */
    @Test
    void theAppIsToldBeforeWritingToo() throws Exception {
        var post = "/api/v1/boards/" + board.getCode() + "/articles/" + write(member("lim-app"), board, "앱에서 읽을 글", "본문");
        var wait = "/api/v1/boards/" + board.getCode() + "/post-wait";
        var app = appToken("lim-app", PASSWORD);
        assertThat(appCall("GET", wait, app, null).statusCode()).as("free to write").isEqualTo(204);
        assertThat(appCall("GET", post, app, null).body()).contains("\"commentWait\":null");

        setting("posting.article_limits", "1시간 1");
        setting("posting.comment_wait", "1일");
        setting("posting.message_wait", "1일");
        var asked = appCall("GET", wait, app, null);
        assertThat(asked.statusCode()).isEqualTo(200);
        assertThat(asked.body()).contains("1시간에 1개까지 쓸 수 있습니다.").containsPattern("\"millis\":\\d+");
        assertThat(appCall("GET", post, app, null).body()).contains("\"commentWait\":{\"reason\":\"가입 후 1일이 지나야 댓글을 쓸 수 있습니다.\"");
        var message = appCall("GET", "/api/v1/messages/compose", app, null);
        assertThat(message.statusCode()).isEqualTo(429);
        assertThat(message.body()).contains("가입 후 1일이 지나야 쪽지를 쓸 수 있습니다.");

        assertThat(appCall("GET", wait, null, null).statusCode()).as("visitor").isEqualTo(204);
        assertThat(appCall("GET", post, null, null).body()).as("visitor").contains("\"commentWait\":null");
    }

    /** Requests sent at the same moment (many tabs, a script) count one another: a member's writes wait their turn. */
    @Test
    void writesSentInParallelStillKeepTheLimits() throws Exception {
        setting("posting.comment_limits", "1분 2");
        var rusher = member("lim-rush");
        long article = write(rusher, board, "동시 댓글 받을 글", "본문");
        var token = csrfOf(rusher, post(article));
        all(8, n -> postForm(rusher, post(article) + "/comments", Map.of("_csrf", token, "content", "동시 댓글 " + n)));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM article_comments WHERE content LIKE '동시 댓글 %'",
                Integer.class)).isEqualTo(2);

        String daily = jdbcTemplate.queryForObject(
                "SELECT setting_value FROM site_settings WHERE setting_key = 'message.daily_send_limit'", String.class);
        setting("message.daily_send_limit", "3");
        try {
            var form = csrfOf(rusher, "/messages/write");
            all(10, n -> postForm(rusher, "/messages/write", Map.of("_csrf", form, "recipients", "제한수신",
                    "title", "동시 쪽지 " + n, "content", "내용")));
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE title LIKE '동시 쪽지 %'",
                    Integer.class)).isEqualTo(3);
        } finally {
            setting("message.daily_send_limit", daily);
        }
    }

    private String csrfOf(java.net.http.HttpClient client, String path) throws Exception {
        var matcher = java.util.regex.Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(page(client, path));
        assertThat(matcher.find()).as("CSRF field on " + path).isTrue();
        return matcher.group(1);
    }

    /** Sends {@code count} requests at once and waits for them all. */
    private static void all(int count, InParallel.Task<java.net.http.HttpResponse<String>> sending) throws Exception {
        assertThat(InParallel.run(count, n -> sending.run(n).statusCode()))
                .as("answered, or 409 when the requests wrote the same session at once").allMatch(java.util.Set.of(200, 302, 409)::contains);
    }

    @Test
    void newMembersHaveExtraRulesForTheDaysTheAdministratorSets() throws Exception {
        setting("posting.new_member_days", "3");
        setting("posting.article_new_member_limits", "1일 1");
        var fresh = member("lim-new");
        write(fresh, board, "새 회원 글", "본문");
        assertThat(writeForm(fresh, "새 회원 둘째").body()).contains("가입 후 3일 동안은 1일에 1개까지 쓸 수 있습니다.");

        var old = member("lim-old");
        write(old, board, "옛 회원 글", "본문");
        write(old, board, "옛 회원 둘째", "본문");

        setting("posting.new_member_days", "0");
        write(fresh, board, "새 회원 기간 끔", "본문");
    }

    @Test
    void postsCommentsAndMessagesWaitTheirOwnTimeAfterSigningUp() throws Exception {
        setting("posting.article_wait", "1시간");
        setting("posting.comment_wait", "1일");
        setting("posting.message_wait", "30분");
        var waiter = member("lim-waiter");
        assertThat(writeForm(waiter, "기다릴 글").body()).contains("가입 후 1시간이 지나야 글을 쓸 수 있습니다.");
        long article = write(member("lim-old"), board, "기다리는 댓글", "본문");
        submitForm(waiter, post(article), post(article) + "/comments", Map.of("content", "기다릴 댓글"));
        assertThat(page(waiter, post(article))).contains("가입 후 1일이 지나야 댓글을 쓸 수 있습니다.");
        assertThatThrownBy(() -> messages.send(Long.valueOf(userId("lim-waiter")), form("제한수신")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("가입 후 30분이 지나야 쪽지를 쓸 수 있습니다.");

        joinedDaysAgo("lim-waiter", 2);
        write(waiter, board, "기다린 글", "본문");
        messages.send(Long.valueOf(userId("lim-waiter")), form("제한수신"));
    }

    @Test
    void newMembersSendFewerMessagesADay() {
        setting("posting.new_member_days", "3");
        setting("posting.new_member_message_daily_limit", "1");
        Long sender = Long.valueOf(userId("lim-sender"));
        messages.send(sender, form("제한수신"));
        assertThatThrownBy(() -> messages.send(sender, form("제한수신")))
                .hasMessageContaining("새 회원이 24시간 동안 보낼 수 있는 쪽지(1통)를 넘습니다.");
        assertThat(limits.messageLimit(Long.valueOf(userId("lim-receiver")), 100)).as("not new").isEqualTo(100);
        assertThat(limits.messageLimit(admin.getId(), 100)).as("administrator: no limit").isEqualTo(PostingLimits.NO_MESSAGE_LIMIT);
    }

    @Test
    void administratorsAreNotLimited() {
        setting("posting.article_wait", "1일");
        setting("posting.article_limits", "1분 1");
        boardLog(admin.getId(), "ARTICLE_CREATE", "10.0.0.1");
        limits.check(PostingKind.ARTICLE, admin.getId(), false);
    }

    @Test
    void visitorsAreLimitedPerIpAndAllTogether() {
        setting("posting.article_visitor_limits", "10분 1");
        setting("posting.article_visitor_total_limits", "1시간 3");
        boardLog(null, "ARTICLE_CREATE", "10.9.0.1");
        visitorFrom("10.9.0.1");
        assertThatThrownBy(() -> limits.check(PostingKind.ARTICLE, null, false))
                .hasMessageContaining("10분에 1개까지 쓸 수 있습니다.");
        visitorFrom("10.9.0.2");
        limits.check(PostingKind.ARTICLE, null, false);
        limits.check(PostingKind.COMMENT, null, false);

        jdbcTemplate.update("INSERT INTO board_audit_logs (user_id, action, board_id, ip_address, detail, created_at) "
                + "VALUES (NULL, 'ARTICLE_CREATE', ?, '10.9.0.1', 'username=purged', ?)", board.getId(), stored(Instant.now()));
        visitorFrom("10.9.0.6");
        limits.check(PostingKind.ARTICLE, null, false);
        boardLog(null, "ARTICLE_REPLY", "10.9.0.3");
        boardLog(null, "ARTICLE_CREATE", "10.9.0.4");
        visitorFrom("10.9.0.5");
        assertThatThrownBy(() -> limits.check(PostingKind.ARTICLE, null, false))
                .hasMessageContaining("지금은 비회원 글이 많아 잠시 쓸 수 없습니다.");
        jdbcTemplate.update("DELETE FROM board_audit_logs WHERE ip_address LIKE '10.9.0.%'");
    }

    private void boardLog(Long userId, String action, String ip) {
        jdbcTemplate.update("INSERT INTO board_audit_logs (user_id, action, board_id, ip_address, created_at) "
                + "VALUES (?, ?, ?, ?, ?)", userId, action, board.getId(), ip, stored(Instant.now()));
    }

    private static void visitorFrom(String ip) {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static MessageForm form(String nickname) {
        var form = new MessageForm(List.of(nickname), "제한 쪽지");
        form.setContent("내용");
        return form;
    }
}
