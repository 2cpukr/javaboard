package com.javaboard.controller.notification;

import com.javaboard.controller.board.BoardWebTest;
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

import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Notifications: made for a received message, a comment on one's post, a reply to one's comment and a reply post,
 * never for one's own doings; read when opened (or when the message is read, or its post's page shows it); deleted one
 * by one or all; counted in the sidebar card and on the member page; announced once after signing in unless switched off. Usernames start with
 * "ntf-" (one pair per test so counts do not mix).
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NotificationTest extends BoardWebTest {

    private static final Pattern COMMENT_ID = Pattern.compile("\\?c=(\\d+)$");

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board board;

    @BeforeAll
    void seed() {
        var members = new LinkedHashMap<String, String>();
        for (var name : List.of("msg", "cmt", "rep", "art", "page", "unr", "alert", "off", "kind", "gone", "quote", "seen")) {
            members.put("ntf-" + name + "-a", "알림" + name + "가");
            members.put("ntf-" + name + "-b", "알림" + name + "나");
        }
        members.put("ntf-third", "알림셋째");
        members.put("ntf-quote-m", "알림지기");
        members(members);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("ntf-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        members().admin("ntf-top", PASSWORD, AdminRole.SUPER_ADMIN);
        members().nickname("ntf-top", "알림최고");
        board = board(openGroup("ntf_group", "알림 그룹"), "ntf_board", "알림 게시판", true);
        allow("BOARD", board.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("ntf-quote-m"));
        grantDefaults("BOARD", board.getId());
    }

    private long userIdOf(String username) {
        return Long.parseLong(userId(username));
    }

    private List<Map<String, Object>> notifications(String username) {
        return jdbcTemplate.queryForList("SELECT * FROM notifications WHERE user_id = ? ORDER BY id", userIdOf(username));
    }

    private int unread(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND read_at IS NULL",
                Integer.class, userIdOf(username));
    }

    private void sendMessage(HttpClient client, String toNickname, String title) throws Exception {
        var fields = new LinkedHashMap<String, Object>();
        fields.put("recipients", List.of(toNickname));
        fields.put("title", title);
        fields.put("content", "쪽지 내용");
        submitForm(client, "/messages/write", "/messages/write", fields);
    }

    private long comment(HttpClient client, long article, String content, Long parent) throws Exception {
        var post = "/boards/" + board.getCode() + "/" + article;
        var fields = new LinkedHashMap<String, String>();
        fields.put("content", content);
        if (parent != null) {
            fields.put("parentId", String.valueOf(parent));
        }
        var matcher = COMMENT_ID.matcher(location(submitForm(client, post, post + "/comments", fields)));
        assertThat(matcher.find()).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    @Test
    void aMessageIsNotifiedAndReadWhenOpened() throws Exception {
        sendMessage(member("ntf-msg-a"), "알림msg나", "알림 쪽지 제목");
        var rows = notifications("ntf-msg-b");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)).containsEntry("NOTIFICATION_TYPE", "MESSAGE").containsEntry("SUMMARY", "")
                .containsEntry("ACTOR_ID", userIdOf("ntf-msg-a"));
        assertThat(notifications("ntf-msg-a")).as("the sender is not notified").isEmpty();

        var receiver = member("ntf-msg-b");
        var list = page(receiver, "/notifications");
        assertThat(list).contains("알림msg가", "님이 쪽지를 보냈습니다.")
                .containsPattern("class=\"notification-open [^>]*data-popup=")
                .as("the title stays in the message box").doesNotContain("알림 쪽지 제목");
        var id = (Long) rows.get(0).get("ID");
        var messageId = (Long) rows.get(0).get("TARGET_ID");
        assertThat(location(get(receiver, "/notifications/" + id + "/open"))).endsWith("/messages/" + messageId);
        assertThat(unread("ntf-msg-b")).isZero();

        sendMessage(member("ntf-msg-a"), "알림msg나", "두 번째 쪽지");
        assertThat(unread("ntf-msg-b")).isEqualTo(1);
        var second = (Long) notifications("ntf-msg-b").get(1).get("TARGET_ID");
        page(receiver, "/messages/" + second);
        assertThat(unread("ntf-msg-b")).as("reading the message reads its notification").isZero();
    }

    @Test
    void commentsOnPostsAndRepliesToCommentsAreNotifiedOnce() throws Exception {
        var writer = member("ntf-cmt-a");
        long article = write(writer, board, "알림 받을 글", "본문");
        comment(writer, article, "내 글에 내 댓글", null);
        assertThat(notifications("ntf-cmt-a")).as("own comment").isEmpty();

        var other = member("ntf-cmt-b");
        long otherComment = comment(other, article, "다른 회원 댓글", null);
        assertThat(notifications("ntf-cmt-a")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("NOTIFICATION_TYPE", "COMMENT").containsEntry("SUMMARY", "다른 회원 댓글")
                .containsEntry("LINK", "/boards/ntf_board/" + article + "?c=" + otherComment));

        // The post's author answers the other member's comment: only the comment's author is told.
        comment(writer, article, "답글입니다", otherComment);
        assertThat(notifications("ntf-cmt-b")).singleElement().satisfies(row ->
                assertThat(row).containsEntry("NOTIFICATION_TYPE", "COMMENT_REPLY"));
        assertThat(notifications("ntf-cmt-a")).hasSize(1);

        // A third member answers it: the comment's author gets a reply, the post's author a comment notification.
        comment(member("ntf-third"), article, "셋째의 답글", otherComment);
        assertThat(notifications("ntf-cmt-b")).extracting(row -> row.get("NOTIFICATION_TYPE"))
                .containsExactly("COMMENT_REPLY", "COMMENT_REPLY");
        assertThat(notifications("ntf-cmt-a")).extracting(row -> row.get("NOTIFICATION_TYPE"))
                .containsExactly("COMMENT", "COMMENT");

        // A reply to a comment by the post's author tells them once.
        long writersComment = comment(writer, article, "글쓴이 댓글", null);
        comment(other, article, "글쓴이 댓글에 답글", writersComment);
        assertThat(notifications("ntf-cmt-a")).extracting(row -> row.get("NOTIFICATION_TYPE"))
                .containsExactly("COMMENT", "COMMENT", "COMMENT_REPLY");

        // Each names the post it is on, besides the comment's text.
        assertThat(posts(page(member("ntf-cmt-a"), "/notifications"))).containsOnly("알림 받을 글").hasSize(3);
        assertThat(posts(page(member("ntf-cmt-b"), "/notifications"))).containsExactly("알림 받을 글", "알림 받을 글");
    }

    /** What a notification quotes of a comment is never more than the comment itself shows. */
    @Test
    void aNotificationFollowsItsCommentWhenItIsEditedHiddenOrDeleted() throws Exception {
        var writer = member("ntf-quote-a");
        long article = write(writer, board, "댓글을 고칠 글", "본문");
        var other = member("ntf-quote-b");
        var comments = "/boards/ntf_board/" + article + "/comments/";
        var post = "/boards/ntf_board/" + article;
        long first = comment(other, article, "잘못 쓴 전화번호", null);
        long kept = comment(other, article, "그대로 둔 댓글", null);
        long answered = comment(writer, article, "글쓴이 댓글", null);
        long reply = comment(other, article, "지울 답글", answered);
        assertThat(unread("ntf-quote-a")).isEqualTo(3);

        submitForm(other, post, comments + first + "/edit", Map.of("content", "고친 댓글"));
        assertThat(page(writer, "/notifications")).contains("고친 댓글", "그대로 둔 댓글", "지울 답글")
                .doesNotContain("잘못 쓴 전화번호");

        var manager = member("ntf-quote-m");
        submitForm(manager, post, comments + first + "/secret", Map.of("secret", "true"));
        assertThat(page(writer, "/notifications")).contains("비밀글입니다.").doesNotContain("고친 댓글");
        assertThat(appCall("GET", "/api/v1/notifications", appToken("ntf-quote-a", PASSWORD), null).body())
                .contains("비밀글입니다.").doesNotContain("고친 댓글");
        submitForm(other, post, comments + first + "/edit", Map.of("content", "비밀로 다시 고침", "secret", "true"));
        assertThat(page(writer, "/notifications")).contains("비밀글입니다.").doesNotContain("비밀로 다시 고침");
        submitForm(manager, post, comments + first + "/secret", Map.of("secret", "false"));
        assertThat(page(writer, "/notifications")).contains("비밀로 다시 고침");

        submitForm(other, post, comments + first + "/delete", Map.of());
        submitForm(other, post, comments + reply + "/delete", Map.of());
        assertThat(notifications("ntf-quote-a")).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("TARGET_ID", kept));
        assertThat(jdbcTemplate.queryForObject("SELECT unread_notifications FROM users WHERE id = ?", Integer.class,
                userIdOf("ntf-quote-a"))).as("the kept unread count").isEqualTo(1);
    }

    /** The page of a post is drawn with what it shows read already, and says so to the site once it is really shown. */
    @Test
    void whatAPostsPageShowsIsReadWithoutOpeningEachOne() throws Exception {
        var author = member("ntf-seen-a");
        var other = member("ntf-seen-b");
        long article = write(author, board, "댓글을 다 본 글", "본문");
        long unopened = write(author, board, "열지 않은 글", "본문");
        comment(other, article, "본 댓글 하나", null);
        comment(other, article, "본 댓글 둘", null);
        comment(other, unopened, "아직 못 본 댓글", null);
        long reply = reply(other, board, article, "답글 글");
        var post = "/boards/ntf_board/" + article;

        var justSignedIn = page(member("ntf-seen-a"), post);
        assertThat(justSignedIn).contains("안 읽은 알림 2개").containsPattern("login-alert-count[^>]*>2<");
        assertThat(unread("ntf-seen-a")).as("the page may only have been fetched ahead of a click").isEqualTo(4);
        var shown = shownNotifications(justSignedIn);
        assertThat(postForm(author, shown, Map.of()).statusCode()).as("no CSRF token").isEqualTo(403);
        assertThat(postForm(other, shown, filledIn(other, post, Map.of())).statusCode()).isEqualTo(204);
        assertThat(unread("ntf-seen-a")).as("someone else's stay").isEqualTo(4);

        for (int i = 0; i < 2; i++) {
            assertThat(postForm(author, shown, filledIn(author, post, Map.of())).statusCode()).isEqualTo(204);
        }
        assertThat(unread("ntf-seen-a")).isEqualTo(2);
        assertThat(page(author, post)).as("once").doesNotContain("data-notifications").contains("안 읽은 알림 2개");

        var replyPage = page(author, "/boards/ntf_board/" + reply);
        postForm(author, shownNotifications(replyPage), filledIn(author, post, Map.of()));
        assertThat(notifications("ntf-seen-a").stream().filter(row -> row.get("READ_AT") == null)).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("SUMMARY", "아직 못 본 댓글"));
        assertThat(page(author, "/")).contains("안 읽은 알림 1개");
        assertThat(page(browser(), post)).doesNotContain("data-notifications");
    }

    /** Where a post's page reports the notifications it showed (site-ui/read-posts.js). */
    private static String shownNotifications(String page) {
        var matcher = Pattern.compile("data-notifications=\"([^\"]+)\"").matcher(page);
        assertThat(matcher.find()).as("the page shows unread ones").isTrue();
        return matcher.group(1);
    }

    /** The post titles shown on a notifications page, top to bottom. */
    private static List<String> posts(String html) {
        var titles = new java.util.ArrayList<String>();
        var matcher = Pattern.compile("class=\"notification-post[^\"]*\"><span class=\"sr-only\">글: </span><span>([^<]*)</span>")
                .matcher(html);
        while (matcher.find()) {
            titles.add(matcher.group(1));
        }
        return titles;
    }

    @Test
    void aReplyPostIsNotified() throws Exception {
        long article = write(member("ntf-art-a"), board, "답글 받을 글", "본문");
        long reply = reply(member("ntf-art-b"), board, article, "답글 제목");
        assertThat(notifications("ntf-art-a")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("NOTIFICATION_TYPE", "ARTICLE_REPLY").containsEntry("TARGET_ID", reply)
                .containsEntry("LINK", "/boards/ntf_board/" + reply));
        var page = page(member("ntf-art-a"), "/notifications");
        assertThat(page).contains("님이 내 글에 답글을 썼습니다.");
        assertThat(posts(page)).as("the member's own post, not the reply").containsExactly("답글 받을 글");

        // A reply to that reply names the reply it answers.
        reply(member("ntf-art-a"), board, reply, "답글의 답글");
        assertThat(posts(page(member("ntf-art-b"), "/notifications"))).containsExactly("답글 제목");
    }

    @Test
    void onlyTheUnreadOnesCanBeShown() throws Exception {
        var author = member("ntf-unr-a");
        long article = write(author, board, "안 읽음 글", "본문");
        var other = member("ntf-unr-b");
        for (int i = 1; i <= 3; i++) {
            comment(other, article, "안 읽음 댓글 " + i, null);
        }
        var rows = notifications("ntf-unr-a");
        var read = (Long) rows.get(0).get("ID");
        get(author, "/notifications/" + read + "/open");

        var all = page(author, "/notifications");
        assertThat(all).contains("notification-filter-unread", "href=\"/notifications?filter=unread\"");
        assertThat(all.split("class=\"notification flex", -1)).hasSize(4);
        var unreadOnly = page(author, "/notifications?filter=unread");
        assertThat(unreadOnly.split("class=\"notification flex", -1)).as("two unread rows").hasSize(3);
        assertThat(unreadOnly).doesNotContain("notification-read\"", "/notifications/" + read + "/open")
                .as("the count of all, on the unread tab too").contains("전체 <span class=\"notification-total\">3</span>");

        var second = (Long) rows.get(1).get("ID");
        assertThat(location(submitForm(author, "/notifications?filter=unread", "/notifications/" + second + "/delete",
                Map.of("filter", "unread")))).endsWith("/notifications?filter=unread&deleted");
        submitForm(author, "/notifications", "/notifications/read-all", Map.of());
        assertThat(page(author, "/notifications?filter=unread")).contains("안 읽은 알림이 없습니다.");
        assertThat(page(author, "/notifications")).doesNotContain("안 읽은 알림이 없습니다.").contains("안 읽음 댓글 1");
    }

    @Test
    void theListIsCountedReadAndDeleted() throws Exception {
        var author = member("ntf-page-a");
        long article = write(author, board, "목록 글", "본문");
        var other = member("ntf-page-b");
        for (int i = 1; i <= 3; i++) {
            comment(other, article, "댓글 " + i, null);
        }
        assertThat(page(author, "/")).contains("notification-badge", "안 읽은 알림 3개");
        assertThat(page(author, "/my/profile")).contains("안 읽은 알림 3개");
        assertThat(page(author, "/notifications")).contains("전체 <span class=\"notification-total\">3</span>", "read-all-button", "delete-all-button")
                .containsPattern("안 읽음\\s*<span[^>]*>3</span>");

        var rows = notifications("ntf-page-a");
        var first = (Long) rows.get(0).get("ID");
        assertThat(location(get(other, "/notifications/" + first + "/open"))).as("someone else's").endsWith("/notifications?missing");
        assertThat(location(submitForm(other, "/notifications", "/notifications/" + first + "/delete", Map.of())))
                .endsWith("/notifications?missing");
        assertThat(notifications("ntf-page-a")).hasSize(3);

        assertThat(location(submitForm(author, "/notifications", "/notifications/" + first + "/delete", Map.of())))
                .endsWith("/notifications?deleted");
        assertThat(notifications("ntf-page-a")).hasSize(2);
        assertThat(location(submitForm(author, "/notifications", "/notifications/read-all", Map.of()))).endsWith("?allRead");
        assertThat(unread("ntf-page-a")).isZero();
        assertThat(page(author, "/")).doesNotContain("안 읽은 알림");
        assertThat(page(author, "/notifications")).as("nothing left to read").contains("<span class=\"notification-total\">2</span>", "delete-all-button")
                .doesNotContain("read-all-button").containsPattern("안 읽음\\s*</a>");
        assertThat(location(submitForm(author, "/notifications", "/notifications/delete-all", Map.of()))).endsWith("?cleared");
        assertThat(notifications("ntf-page-a")).isEmpty();
        for (var tab : List.of("/notifications", "/notifications?filter=unread")) {
            assertThat(page(author, tab)).as("none at all: no count, no tabs, no buttons").contains(">알림이 없습니다.<")
                    .doesNotContain("notification-head", "notification-total", "delete-all-button");
        }
    }

    @Test
    void theLoginAlertShowsOnceAndCanBeSwitchedOff() throws Exception {
        long article = write(member("ntf-alert-a"), board, "알림창 글", "본문");
        comment(member("ntf-alert-b"), article, "알림창 댓글", null);
        var signedIn = member("ntf-alert-a");
        assertThat(page(signedIn, "/")).contains("id=\"login-alert\"", "읽지 않은 알림이");
        assertThat(page(signedIn, "/")).as("once per session").doesNotContain("id=\"login-alert\"");

        long other = write(member("ntf-off-a"), board, "끈 사람 글", "본문");
        comment(member("ntf-off-b"), other, "끈 사람 댓글", null);
        var off = member("ntf-off-a");
        assertThat(page(off, "/notifications")).containsPattern("value=\"LOGIN_ALERT\"[^>]*checked")
                .containsPattern("value=\"APP_PUSH\"[^>]*checked").contains("앱 푸시로");
        assertThat(location(submitForm(off, "/notifications", "/notifications/settings", Map.of()))).endsWith("?saved");
        assertThat(jdbcTemplate.queryForObject("SELECT enabled FROM notification_channel_settings WHERE user_id = ? AND channel = 'LOGIN_ALERT'",
                Boolean.class, userIdOf("ntf-off-a"))).isFalse();
        assertThat(page(member("ntf-off-a"), "/")).doesNotContain("id=\"login-alert\"").contains("notification-badge");
        submitForm(off, "/notifications", "/notifications/settings", Map.of("channels", "LOGIN_ALERT"));
        assertThat(page(member("ntf-off-a"), "/")).contains("id=\"login-alert\"");
    }

    @Test
    void theMemberChoosesWhichKindsTheLoginAlertTellsAbout() throws Exception {
        long article = write(member("ntf-kind-a"), board, "종류 고르는 글", "본문");
        comment(member("ntf-kind-b"), article, "종류 댓글", null);
        var browser = member("ntf-kind-a");
        var page = page(browser, "/notifications");
        assertThat(page).containsPattern("value=\"COMMENTS\"[^>]*checked").containsPattern("value=\"SITE_NEWS\"[^>]*checked");
        assertThat(page).as("only board managers get those").doesNotContain("value=\"BOARD_WORK\"");
        assertThat(page).as("kept on the page only, nothing to choose").doesNotContain("value=\"POINTS\"", "value=\"COLLECTIONS\"");

        var shown = Map.of("channels", "LOGIN_ALERT", "groupsShown", "COMMENTS,MESSAGES", "groupsBefore", "COMMENTS,MESSAGES", "groups", "MESSAGES");
        assertThat(location(submitForm(browser, "/notifications", "/notifications/settings", shown))).endsWith("?saved");
        assertThat(page(browser, "/notifications")).doesNotContainPattern("value=\"COMMENTS\"[^>]*checked")
                .containsPattern("value=\"MESSAGES\"[^>]*checked").contains("종류 댓글");
        assertThat(page(member("ntf-kind-a"), "/")).doesNotContain("id=\"login-alert\"").contains("notification-badge");

        // An older tab that did not touch it leaves it off; ticking it switches it on again.
        submitForm(browser, "/notifications", "/notifications/settings", Map.of("channels", "LOGIN_ALERT",
                "groupsShown", "COMMENTS,MESSAGES", "groupsBefore", "COMMENTS,MESSAGES", "groups", "COMMENTS,MESSAGES"));
        assertThat(page(member("ntf-kind-a"), "/")).doesNotContain("id=\"login-alert\"");
        submitForm(browser, "/notifications", "/notifications/settings", Map.of("channels", "LOGIN_ALERT",
                "groupsShown", "COMMENTS", "groupsBefore", "", "groups", "COMMENTS"));
        assertThat(page(member("ntf-kind-a"), "/")).contains("id=\"login-alert\"");
    }

    /** Administrators write posts and comments too: the bell, the page and the login alert are theirs as well (user decision 2027-01-01). */
    @Test
    void theTopAdministratorIsNotifiedLikeAMember() throws Exception {
        var top = administrator("ntf-top");
        long article = write(top, board, "최고 관리자의 글", "본문");
        assertThat(page(top, "/")).containsPattern("notification-link[^>]*>").doesNotContain("id=\"login-alert\"", "message-link");
        var commenter = member("ntf-third");
        comment(commenter, article, "최고 관리자에게 댓글", null);
        long second = comment(commenter, article, "두 번째 댓글", null);

        var later = administrator("ntf-top");
        assertThat(page(later, "/")).contains("알림 (안 읽은 알림 2개)", "id=\"login-alert\"");
        var list = page(later, "/notifications");
        assertThat(list).contains("최고 관리자에게 댓글", "value=\"LOGIN_ALERT\"", "value=\"COMMENTS\"", "고른 종류만 로그인 창으로");
        assertThat(list).as("no message box, app, site mailing, board work or AI app to be told about")
                .doesNotContain("value=\"APP_PUSH\"", "value=\"MESSAGES\"", "value=\"SITE_NEWS\"", "value=\"BOARD_WORK\"", "value=\"AI_APPS\"");
        submitForm(later, "/notifications", "/notifications/settings", Map.of());
        assertThat(jdbcTemplate.queryForList("SELECT channel FROM notification_channel_settings WHERE user_id = ?",
                String.class, userIdOf("ntf-top"))).as("only what the page showed is saved").containsExactly("LOGIN_ALERT");

        assertThat(page(later, "/boards/ntf_board/" + article)).as("the post's page shows both").containsPattern("data-notifications=\"[^\"]*ids=\\d+,\\d+");
        var id = notifications("ntf-top").stream().filter(row -> row.get("TARGET_ID").equals(second)).findFirst().orElseThrow().get("ID");
        assertThat(location(get(later, "/notifications/" + id + "/open"))).endsWith("/boards/ntf_board/" + article + "?c=" + second);
        assertThat(unread("ntf-top")).isEqualTo(1);
        assertThat(get(later, "/my").statusCode()).as("the member pages stay closed").isEqualTo(403);
    }

    /** Another administrator's are the ones of their member account; what leads to a page of 마이페이지 says it cannot open. */
    @Test
    void anAdministratorIsToldWhenANotificationLeadsToAMemberPage() throws Exception {
        long user = userIdOf("ntf-admin");
        jdbcTemplate.update("INSERT INTO notifications (user_id, notification_type, target_id, link, summary, created_at) "
                + "VALUES (?, 'AI_APP', 1, '/my/profile#my-ai', '앱', CURRENT_TIMESTAMP), (?, 'POINT', 2, '/my/points', '+1점', CURRENT_TIMESTAMP)", user, user);
        var admin = administrator("ntf-admin");
        assertThat(page(admin, "/notifications")).contains("value=\"APP_PUSH\"", "value=\"MESSAGES\"");
        var rows = notifications("ntf-admin");
        assertThat(location(get(admin, "/notifications/" + rows.get(0).get("ID") + "/open"))).endsWith("/notifications?membersOnly");
        assertThat(page(admin, "/notifications?membersOnly")).contains("관리자 로그인으로는 열 수 없는 화면입니다.");
        assertThat(location(get(admin, "/notifications/" + rows.get(1).get("ID") + "/open"))).endsWith("/my/points");
        assertThat(location(get(admin, "/notifications/" + notificationOfAnother() + "/open"))).as("never another's").endsWith("?missing");
    }

    private long notificationOfAnother() {
        jdbcTemplate.update("INSERT INTO notifications (user_id, notification_type, target_id, link, summary, created_at) "
                + "VALUES (?, 'POINT', 3, '/my/points', '+2점', CURRENT_TIMESTAMP)", userIdOf("ntf-page-b"));
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM notifications", Long.class);
    }

    private HttpClient administrator(String username) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        return client;
    }

    @Test
    void visitorsArePurgedMembersAreCleanedUp() throws Exception {
        assertThat(location(get(browser(), "/notifications"))).contains("/login");
        long article = write(member("ntf-gone-a"), board, "떠날 사람 글", "본문");
        comment(member("ntf-gone-b"), article, "떠날 사람 댓글", null);
        long other = write(member("ntf-gone-b"), board, "남는 사람 글", "본문");
        comment(member("ntf-gone-a"), other, "떠나는 사람 댓글", null);

        var leaver = userRepository.findByUsername("ntf-gone-a").orElseThrow();
        leaver.setStatus(MemberStatus.WITHDRAWN);
        userRepository.save(leaver);
        assertThat(sendJson("DELETE", "/api/admin/withdrawn-members/" + leaver.getId(), "ntf-admin", PASSWORD, "")
                .statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ?", Integer.class,
                leaver.getId())).isZero();
        assertThat(notifications("ntf-gone-b")).singleElement().satisfies(row -> assertThat(row).containsEntry("ACTOR_ID", null));
        assertThat(page(member("ntf-gone-b"), "/notifications")).contains("탈퇴한 회원");
    }
}
