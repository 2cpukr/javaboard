package com.javaboard.controller.message;

import com.javaboard.domain.common.ImageType;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.message.MessageKeeping;
import com.javaboard.service.message.MessageMemberCleaner;
import com.javaboard.service.message.MessageRetention;
import com.javaboard.service.message.MessageSettings;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.siteicon.SiteIcon;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import com.javaboard.support.InParallel;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Member-to-member messages: one row per receiver even when sent to several, nickname-only receivers, blocks that
 * stop both directions, the boxes and the unread badge, who may open or remove a message, and purging.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MessageWebTest extends WebIntegrationTest {

    private static final String PASSWORD = "Message!pass1";
    private static final String WRITE = "/messages/write";

    @Autowired
    private SiteIconStore iconStore;

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private MessageSettings messageSettings;

    @Autowired
    private MessageMemberCleaner cleaner;

    @Autowired
    private MessageKeeping keeping;

    @Autowired
    private MessageRetention retention;

    @Autowired
    private com.javaboard.service.message.MessageService messageService;

    @Autowired
    private com.javaboard.service.message.MessageWriting messageWriting;

    @BeforeAll
    void seed() {
        var hash = passwordEncoder.encode(PASSWORD);
        var nicknames = new LinkedHashMap<String, String>();
        nicknames.put("msg-alice", "앨리스");
        nicknames.put("msg-bob", "밥");
        nicknames.put("msg-carol", "캐럴");
        nicknames.put("msg-dave", "데이브");
        nicknames.put("msg-erin", "에린");
        nicknames.put("msg-gone", "떠난이");
        nicknames.put("msg-admin", "운영자");
        nicknames.put("msg-top", "최고운영자");
        transactionTemplate.executeWithoutResult(status -> nicknames.forEach((username, nickname) ->
                entityManager.persist(new UserProfile(userRepository.save(new User(username, hash)), nickname))));
        jdbcTemplate.update("UPDATE users SET status = 'WITHDRAWN' WHERE username = 'msg-gone'");
        adminUserRepository.save(new AdminUser(userRepository.findByUsername("msg-admin").orElseThrow(), AdminRole.ADMIN));
        adminUserRepository.save(new AdminUser(userRepository.findByUsername("msg-top").orElseThrow(), AdminRole.SUPER_ADMIN));
    }

    // Before as well as after: other classes sharing the context (the message browser test) leave messages behind.
    @BeforeEach
    @AfterEach
    void clear() {
        jdbcTemplate.update("DELETE FROM messages");
        jdbcTemplate.update("DELETE FROM notifications WHERE notification_type = 'MESSAGE'");
        jdbcTemplate.update("DELETE FROM message_blocks");
        // Rows removed behind the application's back: the kept unread counts are counted again on the next page.
        jdbcTemplate.update("UPDATE users SET unread_synced_at = NULL");
    }

    /** Whom a message is from or to is said by nickname, never by an icon another member can copy (user decision 2026-12-27). */
    @Test
    void everyBoxNamesTheOtherMemberByNicknameEvenWithAnIcon() throws Exception {
        jdbcTemplate.update("UPDATE user_profiles SET icon_file = ? WHERE user_id IN (?, ?)",
                "1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f1f.png", id("msg-alice"), id("msg-bob"));
        try {
            var alice = member("msg-alice");
            var bob = member("msg-bob");
            send(alice, List.of("밥"), "닉네임으로 보이는 쪽지");
            long received = messageTo("msg-bob", "닉네임으로 보이는 쪽지");
            keeping.keep(id("msg-bob"), List.of(received), true);
            for (var path : List.of("/messages/inbox", "/messages/kept")) {
                assertThat(page(bob, path)).as(path).containsPattern("message-counterpart[^>]*>앨리스<").doesNotContain("member-icon");
            }
            assertThat(page(alice, "/messages/sent")).containsPattern("message-counterpart[^>]*>밥<").doesNotContain("member-icon");
            assertThat(page(bob, "/messages/" + received)).containsPattern("message-from[^>]*><span>앨리스<").doesNotContain("member-icon");
        } finally {
            jdbcTemplate.update("UPDATE user_profiles SET icon_file = NULL WHERE user_id IN (?, ?)", id("msg-alice"), id("msg-bob"));
        }
    }

    /** Both sides removing a message at the same moment: each sees the other's change, so the row goes. */
    @Test
    void bothSidesRemovingInParallelDeleteTheMessage() throws Exception {
        long alice = id("msg-alice");
        long bob = id("msg-bob");
        for (int round = 0; round < 10; round++) {
            var form = new com.javaboard.dto.message.MessageForm(List.of("밥"), "함께 지울 쪽지 " + round);
            form.setContent("내용");
            messageService.send(alice, form);
            var ids = List.of(messageTo("msg-bob", "함께 지울 쪽지 " + round));
            assertThat(InParallel.run(2, n -> messageService.remove(n == 0 ? alice : bob, ids))).containsExactly(1, 1);
            assertThat(count("id = ?", ids.get(0))).as("round " + round).isZero();
        }
    }

    private HttpClient member(String username) throws Exception {
        var client = browser();
        loginMember(client, username, PASSWORD);
        return client;
    }

    private long id(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    private static Map<String, Object> message(List<String> to, String title, String content) {
        var fields = new LinkedHashMap<String, Object>();
        fields.put("recipients", to);
        fields.put("title", title);
        fields.put("content", content);
        return fields;
    }

    private HttpResponse<String> send(HttpClient client, List<String> to, String title) throws Exception {
        return submitForm(client, WRITE, WRITE, message(to, title, "안녕하세요\n두 번째 줄"));
    }

    private long messageTo(String receiver, String title) {
        return jdbcTemplate.queryForObject("SELECT m.id FROM messages m JOIN users u ON u.id = m.receiver_id "
                + "WHERE u.username = ? AND m.title = ?", Long.class, receiver, title);
    }

    private int count(String where, Object... args) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE " + where, Integer.class, args);
    }

    /** What the form's recipient check (site-ui/messages.js) answers for a nickname. */
    private boolean available(HttpClient client, String nickname) throws Exception {
        var answer = getJson(client, "/messages/recipients/check?nickname=" + URLEncoder.encode(nickname, StandardCharsets.UTF_8));
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return JsonPath.parse(answer.body()).read("$.available", Boolean.class);
    }

    private String page(HttpClient client, String path) throws Exception {
        var response = get(client, path);
        assertThat(response.statusCode()).as(path + "\n" + response.body()).isEqualTo(200);
        return response.body();
    }

    @Test
    void aMessageToSeveralMembersIsStoredOncePerReceiverAndAudited() throws Exception {
        var alice = member("msg-alice");
        var sent = send(alice, List.of("밥", " 캐럴 ", "밥"), "모두에게");
        assertThat(location(sent)).isEqualTo("/messages/sent?sent=2");
        assertThat(count("title = ?", "모두에게")).isEqualTo(2);
        assertThat(count("title = ? AND sender_id = ? AND read_at IS NULL AND content = ?", "모두에게", id("msg-alice"),
                "안녕하세요\n두 번째 줄")).isEqualTo(2);
        var audit = lastAudit("MESSAGE_SEND");
        assertThat(audit).containsEntry("user_id", id("msg-alice"));
        assertThat(audit.get("detail").toString()).contains("count=2").doesNotContain("모두에게", "안녕하세요");

        var box = page(alice, "/messages/sent?sent=2");
        assertThat(box).contains("쪽지 2통을 보냈습니다.", "모두에게", "밥", "캐럴", "안 읽음");
        // The receivers do not see each other.
        var bob = member("msg-bob");
        var opened = page(bob, "/messages/" + messageTo("msg-bob", "모두에게"));
        assertThat(opened).contains("앨리스", "모두에게").doesNotContain("캐럴");
    }

    @Test
    void receiversAreExactNicknamesOfActiveAccountsAndTheRefusalSaysNoMore() throws Exception {
        var alice = member("msg-alice");
        for (var refused : List.of("앨리", "떠난이", "최고운영자")) {
            var response = send(alice, List.of("밥", refused), "거절");
            assertThat(response.statusCode()).as(refused).isEqualTo(200);
            assertThat(response.body()).as(refused).contains("쪽지를 받을 수 없는 회원입니다: " + refused);
        }
        assertThat(count("title = ?", "거절")).as("nothing is sent while one receiver is refused").isZero();

        var tooMany = send(alice, IntStream.rangeClosed(1, 11).mapToObj(n -> "회원" + n).toList(), "많이");
        assertThat(tooMany.body()).contains("10명까지");
        var empty = submitForm(alice, WRITE, WRITE, message(List.of(" "), " ", "제어\u0000문자"));
        assertThat(empty.body()).contains("받는 사람을 입력하세요.", "제목을 입력하세요.");
        assertThat(count("1 = 1")).isZero();

        assertThat(available(alice, "밥")).isTrue();
        assertThat(available(alice, "운영자")).as("administrators with a nickname receive messages").isTrue();
        for (var nickname : List.of("떠난이", "최고운영자", "없는이")) {
            assertThat(available(alice, nickname)).as(nickname).isFalse();
        }
    }

    @Test
    void aMemberMaySendAMessageToThemselvesLikeToAnyoneElse() throws Exception {
        var alice = member("msg-alice");
        assertThat(available(alice, "앨리스")).isTrue();
        assertThat(location(send(alice, List.of("앨리스", "밥"), "나에게 메모"))).isEqualTo("/messages/sent?sent=2");
        assertThat(lastAudit("MESSAGE_SEND").get("detail").toString()).contains("count=2");
        long memo = messageTo("msg-alice", "나에게 메모");
        assertThat(rows(page(alice, "/messages/inbox"))).isEqualTo(1);
        assertThat(rows(page(alice, "/messages/sent"))).isEqualTo(2);
        var view = page(alice, "/messages/" + memo);
        assertThat(view).contains("class=\"message-answer").doesNotContain("class=\"message-block");
        assertThat(count("id = ? AND read_at IS NOT NULL", memo)).as("read by opening it").isEqualTo(1);

        // The daily limit counts it like any other receiver.
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '3' WHERE setting_key = ?", MessageSettings.DAILY_LIMIT_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MessageSettings.DAILY_LIMIT_KEY));
        try {
            assertThat(location(send(alice, List.of("앨리스"), "세 번째"))).isEqualTo("/messages/sent?sent=1");
            var over = submitForm(alice, "/my", WRITE, message(List.of("앨리스"), "네 번째", "열어 둔 창에서"));
            assertThat(over.statusCode()).isEqualTo(200);
            assertThat(over.body()).contains("24시간에 3통");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '100' WHERE setting_key = ?", MessageSettings.DAILY_LIMIT_KEY);
            settingCache.onSaved(new SiteSettingChangedEvent(MessageSettings.DAILY_LIMIT_KEY));
        }
    }

    @Test
    void theDailyLimitCountsEveryReceiver() throws Exception {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '3' WHERE setting_key = ?", MessageSettings.DAILY_LIMIT_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MessageSettings.DAILY_LIMIT_KEY));
        try {
            var dave = member("msg-dave");
            assertThat(location(send(dave, List.of("밥", "캐럴"), "한도1"))).isEqualTo("/messages/sent?sent=2");
            var over = send(dave, List.of("밥", "캐럴"), "한도2");
            assertThat(over.statusCode()).isEqualTo(200);
            assertThat(over.body()).contains("24시간에 3통");
            assertThat(location(send(dave, List.of("에린"), "한도3"))).isEqualTo("/messages/sent?sent=1");
            // Administrator accounts that send messages (registered or appointed) have no daily limit.
            var admin = member("msg-admin");
            assertThat(location(send(admin, List.of("밥", "캐럴", "데이브"), "관리자1"))).isEqualTo("/messages/sent?sent=3");
            assertThat(location(send(admin, List.of("밥", "캐럴", "데이브"), "관리자2"))).isEqualTo("/messages/sent?sent=3");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = '100' WHERE setting_key = ?", MessageSettings.DAILY_LIMIT_KEY);
            settingCache.onSaved(new SiteSettingChangedEvent(MessageSettings.DAILY_LIMIT_KEY));
        }
    }

    @Test
    void theFormShowsTheSiteNoticeBesideTheButtonsUntilItIsEmptied() throws Exception {
        var alice = member("msg-alice");
        var form = page(alice, WRITE);
        assertThat(form).contains("id=\"message-notice\"").contains(MessageSettings.DEFAULT_NOTICE);
        assertThat(form.indexOf("id=\"message-notice\"")).as("in the send button's row, before it").isGreaterThan(form.indexOf("id=\"message-body\""))
                .isLessThan(form.indexOf("보내기</button>"));
        try {
            notice("");
            assertThat(page(alice, WRITE)).doesNotContain("id=\"message-notice\"");
            notice("  쪽지 안내 바꿈  ");
            assertThat(page(alice, WRITE)).contains(">쪽지 안내 바꿈</p>");
        } finally {
            notice(MessageSettings.DEFAULT_NOTICE);
        }
    }

    private void notice(String text) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", text, MessageSettings.NOTICE_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MessageSettings.NOTICE_KEY));
    }

    private void pageSize(int size) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(size),
                MessageSettings.PAGE_SIZE_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MessageSettings.PAGE_SIZE_KEY));
    }

    @Test
    void aBoxPageListsTheSiteSettingsNumberOfMessages() throws Exception {
        var erin = member("msg-erin");
        for (int i = 1; i <= 12; i++) {
            assertThat(location(send(erin, List.of("밥"), "목록" + i))).isEqualTo("/messages/sent?sent=1");
        }
        try {
            assertThat(rows(page(erin, "/messages/sent"))).as("10 by default").isEqualTo(10);
            assertThat(rows(page(erin, "/messages/sent?page=2"))).isEqualTo(2);
            pageSize(5);
            assertThat(rows(page(erin, "/messages/sent"))).isEqualTo(5);
            assertThat(rows(page(erin, "/messages/sent?page=3"))).isEqualTo(2);
        } finally {
            pageSize(10);
        }
    }

    @Test
    void openingAMessageMarksItReadAndOnlyItsTwoMembersMayOpenIt() throws Exception {
        var alice = member("msg-alice");
        send(alice, List.of("밥"), "읽기 확인");
        long messageId = messageTo("msg-bob", "읽기 확인");

        var bob = member("msg-bob");
        var home = page(bob, "/");
        assertThat(home).contains("data-unread-badge", "안 읽은 쪽지 1통");
        var inbox = page(bob, "/messages/inbox");
        assertThat(inbox).contains("읽기 확인", "data-unread-count=\"1\"", "data-unread-notifications=\"1\"", "class=\"message-row");

        var view = page(bob, "/messages/" + messageId);
        assertThat(view).contains("class=\"message-content", "안녕하세요\n두 번째 줄", "data-unread-count=\"0\"",
                "data-unread-notifications=\"0\"", "class=\"message-answer", "class=\"message-block");
        assertThat(view).satisfies(inOrder("class=\"message-delete", "class=\"message-block", "class=\"message-keep", "class=\"message-answer"));
        assertThat(count("id = ? AND read_at IS NOT NULL", messageId)).isEqualTo(1);
        assertThat(page(bob, "/")).doesNotContain("안 읽은 쪽지");
        assertThat(page(alice, "/messages/sent")).contains("title=\"읽음 20").doesNotContain("안 읽음");
        // The sender's own copy does not mark it read again, nor offer to block.
        assertThat(page(alice, "/messages/" + messageId)).doesNotContain("class=\"message-block");

        var carol = member("msg-carol");
        var refused = get(carol, "/messages/" + messageId);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("이 쪽지를 볼 수 없습니다.");
        assertThat(get(carol, "/messages/999999").statusCode()).isEqualTo(404);
        assertThat(get(carol, "/messages/abc").statusCode()).isEqualTo(404);

        var reply = page(bob, WRITE + "?to=" + URLEncoder.encode("앨리스", StandardCharsets.UTF_8) + "&reply=" + messageId);
        assertThat(reply).contains("value=\"Re: 읽기 확인\"", "value=\"앨리스\"");
        assertThat(get(carol, WRITE + "?reply=" + messageId).statusCode()).isEqualTo(403);
    }

    private static int rows(String page) {
        return page.split("class=\"message-row ", -1).length - 1;
    }

    private static String q(String words) {
        return URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    @Test
    void eachBoxIsSearchedByTitleContentOrBothAndOnlyItsOwnMessages() throws Exception {
        var alice = member("msg-alice");
        var bob = member("msg-bob");
        submitForm(alice, WRITE, WRITE, message(List.of("밥"), "점심 약속", "내일 고양이 카페 어때요"));
        submitForm(alice, WRITE, WRITE, message(List.of("밥"), "고양이 사진", "사진은 다음에"));
        submitForm(alice, WRITE, WRITE, message(List.of("밥"), "회의 일정", "다음 주 월요일"));
        submitForm(alice, WRITE, WRITE, message(List.of("캐럴"), "고양이 분양", "캐럴에게만"));
        submitForm(bob, WRITE, WRITE, message(List.of("앨리스"), "답장: 고양이", "좋아요 100%"));

        var title = page(bob, "/messages/inbox?field=TITLE&q=" + q("고양이"));
        assertThat(rows(title)).isEqualTo(1);
        assertThat(title).contains("고양이 사진", "검색 결과</span> <span>1</span></span>", "전체 목록").doesNotContain("점심 약속", "고양이 분양");
        // The open message's "목록" comes back to the search.
        long found = messageTo("msg-bob", "고양이 사진");
        var searched = "?field=TITLE&amp;q=" + q("고양이");
        assertThat(title).contains("href=\"/messages/" + found + searched + "\"");
        assertThat(page(bob, "/messages/" + found + "?field=TITLE&q=" + q("고양이")))
                .contains("href=\"/messages/inbox" + searched + "\"");
        assertThat(page(bob, "/messages/" + found)).contains("href=\"/messages/inbox\" class=\"message-list");
        var content = page(bob, "/messages/inbox?field=CONTENT&q=" + q("고양이"));
        assertThat(rows(content)).isEqualTo(1);
        assertThat(content).contains("점심 약속");
        var both = page(bob, "/messages/inbox?field=TITLE_CONTENT&q=" + q(" 고양이 "));
        assertThat(rows(both)).isEqualTo(2);
        assertThat(both).contains("<option value=\"TITLE_CONTENT\" selected=\"selected\">제목+내용</option>",
                "value=\"고양이\"");
        // Without a field the search looks in both; case is ignored and wildcards are plain letters.
        assertThat(rows(page(bob, "/messages/inbox?q=" + q("다음")))).isEqualTo(2);
        assertThat(page(bob, "/messages/inbox?q=" + q("100%"))).contains("검색된 쪽지가 없습니다.");
        assertThat(rows(page(bob, "/messages/sent?q=" + q("100%")))).isEqualTo(1);
        assertThat(rows(page(alice, "/messages/sent?field=TITLE&q=" + q("고양이")))).isEqualTo(2);
        assertThat(rows(page(alice, "/messages/inbox?field=TITLE&q=" + q("고양이")))).isEqualTo(1);
        // A message removed from the box is not found.
        submitForm(bob, "/messages/inbox", "/messages/delete",
                Map.of("ids", String.valueOf(messageTo("msg-bob", "고양이 사진")), "box", "inbox"));
        assertThat(page(bob, "/messages/inbox?field=TITLE&q=" + q("고양이"))).contains("검색된 쪽지가 없습니다.");
        // A field messages do not have is a page that does not exist, like on boards (MessageErrorAdvice).
        assertThat(get(bob, "/messages/inbox?field=AUTHOR&q=x").statusCode()).isEqualTo(404);
    }

    @Test
    void aBoxIsSearchedByTheOtherMembersWholeNickname() throws Exception {
        var alice = member("msg-alice");
        var bob = member("msg-bob");
        send(alice, List.of("밥"), "앨리스가 밥에게");
        send(alice, List.of("캐럴"), "앨리스가 캐럴에게");
        send(bob, List.of("앨리스"), "밥이 앨리스에게");

        var fromAlice = page(bob, "/messages/inbox?field=NICKNAME&q=" + q("앨리스"));
        assertThat(rows(fromAlice)).isEqualTo(1);
        assertThat(fromAlice).contains("앨리스가 밥에게", "<option value=\"NICKNAME\" selected=\"selected\">닉네임</option>");
        var toBob = page(alice, "/messages/sent?field=NICKNAME&q=" + q("밥"));
        assertThat(rows(toBob)).isEqualTo(1);
        assertThat(toBob).contains("앨리스가 밥에게").doesNotContain("앨리스가 캐럴에게");
        // The whole nickname, like a board's author search; an unknown one finds nothing.
        assertThat(page(alice, "/messages/sent?field=NICKNAME&q=" + q("캐"))).contains("검색된 쪽지가 없습니다.");
        assertThat(page(alice, "/messages/sent?field=NICKNAME&q=" + q("없는닉네임"))).contains("검색된 쪽지가 없습니다.");
        // The kept box looks at the other side of each message.
        submitForm(alice, "/messages/inbox", "/messages/keep",
                Map.of("ids", String.valueOf(messageTo("msg-alice", "밥이 앨리스에게")), "box", "inbox"));
        submitForm(alice, "/messages/sent", "/messages/keep",
                Map.of("ids", String.valueOf(messageTo("msg-carol", "앨리스가 캐럴에게")), "box", "sent"));
        assertThat(rows(page(alice, "/messages/kept?field=NICKNAME&q=" + q("밥")))).isEqualTo(1);
        assertThat(rows(page(alice, "/messages/kept?field=NICKNAME&q=" + q("캐럴")))).isEqualTo(1);
        assertThat(rows(page(alice, "/messages/kept?field=NICKNAME&q=" + q("앨리스")))).isZero();
    }

    @Test
    void aMessageLeavesTheDatabaseOnceBothSidesRemovedIt() throws Exception {
        var alice = member("msg-alice");
        var bob = member("msg-bob");
        send(alice, List.of("밥"), "지울 쪽지");
        long messageId = messageTo("msg-bob", "지울 쪽지");

        // Someone else's id is ignored.
        var carol = member("msg-carol");
        submitForm(carol, "/messages/inbox", "/messages/delete", Map.of("ids", String.valueOf(messageId), "box", "inbox"));
        assertThat(count("id = ? AND receiver_deleted = FALSE AND sender_deleted = FALSE", messageId)).isEqualTo(1);

        var removed = submitForm(bob, "/messages/inbox", "/messages/delete", Map.of("ids", String.valueOf(messageId), "box", "inbox"));
        assertThat(location(removed)).isEqualTo("/messages/inbox?deleted=1");
        assertThat(page(bob, "/messages/inbox")).doesNotContain("지울 쪽지");
        assertThat(get(bob, "/messages/" + messageId).statusCode()).isEqualTo(404);
        assertThat(page(alice, "/messages/sent")).contains("지울 쪽지");

        submitForm(alice, "/messages/sent", "/messages/delete", Map.of("ids", String.valueOf(messageId), "box", "sent"));
        assertThat(count("id = ?", messageId)).isZero();
    }

    /** Removing or keeping messages leaves the member on the page and in the search they were at. */
    @Test
    void removingOrKeepingMessagesGoesBackToTheSamePageAndSearch() throws Exception {
        var alice = member("msg-alice");
        for (int i = 1; i <= 11; i++) {
            send(alice, List.of("밥"), "자리" + i);
        }
        var bob = member("msg-bob");
        try {
            pageSize(5);
            assertThat(page(bob, "/messages/inbox?page=2")).contains("action=\"/messages/delete?page=2\"",
                    "formaction=\"/messages/keep?page=2\"", "href=\"/messages/" + messageTo("msg-bob", "자리6") + "?page=2\"");
            var kept = submitForm(bob, "/messages/inbox?page=2", "/messages/keep?page=2",
                    Map.of("ids", String.valueOf(messageTo("msg-bob", "자리6")), "box", "inbox", "keep", "true"));
            assertThat(location(kept)).isEqualTo("/messages/inbox?page=2&kept=1");
            assertThat(location(remove(bob, "?page=2", "inbox", "자리6"))).isEqualTo("/messages/inbox?page=2&deleted=1");
            // The last message of the last page: the page before it shows, and is the place from there on.
            assertThat(location(remove(bob, "?page=2", "inbox", "자리5", "자리4", "자리3", "자리2", "자리1")))
                    .isEqualTo("/messages/inbox?page=2&deleted=5");
            assertThat(page(bob, "/messages/inbox?page=2&deleted=5")).contains("쪽지 5통을 삭제했습니다.", "자리11",
                    "action=\"/messages/delete\"");

            var search = "?field=TITLE&q=" + q("자리");
            assertThat(location(remove(bob, search, "inbox", "자리7"))).isEqualTo("/messages/inbox?field=TITLE&q=자리&deleted=1");
            assertThat(location(submitForm(bob, "/messages/inbox", "/messages/delete?q=" + q("{자리}&50%"), Map.of("box", "sent"))))
                    .as("the words stay whole").isEqualTo("/messages/sent?field=TITLE_CONTENT&q={자리}&50%&deleted=0");
            // From the message's own page as well.
            long opened = messageTo("msg-bob", "자리8");
            var view = page(bob, "/messages/" + opened + search);
            var written = search.replace("&", "&amp;");
            assertThat(view).contains("action=\"/messages/delete" + written + "\"", "action=\"/messages/keep" + written + "\"");
            assertThat(location(submitForm(bob, "/messages/" + opened, "/messages/keep" + search,
                    Map.of("ids", String.valueOf(opened), "keep", "true", "back", String.valueOf(opened)))))
                    .isEqualTo("/messages/" + opened + "?field=TITLE&q=자리&kept=1");
        } finally {
            pageSize(10);
        }
    }

    /** Sends the delete form of a list (or a message's page) opened with {@code place}. */
    private HttpResponse<String> remove(HttpClient client, String place, String box, String... titles) throws Exception {
        var ids = Arrays.stream(titles).map(title -> String.valueOf(messageTo("msg-bob", title))).toList();
        return submitForm(client, "/messages/inbox", "/messages/delete" + place, Map.of("ids", ids, "box", box));
    }

    @Test
    void aMessageOpenedFromTheKeptBoxLeadsBackToIt() throws Exception {
        send(member("msg-alice"), List.of("밥"), "보관함에서 연 쪽지");
        long id = messageTo("msg-bob", "보관함에서 연 쪽지");
        transactionTemplate.executeWithoutResult(status -> keeping.keep(id("msg-bob"), List.of(id), true));
        var bob = member("msg-bob");

        assertThat(page(bob, "/messages/kept")).contains("href=\"/messages/" + id + "?box=kept\"");
        var view = page(bob, "/messages/" + id + "?box=kept");
        assertThat(view).contains("href=\"/messages/kept\" class=\"message-list", "name=\"box\" value=\"kept\"",
                "action=\"/messages/keep?box=kept\"").containsPattern("href=\"/messages/kept\"[^>]*aria-current=\"page\"");
        assertThat(location(remove(bob, "", "kept", "보관함에서 연 쪽지"))).isEqualTo("/messages/kept?deleted=1");
    }

    /** The place comes from the address: it never leads out of the message boxes. */
    @Test
    void anUnknownBoxIsTheInbox() throws Exception {
        send(member("msg-alice"), List.of("밥"), "엉뚱한 상자");
        var bob = member("msg-bob");
        for (var box : List.of("//evil.example", "https://evil.example/", "../../admin", "")) {
            assertThat(location(submitForm(bob, "/messages/inbox", "/messages/delete", Map.of("ids", "0", "box", box))))
                    .as(box).isEqualTo("/messages/inbox?deleted=0");
        }
        var view = page(bob, "/messages/" + messageTo("msg-bob", "엉뚱한 상자") + "?box=" + q("//evil.example"));
        assertThat(view).contains("href=\"/messages/inbox\" class=\"message-list").doesNotContain("evil.example");
        for (var place : List.of("page=x", "field=AUTHOR")) {
            assertThat(get(bob, "/messages/inbox?" + place).statusCode()).as(place).isEqualTo(404);
            assertThat(get(bob, WRITE + "?" + place).statusCode()).as(place).isEqualTo(404);
        }
    }

    @Test
    void aBlockStopsMessagesBothWaysUntilItIsLifted() throws Exception {
        var erin = member("msg-erin");
        var carol = member("msg-carol");
        var blocked = submitForm(erin, "/my/blocks", "/my/blocks", Map.of("nickname", "캐럴"));
        assertThat(location(blocked)).isEqualTo("/my/blocks?blocked");
        assertThat(page(erin, "/my/blocks")).contains("class=\"block-name", "캐럴");
        assertThat(lastAudit("MESSAGE_BLOCK").get("detail").toString()).contains("blocked=" + id("msg-carol"));

        assertThat(send(carol, List.of("에린"), "차단됨").body()).contains("쪽지를 받을 수 없는 회원입니다: 에린");
        assertThat(send(erin, List.of("캐럴"), "차단함").body()).contains("쪽지를 받을 수 없는 회원입니다: 캐럴");
        assertThat(count("1 = 1")).isZero();
        assertThat(available(carol, "에린")).isFalse();

        assertThat(submitForm(erin, "/my/blocks", "/my/blocks", Map.of("nickname", "에린")).body())
                .contains("자기 자신은 차단할 수 없습니다.");
        assertThat(submitForm(erin, "/my/blocks", "/my/blocks", Map.of("nickname", "없는이")).body())
                .contains("그 닉네임의 회원을 찾을 수 없습니다.");

        var carolKey = jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = ?", String.class, "msg-carol");
        assertThat(page(erin, "/my/blocks")).as("the block list names members by public id only")
                .contains("/my/blocks/" + carolKey + "/delete").doesNotContain("/my/blocks/" + id("msg-carol") + "/");
        assertThat(location(submitForm(erin, "/my/blocks", "/my/blocks/" + id("msg-carol") + "/delete", Map.of())))
                .as("a numeric id lifts nothing").isEqualTo("/my/blocks?unblocked");
        assertThat(available(carol, "에린")).isFalse();
        var lifted = submitForm(erin, "/my/blocks", "/my/blocks/" + carolKey + "/delete", Map.of());
        assertThat(location(lifted)).isEqualTo("/my/blocks?unblocked");
        assertThat(lastAudit("MESSAGE_UNBLOCK").get("detail").toString()).contains("blocked=" + id("msg-carol"));
        assertThat(location(send(carol, List.of("에린"), "다시"))).isEqualTo("/messages/sent?sent=1");
    }

    @Test
    void blockingFromAReceivedMessageReturnsToIt() throws Exception {
        var alice = member("msg-alice");
        var bob = member("msg-bob");
        send(alice, List.of("밥"), "광고");
        long messageId = messageTo("msg-bob", "광고");
        var blocked = submitForm(bob, "/messages/" + messageId, "/my/blocks?message=" + messageId,
                Map.of("nickname", "앨리스"));
        assertThat(location(blocked)).isEqualTo("/messages/" + messageId + "?blocked");
        assertThat(page(bob, "/messages/" + messageId + "?blocked")).contains("이 회원을 차단했습니다.")
                .doesNotContain("class=\"message-answer", "class=\"message-block");
    }

    @Test
    void messagesAreForMembersAndAdministratorsButNotTheTopAdministrator() throws Exception {
        var visitor = browser();
        assertThat(location(get(visitor, "/messages/inbox"))).startsWith("/login");
        assertThat(location(get(visitor, WRITE))).startsWith("/login");
        assertThat(page(visitor, "/")).doesNotContain("data-unread-badge");

        // Administrator accounts (not the top one) send and receive messages like members, and see the ✉ link in the sidebar card.
        jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE username = 'msg-admin'", passwordEncoder.encode(PASSWORD));
        var admin = browser();
        login(admin, "msg-admin", PASSWORD);
        assertThat(page(admin, "/")).contains("message-link", "data-unread-badge");
        assertThat(location(send(admin, List.of("밥"), "운영자 쪽지"))).isEqualTo("/messages/sent?sent=1");
        var bob = member("msg-bob");
        assertThat(page(bob, "/messages/" + messageTo("msg-bob", "운영자 쪽지"))).contains("운영자", "운영자 쪽지");
        assertThat(location(send(bob, List.of("운영자"), "답장"))).isEqualTo("/messages/sent?sent=1");
        assertThat(page(admin, "/messages/inbox")).contains("답장", "밥");

        // The top administrator has no messages (user decision): no ✉ link, no message window, cannot be reached.
        jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE username = 'msg-top'", passwordEncoder.encode(PASSWORD));
        var top = browser();
        login(top, "msg-top", PASSWORD);
        assertThat(page(top, "/")).doesNotContain("message-link", "data-unread-badge");
        assertThat(get(top, "/messages/inbox").statusCode()).isEqualTo(403);

        // A form without the CSRF token changes nothing.
        var alice = member("msg-alice");
        var forged = postForm(alice, WRITE, message(List.of("밥"), "위조", "위조"));
        assertThat(forged.statusCode()).isEqualTo(403);
        assertThat(count("title = ?", "위조")).isZero();
    }

    @Test
    void purgingAMemberKeepsWhatTheySentToOthers() throws Exception {
        var alice = member("msg-alice");
        var bob = member("msg-bob");
        send(alice, List.of("밥"), "남는 쪽지");
        send(alice, List.of("캐럴"), "지워진 쪽지");
        send(bob, List.of("앨리스"), "앨리스가 받은 쪽지");
        submitForm(member("msg-carol"), "/messages/inbox", "/messages/delete",
                Map.of("ids", String.valueOf(messageTo("msg-carol", "지워진 쪽지")), "box", "inbox"));
        submitForm(bob, "/my/blocks", "/my/blocks", Map.of("nickname", "앨리스"));

        transactionTemplate.executeWithoutResult(status -> cleaner.clean(id("msg-alice")));
        assertThat(count("title = ? AND sender_id IS NULL", "남는 쪽지")).isEqualTo(1);
        assertThat(count("title IN (?, ?)", "지워진 쪽지", "앨리스가 받은 쪽지")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM message_blocks", Integer.class)).isZero();
        assertThat(page(bob, "/messages/inbox")).contains("남는 쪽지", "탈퇴한 회원");
        var view = page(bob, "/messages/" + messageTo("msg-bob", "남는 쪽지"));
        assertThat(view).contains("탈퇴한 회원").doesNotContain("class=\"message-answer", "class=\"message-block");
    }

    @Test
    void theTabsStartWithWritingAndTheBoxesShowHowLongMessagesStay() throws Exception {
        var inbox = page(member("msg-dave"), "/messages/inbox");
        assertThat(inbox.indexOf("href=\"/messages/write\"")).as("first tab").isLessThan(inbox.indexOf("href=\"/messages/inbox\""));
        assertThat(inbox).contains(">보낸 쪽지</a>", ">보관함</a>", "선택 보관",
                "쪽지는 2년이 지나면 자동으로 지워집니다. 남겨 둘 쪽지는 보관하세요.");
        assertThat(page(member("msg-dave"), "/messages/kept"))
                .contains("선택 보관 해제", "보관은 300통까지입니다.", "보관한 쪽지가 없습니다.",
                        "<span class=\"sr-only\">전체 쪽지</span> 0</span>");
    }

    /** The window's head shows the site's own icon (here an uploaded one); without one the word stands alone, not javaboard's. */
    @Test
    void theWindowShowsTheSitesOwnIconOrOnlyTheWord() throws Exception {
        var dave = member("msg-dave");
        assertThat(page(dave, "/messages/inbox")).doesNotContain("message-site-icon")
                .containsPattern("<p class=\"flex items-center [^>]*>\\s*쪽지\\s*</p>");

        String icon = iconStore.store(new byte[]{1}, ImageType.PNG);
        siteSettings().set(SiteIcon.KEY, icon);
        assertThat(page(dave, "/messages/inbox"))
                .contains("class=\"message-site-icon h-7 w-7\" src=\"" + iconStore.urlOf(icon) + "\"");
        siteSettings().set(SiteIcon.KEY, "");
        iconStore.delete(icon);
    }

    @Test
    void aKeptMessageIsListedInTheKeptBoxOfThatSideOnly() throws Exception {
        var alice = member("msg-alice");
        var bob = member("msg-bob");
        send(alice, List.of("밥"), "보관할 쪽지");
        long messageId = messageTo("msg-bob", "보관할 쪽지");

        // Someone else's id is ignored.
        submitForm(member("msg-carol"), "/messages/inbox", "/messages/keep", Map.of("ids", String.valueOf(messageId)));
        assertThat(count("id = ? AND receiver_kept = FALSE AND sender_kept = FALSE", messageId)).isEqualTo(1);

        var kept = submitForm(bob, "/messages/inbox", "/messages/keep?keep=true",
                Map.of("ids", String.valueOf(messageId), "box", "inbox"));
        assertThat(location(kept)).isEqualTo("/messages/inbox?kept=1");
        assertThat(page(bob, "/messages/inbox")).contains("class=\"message-kept");
        assertThat(page(bob, "/messages/kept")).contains("보관할 쪽지", "받은 쪽지");
        assertThat(page(alice, "/messages/kept")).doesNotContain("보관할 쪽지");

        // From the message's own page, back to it.
        var fromView = submitForm(bob, "/messages/" + messageId, "/messages/keep",
                Map.of("ids", String.valueOf(messageId), "keep", "false", "back", String.valueOf(messageId)));
        assertThat(location(fromView)).isEqualTo("/messages/" + messageId + "?unkept=1");
        assertThat(page(bob, "/messages/" + messageId)).contains(">보관</button>");
        assertThat(page(bob, "/messages/kept")).doesNotContain("보관할 쪽지");
    }

    @Test
    void keepingStopsAtTheSiteLimit() throws Exception {
        var erin = member("msg-erin");
        for (int i = 1; i <= 11; i++) {
            send(erin, List.of("데이브"), "한도" + i);
        }
        var ids = jdbcTemplate.queryForList("SELECT id FROM messages WHERE title LIKE '한도%' ORDER BY id", Long.class);
        limit(10);
        try {
            transactionTemplate.executeWithoutResult(status -> keeping.keep(id("msg-dave"), ids.subList(0, 10), true));
            var refused = submitForm(member("msg-dave"), "/messages/inbox", "/messages/keep",
                    Map.of("ids", String.valueOf(ids.get(10)), "box", "inbox"));
            assertThat(location(refused)).isEqualTo("/messages/inbox");
            assertThat(count("id = ? AND receiver_kept = TRUE", ids.get(10))).isZero();
            assertThat(count("receiver_kept = TRUE")).isEqualTo(10);
        } finally {
            limit(300);
        }
    }

    private void limit(int most) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(most),
                MessageKeeping.LIMIT_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MessageKeeping.LIMIT_KEY));
    }

    /** The messages the member still has a notification of. */
    private List<Long> notifiedMessages(String username) {
        return jdbcTemplate.queryForList("SELECT target_id FROM notifications WHERE user_id = ? "
                + "AND notification_type = 'MESSAGE' ORDER BY target_id", Long.class, id(username));
    }

    @Test
    void aMessageTheReceiverRemovesTakesItsNotification() throws Exception {
        var alice = member("msg-alice");
        send(alice, List.of("밥"), "안 읽고 지울 쪽지");
        send(alice, List.of("밥"), "보낸 쪽만 지울 쪽지");
        long removed = messageTo("msg-bob", "안 읽고 지울 쪽지");
        long left = messageTo("msg-bob", "보낸 쪽만 지울 쪽지");

        submitForm(alice, "/messages/sent", "/messages/delete", Map.of("ids", String.valueOf(left), "box", "sent"));
        assertThat(notifiedMessages("msg-bob")).containsExactly(removed, left);
        submitForm(member("msg-bob"), "/messages/inbox", "/messages/delete",
                Map.of("ids", String.valueOf(removed), "box", "inbox"));

        assertThat(notifiedMessages("msg-bob")).containsExactly(left);
        assertThat(jdbcTemplate.queryForMap("SELECT unread_messages, unread_notifications FROM users WHERE id = ?",
                id("msg-bob"))).containsEntry("UNREAD_MESSAGES", 1).containsEntry("UNREAD_NOTIFICATIONS", 1);
    }

    @Test
    void theRetentionPeriodTakesOldMessagesOutOfTheBoxesThatDidNotKeepThem() throws Exception {
        var alice = member("msg-alice");
        send(alice, List.of("밥"), "오래된 쪽지");
        send(alice, List.of("밥"), "밥이 보관한 쪽지");
        send(alice, List.of("밥"), "새 쪽지");
        long kept = messageTo("msg-bob", "밥이 보관한 쪽지");
        transactionTemplate.executeWithoutResult(status -> keeping.keep(id("msg-bob"), List.of(kept), true));
        jdbcTemplate.update("UPDATE messages SET created_at = ? WHERE title <> '새 쪽지'",
                java.sql.Timestamp.from(Instant.parse("2020-01-01T00:00:00Z")));

        assertThat(retention.removeBefore(Instant.parse("2021-01-01T00:00:00Z"))).isEqualTo(2);
        assertThat(count("title = ?", "오래된 쪽지")).as("neither side kept it").isZero();
        assertThat(notifiedMessages("msg-bob")).as("the notification went with the message")
                .containsExactly(kept, messageTo("msg-bob", "새 쪽지"));
        assertThat(count("title = ? AND sender_deleted = TRUE AND receiver_deleted = FALSE", "밥이 보관한 쪽지")).isEqualTo(1);
        assertThat(count("title = ? AND sender_deleted = FALSE", "새 쪽지")).isEqualTo(1);
        var bob = member("msg-bob");
        assertThat(page(bob, "/messages/kept")).contains("밥이 보관한 쪽지");
        assertThat(page(alice, "/messages/sent")).doesNotContain("밥이 보관한 쪽지").contains("새 쪽지");
        assertThat(retention.removeBefore(Instant.parse("2021-01-01T00:00:00Z"))).as("nothing left to take").isZero();
    }

    /** The text the answer form's "이전 내용 가져오기" puts in, or {@code null} without the button. */
    private static String quote(String page) {
        var found = java.util.regex.Pattern.compile("data-quote=\"([^\"]*)\"").matcher(page);
        return found.find() ? org.springframework.web.util.HtmlUtils.htmlUnescape(found.group(1)) : null;
    }

    private void sendText(HttpClient client, String to, String title, String content) throws Exception {
        assertThat(location(submitForm(client, WRITE, WRITE, message(List.of(to), title, content)))).startsWith("/messages/sent");
    }

    @Test
    void anAnswerMayQuoteOnlyTheMessageAnswered() throws Exception {
        var alice = member("msg-alice");
        var bob = member("msg-bob");
        sendText(alice, "밥", "인용", "첫 줄 <b>\"따옴표\"</b>\n둘째 줄");
        long id = messageTo("msg-bob", "인용");
        var form = WRITE + "?to=" + q("앨리스") + "&reply=" + id;

        var page = page(bob, form);
        assertThat(quote(page)).isEqualTo("\n\n----- 이전 쪽지 -----\n첫 줄 <b>\"따옴표\"</b>\n둘째 줄");
        assertThat(page).contains("name=\"reply\" value=\"" + id + "\"").doesNotContain("id=\"recipient-recent\"")
                .containsPattern("<textarea[^>]*></textarea>");

        // Whom it goes to is only a name; 취소 leads back to the message, as it was opened.
        assertThat(page).containsPattern("class=\"message-to-name[^>]*>앨리스</p>").contains("href=\"/messages/" + id + "\"")
                .doesNotContain("id=\"recipient-input\"");
        assertThat(page(bob, "/messages/" + id + "?page=2&box=kept"))
                .contains("href=\"/messages/write?page=2&amp;box=kept&amp;to=" + q("앨리스") + "&amp;reply=" + id + "\"");

        // A refused answer comes back with the button; the answer's own quote is not quoted again.
        var refused = submitForm(bob, form, WRITE + "?page=2&box=kept",
                Map.of("recipients", "앨리스", "title", "", "content", "답", "reply", String.valueOf(id)));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("class=\"message-to-name", "action=\"/messages/write?page=2&amp;box=kept\"",
                "href=\"/messages/" + id + "?page=2&amp;box=kept\"");
        assertThat(quote(refused.body())).isEqualTo(quote(page));
        sendText(bob, "앨리스", "Re: 인용", "내 답" + quote(page));
        assertThat(quote(page(alice, WRITE + "?reply=" + messageTo("msg-alice", "Re: 인용")))).isEqualTo("\n\n----- 이전 쪽지 -----\n내 답");

        // Nobody else's message, and nothing to quote in one's own.
        assertThat(get(member("msg-carol"), WRITE + "?reply=" + id).statusCode()).isEqualTo(403);
        assertThat(quote(page(alice, WRITE + "?reply=" + id))).isNull();
        assertThat(quote(page(bob, WRITE))).isNull();
    }

    @Test
    void aLongQuoteLeavesRoomForTheAnswer() throws Exception {
        sendText(member("msg-alice"), "밥", "긴 쪽지", "가".repeat(1000));
        assertThat(quote(page(member("msg-bob"), WRITE + "?reply=" + messageTo("msg-bob", "긴 쪽지"))))
                .hasSize(800).endsWith("가\n…(뒷부분 줄임)");
    }

    @Test
    void theFormOffersTheMembersLatelyWrittenToOrHeardFrom() throws Exception {
        var alice = member("msg-alice");
        assertThat(page(alice, WRITE)).doesNotContain("recipient-recent");
        send(alice, List.of("에린"), "하나");
        send(alice, List.of("밥", "앨리스"), "둘");
        send(member("msg-carol"), List.of("앨리스"), "셋");
        send(member("msg-dave"), List.of("앨리스"), "넷");
        assertThat(messageWriting.recent(id("msg-alice"))).containsExactly("데이브", "캐럴", "밥", "에린");
        assertThat(page(alice, WRITE)).contains("id=\"recipient-recent\"", "data-nickname=\"데이브\"");

        // Not whoever cannot be written to now, nor a message taken out of the box.
        submitForm(member("msg-dave"), "/my/blocks", "/my/blocks", Map.of("nickname", "앨리스"));
        messageService.remove(id("msg-alice"), List.of(messageTo("msg-erin", "하나")));
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE username = 'msg-bob'");
        try {
            assertThat(messageWriting.recent(id("msg-alice"))).containsExactly("캐럴");
        } finally {
            jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE username = 'msg-bob'");
        }
    }
}
