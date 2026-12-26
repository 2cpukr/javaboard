package com.javaboard.controller.admin.marketing;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.marketing.MarketingFooter;
import com.javaboard.service.marketing.MarketingRecaller;
import com.javaboard.service.marketing.MarketingWorker;
import com.javaboard.service.member.MarketingRecipients;
import com.javaboard.service.message.MessageBlockService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 마케팅·공지 발송 (marketing; notices are in {@link NoticeMailingTest}): mailings wait in the queue and are sent by {@link MarketingWorker} (called here) to the members who
 * agreed to marketing and chose the way, narrowed to the audience; failures are kept, the rest counted; the mailing's
 * page opens without signing in and its button refuses that way. Usernames start with "mkt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MarketingAdminTest extends BoardWebTest {

    private static final String ADMIN = "mkt-super";

    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private MarketingWorker worker;
    @Autowired
    private MarketingRecipients recipients;
    @Autowired
    private MessageBlockService blocks;
    @Autowired
    private MarketingRecaller recaller;

    /** Marketing consent is off at first; other classes in this context (AppAccountTest) count on that. */
    @AfterAll
    void switchMarketingOff() throws Exception {
        assertThat(sendJson("PUT", "/api/admin/policies/marketing/enabled", ADMIN, PASSWORD, "{\"enabled\":false}")
                .statusCode()).isEqualTo(200);
    }

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("mkt-sender", "운영자mkt", "mkt-one", "마케팅하나", "mkt-two", "마케팅둘",
                "mkt-three", "마케팅셋", "mkt-none", "마케팅없음", "mkt-four", "마케팅넷", "mkt-five", "마케팅닷"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN)));
        transactionTemplate.executeWithoutResult(status -> {
            for (var username : List.of("mkt-one", "mkt-two", "mkt-three")) {
                var user = userRepository.findByUsername(username).orElseThrow();
                entityManager.persist(new UserConsent(user, "marketing", true));
                entityManager.persist(new UserConsent(user, "marketing.notification", true));
                entityManager.persist(new UserConsent(user, "marketing.message", !username.equals("mkt-three")));
            }
        });
        jdbcTemplate.update("UPDATE users SET member_level = 5 WHERE username = 'mkt-one'");
        // mkt-four takes marketing by message only, in a group of their own (the recall test's audience).
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findByUsername("mkt-four").orElseThrow();
            entityManager.persist(new UserConsent(user, "marketing", true));
            entityManager.persist(new UserConsent(user, "marketing.message", true));
        });
        transactionTemplate.executeWithoutResult(status ->
                entityManager.persist(new com.javaboard.domain.member.UserGroup("mkt-group", "mkt-group", null)));
        jdbcTemplate.update("INSERT INTO user_group_members (group_id, user_id, assigned_at) SELECT g.id, u.id, ? "
                + "FROM user_groups g, users u WHERE g.name = 'mkt-group' AND u.username = 'mkt-four'",
                java.sql.Timestamp.from(java.time.Instant.now()));
        // mkt-two has blocked a member account; mailings come from the site, so they still reach mkt-two.
        blocks.block(Long.valueOf(userId("mkt-two")), "운영자mkt");
        assertThat(sendJson("PUT", "/api/admin/policies/marketing/enabled", ADMIN, PASSWORD, "{\"enabled\":true}")
                .statusCode()).isEqualTo(200);
    }

    @Test
    void aMessageMailingReachesWhoChoseMessagesAndKeepsTheFailures() throws Exception {
        var created = create("""
                {"channel":"MESSAGE","audience":"ALL","title":"(광고) 쪽지 이벤트",
                 "contentDoc":%s}""".formatted(doc("쪽지 본문입니다")));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(lastAudit("MARKETING_CREATE")).containsEntry("DETAIL", "username=mkt-super, kind=MARKETING, channel=MESSAGE, audience=ALL");
        // Not sent while saving: the queue sends it.
        assertThat(messagesTo("mkt-one")).isZero();

        worker.work();

        assertThat(messagesTo("mkt-one")).isEqualTo(1);
        // From the site itself, so a member who blocked some account still gets it.
        assertThat(messagesTo("mkt-two")).isEqualTo(1);
        assertThat(messagesTo("mkt-three")).isZero();
        assertThat(messagesTo("mkt-none")).isZero();
        var id = campaignId("(광고) 쪽지 이벤트");
        assertThat(jdbcTemplate.queryForMap("SELECT status, sent_count, failed_count FROM marketing_campaigns WHERE id = ?", id))
                .containsEntry("STATUS", "DONE").containsEntry("SENT_COUNT", 3).containsEntry("FAILED_COUNT", 0);
        assertThat(jdbcTemplate.queryForList("SELECT sender_id, from_site FROM messages m JOIN users u ON u.id = m.receiver_id "
                + "WHERE u.username = 'mkt-one'")).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("SENDER_ID", null).containsEntry("FROM_SITE", true));
        var content = jdbcTemplate.queryForObject("SELECT m.content FROM messages m JOIN users u ON u.id = m.receiver_id "
                + "WHERE u.username = 'mkt-one'", String.class);
        assertThat(content).startsWith("쪽지 본문입니다").endsWith(MarketingFooter.DEFAULT.strip());

        var list = html("/admin/marketing");
        assertThat(list.body()).contains("(광고) 쪽지 이벤트", "완료", "id=\"marketing-totals\"", "공통 아래 문구");
        var failures = html("/admin/marketing/failures");
        assertThat(failures.body()).doesNotContain("마케팅둘", "마케팅하나");
        assertThat(html("/admin/marketing/" + id).body()).contains("쪽지 본문입니다");

        // The member's message links to the mailing's page, which opens without signing in and shows nobody.
        var messageId = jdbcTemplate.queryForObject("SELECT m.id FROM messages m JOIN users u ON u.id = m.receiver_id "
                + "WHERE u.username = 'mkt-one'", Long.class);
        var mailingUrl = jdbcTemplate.queryForObject("SELECT mailing_url FROM messages WHERE id = ?", String.class, messageId);
        assertThat(page(member("mkt-one"), "/messages/" + messageId)).contains("웹에서 보기 · 수신거부", mailingUrl,
                "message-site", "사이트에서 보낸 쪽지라 답장할 수 없습니다.").doesNotContain("message-answer", "message-block", "message-report");
        assertThat(page(member("mkt-one"), "/messages/inbox")).contains("message-site");
        var visitor = browser();
        var mailing = get(visitor, mailingUrl);
        assertThat(mailing.statusCode()).isEqualTo(200);
        assertThat(mailing.body()).contains("(광고) 쪽지 이벤트", "쪽지 본문입니다", "쪽지 수신거부")
                .doesNotContain("마케팅하나", "mkt-one");
        assertThat(consent("mkt-one", "marketing.message")).isTrue();

        var refused = submitForm(visitor, mailingUrl, mailingUrl + "/unsubscribe", Map.of());
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("수신을 거부했습니다", "쪽지").doesNotContain("마케팅하나");
        assertThat(consent("mkt-one", "marketing.message")).isFalse();
        assertThat(consent("mkt-one", "marketing.notification")).isTrue();
        assertThat(lastAudit("MEMBER_CONSENT_UPDATE")).satisfies(row ->
                assertThat(String.valueOf(row.get("DETAIL"))).contains("marketing.message=withdrawn"));
    }

    @Test
    void aNotificationMailingGoesToTheLevelAndAWrongTokenIsLogged() throws Exception {
        var created = create("""
                {"channel":"NOTIFICATION","audience":"LEVEL","minLevel":5,"title":"레벨 소식","contentDoc":%s}"""
                .formatted(doc("알림 본문")));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        worker.work();
        assertThat(notifications("mkt-one")).isEqualTo(1);
        assertThat(notifications("mkt-two")).isZero();
        var link = jdbcTemplate.queryForObject("SELECT n.link FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = 'mkt-one' AND n.notification_type = 'MARKETING'", String.class);
        assertThat(get(browser(), link).body()).contains("알림 본문", "알림 수신거부");

        var id = campaignId("레벨 소식");
        var wrong = get(browser(), "/marketing/" + id + "/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
        assertThat(wrong.statusCode()).isEqualTo(404);
        assertThat(lastAudit("MARKETING_LINK_REFUSED")).containsEntry("PATH", "/marketing/" + id)
                .containsEntry("DETAIL", "token=invalid");
        // A token of one mailing does not open another.
        var token = link.substring(link.lastIndexOf('/') + 1);
        assertThat(get(browser(), "/marketing/" + (id + 1000) + "/" + token).statusCode()).isEqualTo(404);
    }

    @Test
    void theFormIsToldHowManyMembersAgreedToTheWay() throws Exception {
        var message = "/api/admin/marketing/recipients?kind=MARKETING&channel=MESSAGE&audience=";
        var group = jdbcTemplate.queryForObject("SELECT id FROM user_groups WHERE name = 'mkt-group'", Long.class);
        assertThat(recipients.count(MarketingChannel.MESSAGE, null, null))
                .isEqualTo(recipients.activeMemberIds(MarketingChannel.MESSAGE, 0, 1000).size());
        assertThat(recipients.count(MarketingChannel.NOTIFICATION, 5, null)).as("mkt-one").isEqualTo(1);
        assertThat(send(request(message + "GROUP&groupId=" + group, ADMIN, PASSWORD)).body()).isEqualTo("{\"members\":"
                + recipients.count(MarketingChannel.MESSAGE, null, group) + "}");
        assertThat(recipients.count(MarketingChannel.MESSAGE, null, group)).isPositive();
        assertThat(recipients.count(MarketingChannel.NOTIFICATION, null, group)).isZero();
    }

    @Test
    void emailIsNotReadyAndALaterMailingCanBeCanceledThenDeleted() throws Exception {
        var email = create("""
                {"channel":"EMAIL","audience":"ALL","title":"메일","contentDoc":%s}""".formatted(doc("본문")));
        assertProblemAt(email, 400, "/api/admin/marketing");
        assertThat(email.body()).contains("이메일 발송은 아직 준비 중입니다.");
        assertThat(html("/admin/marketing/new").body()).contains("이메일 (준비 중)", "SMS (준비 중)", "disabled=\"disabled\"");

        var later = create("""
                {"channel":"NOTIFICATION","audience":"ALL","title":"나중 소식","contentDoc":%s,"sendAt":"2099-01-01T09:00"}"""
                .formatted(doc("나중 본문")));
        assertThat(later.statusCode()).isEqualTo(201);
        worker.work();
        var id = campaignId("나중 소식");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM marketing_campaigns WHERE id = ?", String.class, id))
                .isEqualTo("SCHEDULED");
        assertThat(sendJson("DELETE", "/api/admin/marketing/" + id, ADMIN, PASSWORD, "").statusCode()).isEqualTo(409);
        assertThat(sendJson("POST", "/api/admin/marketing/" + id + "/cancel", ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(lastAudit("MARKETING_CANCEL")).containsEntry("TARGET_ID", String.valueOf(id));
        assertThat(sendJson("DELETE", "/api/admin/marketing/" + id, ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM marketing_campaigns WHERE id = ?", Integer.class, id)).isZero();
    }

    @Test
    void aMemberWhoCouldNotBeReachedIsKeptAsAFailureAndTheRestStillGetIt() throws Exception {
        var created = create("""
                {"channel":"MESSAGE","audience":"GROUP","groupId":%d,"title":"실패가 남는 쪽지","contentDoc":%s}"""
                .formatted(jdbcTemplate.queryForObject("SELECT id FROM user_groups WHERE name = 'mkt-group'", Long.class),
                        doc("실패 본문")));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var id = campaignId("실패가 남는 쪽지");
        // As a mailing sent from a member's account (the site's own mailings have no sender): mkt-five, who takes
        // marketing by message and joins the group here, blocked that account, so theirs is refused; mkt-four gets it.
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findByUsername("mkt-five").orElseThrow();
            entityManager.persist(new UserConsent(user, "marketing", true));
            entityManager.persist(new UserConsent(user, "marketing.message", true));
        });
        jdbcTemplate.update("INSERT INTO user_group_members (group_id, user_id, assigned_at) SELECT g.id, u.id, ? "
                + "FROM user_groups g, users u WHERE g.name = 'mkt-group' AND u.username = 'mkt-five'",
                java.sql.Timestamp.from(java.time.Instant.now()));
        blocks.block(Long.valueOf(userId("mkt-five")), "운영자mkt");
        jdbcTemplate.update("UPDATE marketing_campaigns SET sender_id = ? WHERE id = ?", Long.valueOf(userId("mkt-sender")), id);
        int before = mailingMessages(id);

        worker.work();

        assertThat(jdbcTemplate.queryForMap("SELECT status, sent_count, failed_count FROM marketing_campaigns WHERE id = ?", id))
                .containsEntry("STATUS", "DONE").containsEntry("SENT_COUNT", 1).containsEntry("FAILED_COUNT", 1);
        assertThat(mailingMessages(id) - before).isEqualTo(1);
        assertThat(jdbcTemplate.queryForList("SELECT u.username, f.reason FROM marketing_failures f JOIN users u "
                + "ON u.id = f.user_id WHERE f.campaign_id = ?", id)).singleElement().satisfies(row ->
                assertThat(row).containsEntry("USERNAME", "mkt-five").containsEntry("REASON", "보내는 회원과 차단 관계"));
        assertThat(html("/admin/marketing/" + id).body()).contains("마케팅닷", "보내는 회원과 차단 관계");
        // Back to a member who takes no marketing and is in no group, as the other tests count on.
        jdbcTemplate.update("DELETE FROM user_group_members WHERE user_id = ?", Long.valueOf(userId("mkt-five")));
        jdbcTemplate.update("DELETE FROM user_consents WHERE user_id = ?", Long.valueOf(userId("mkt-five")));
    }

    @Test
    void aMailingBeingSentIsStoppedAndNotResumed() throws Exception {
        var created = create("""
                {"channel":"NOTIFICATION","audience":"ALL","title":"멈출 소식","contentDoc":%s}""".formatted(doc("멈춤")));
        assertThat(created.statusCode()).isEqualTo(201);
        var id = campaignId("멈출 소식");
        // Only a mailing being sent can be stopped; one waiting is canceled instead.
        assertThat(sendJson("POST", "/api/admin/marketing/" + id + "/stop", ADMIN, PASSWORD, "").statusCode()).isEqualTo(409);
        // As if a server had taken it and was going through the members.
        jdbcTemplate.update("UPDATE marketing_campaigns SET status = 'SENDING', claimed_at = ? WHERE id = ?",
                java.sql.Timestamp.from(java.time.Instant.now()), id);
        assertThat(html("/admin/marketing").body()).contains("stop-campaign", "발송 중지");

        assertThat(sendJson("POST", "/api/admin/marketing/" + id + "/stop", ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(lastAudit("MARKETING_STOP")).containsEntry("TARGET_ID", String.valueOf(id));
        // Even when its claim goes stale, the queue does not take it up again.
        jdbcTemplate.update("UPDATE marketing_campaigns SET claimed_at = ? WHERE id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(3600)), id);
        worker.work();
        assertThat(jdbcTemplate.queryForMap("SELECT status, sent_count FROM marketing_campaigns WHERE id = ?", id))
                .containsEntry("STATUS", "STOPPED").containsEntry("SENT_COUNT", 0);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'MARKETING' "
                + "AND target_id = ?", Integer.class, id)).isZero();
    }

    @Test
    void aSentMessageMailingIsRecalledFromTheQueueWithItsNotifications() throws Exception {
        var group = jdbcTemplate.queryForObject("SELECT id FROM user_groups WHERE name = 'mkt-group'", Long.class);
        var created = create("""
                {"channel":"MESSAGE","audience":"GROUP","groupId":%d,"title":"회수할 쪽지",
                 "contentDoc":%s}""".formatted(group, doc("회수 본문")));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var id = campaignId("회수할 쪽지");
        // Not before it is sent.
        assertThat(sendJson("POST", "/api/admin/marketing/" + id + "/recall", ADMIN, PASSWORD, "").statusCode()).isEqualTo(409);
        var before = unread("mkt-four");
        worker.work();
        assertThat(mailingMessages(id)).isEqualTo(1);
        var messageId = jdbcTemplate.queryForObject("SELECT id FROM messages WHERE mailing_url LIKE ?", Long.class,
                "/marketing/" + id + "/%");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'SITE_MESSAGE' "
                + "AND target_id = ?", Integer.class, messageId)).isEqualTo(1);
        assertThat(unread("mkt-four").get("UNREAD_MESSAGES")).isEqualTo((Integer) before.get("UNREAD_MESSAGES") + 1);
        assertThat(html("/admin/marketing").body()).contains("recall-campaign", "발송 회수");

        assertThat(sendJson("POST", "/api/admin/marketing/" + id + "/recall", ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(lastAudit("MARKETING_RECALL")).containsEntry("TARGET_ID", String.valueOf(id));
        // Once, and not deleted while the queue has not taken it back yet.
        assertThat(sendJson("POST", "/api/admin/marketing/" + id + "/recall", ADMIN, PASSWORD, "").statusCode()).isEqualTo(409);
        assertThat(sendJson("DELETE", "/api/admin/marketing/" + id, ADMIN, PASSWORD, "").statusCode()).isEqualTo(409);
        assertThat(html("/admin/marketing").body()).contains("회수 중");
        assertThat(mailingMessages(id)).isEqualTo(1);

        recaller.work();

        assertThat(mailingMessages(id)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'SITE_MESSAGE' "
                + "AND target_id = ?", Integer.class, messageId)).isZero();
        assertThat(unread("mkt-four")).isEqualTo(before);
        assertThat(jdbcTemplate.queryForMap("SELECT recalled_count, recalled_at FROM marketing_campaigns WHERE id = ?", id))
                .containsEntry("RECALLED_COUNT", 1).extractingByKey("RECALLED_AT").isNotNull();
        assertThat(html("/admin/marketing").body()).contains("회수함 · 1건");
        assertThat(sendJson("DELETE", "/api/admin/marketing/" + id, ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
    }

    @Test
    void aNotificationMailingIsRecalled() throws Exception {
        var created = create("""
                {"channel":"NOTIFICATION","audience":"ALL","title":"회수할 알림","contentDoc":%s}""".formatted(doc("알림")));
        assertThat(created.statusCode()).isEqualTo(201);
        var id = campaignId("회수할 알림");
        var before = unread("mkt-three");
        worker.work();
        assertThat(campaignNotifications(id)).isEqualTo(3);
        assertThat(sendJson("POST", "/api/admin/marketing/" + id + "/recall", ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        recaller.work();
        assertThat(campaignNotifications(id)).isZero();
        assertThat(unread("mkt-three")).isEqualTo(before);
        assertThat(jdbcTemplate.queryForObject("SELECT recalled_count FROM marketing_campaigns WHERE id = ?", Integer.class, id))
                .isEqualTo(3);
    }

    @Test
    void theCommonFooterIsSavedFromTheMailingScreen() throws Exception {
        var saved = sendJson("PUT", "/api/admin/marketing/footer", ADMIN, PASSWORD, "{\"footer\":\"새 공통 문구\"}");
        assertThat(saved.statusCode()).isEqualTo(204);
        assertThat(html("/admin/marketing").body()).contains("새 공통 문구");
        assertThat(sendJson("PUT", "/api/admin/marketing/footer", ADMIN, PASSWORD,
                "{\"footer\":\"" + MarketingFooter.DEFAULT.replace("\n", "\\n") + "\"}").statusCode()).isEqualTo(204);
    }

    private HttpResponse<String> create(String json) throws Exception {
        return sendJson("POST", "/api/admin/marketing", ADMIN, PASSWORD, json);
    }

    private static String doc(String text) {
        return "\"{\\\"type\\\":\\\"doc\\\",\\\"content\\\":[{\\\"type\\\":\\\"paragraph\\\",\\\"content\\\":[{\\\"type\\\":\\\"text\\\",\\\"text\\\":\\\""
                + text + "\\\"}]}]}\"";
    }

    private HttpResponse<String> html(String path) throws Exception {
        return send(request(path, ADMIN, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE));
    }

    private Long campaignId(String title) {
        return jdbcTemplate.queryForObject("SELECT id FROM marketing_campaigns WHERE title = ?", Long.class, title);
    }

    private int messagesTo(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages m JOIN users u ON u.id = m.receiver_id "
                + "WHERE u.username = ?", Integer.class, username);
    }

    private int mailingMessages(Long id) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE mailing_url LIKE ?", Integer.class,
                "/marketing/" + id + "/%");
    }

    private int campaignNotifications(Long id) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'MARKETING' "
                + "AND target_id = ?", Integer.class, id);
    }

    private Map<String, Object> unread(String username) {
        return jdbcTemplate.queryForMap("SELECT unread_notifications, unread_messages FROM users WHERE username = ?",
                username);
    }

    private int notifications(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = ? AND n.notification_type = 'MARKETING'", Integer.class, username);
    }

    private boolean consent(String username, String type) {
        return jdbcTemplate.queryForObject("SELECT c.agreed FROM user_consents c JOIN users u ON u.id = c.user_id "
                + "WHERE u.username = ? AND c.consent_type = ?", Boolean.class, username, type);
    }
}
