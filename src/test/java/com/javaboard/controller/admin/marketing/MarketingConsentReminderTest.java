package com.javaboard.controller.admin.marketing;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.marketing.MarketingConsentNotice;
import com.javaboard.service.marketing.MarketingConsentReminder.Outcome;
import com.javaboard.service.marketing.MarketingConsentReminders;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The two-yearly reminder of the marketing consent ({@link MarketingConsentReminders}): on the 15th the members whose
 * consent turns two (four, …) years old that month get it by notification, else by a message from the site; a member
 * who chose neither has the consent withdrawn. Once a month; the administrator writes the words. Usernames start with "mcr-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MarketingConsentReminderTest extends BoardWebTest {

    /** As the setting starts, as JSON. */
    private static final String FOOTER = com.javaboard.service.marketing.MarketingFooter.DEFAULT.replace("\n", "\\n");
    private static final String ADMIN = "mcr-super";
    private static final LocalDate DAY = LocalDate.of(2026, 12, 15);

    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private MarketingConsentReminders reminders;

    /** Marketing consent is off at first; other classes in this context (AppAccountTest) count on that. */
    @AfterAll
    void switchMarketingOff() throws Exception {
        assertThat(sendJson("PUT", "/api/admin/policies/marketing/enabled", ADMIN, PASSWORD, "{\"enabled\":false}")
                .statusCode()).isEqualTo(200);
    }

    @BeforeAll
    void seed() throws Exception {
        siteSettings().keep(MarketingConsentNotice.SUBJECT_KEY, MarketingConsentNotice.BODY_KEY);
        members(Map.of("mcr-notify", "안내알림", "mcr-message", "안내쪽지", "mcr-email", "안내메일",
                "mcr-young", "안내한해", "mcr-four", "안내사년"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN)));
        agree("mcr-notify", "2024-12-03", "notification", "message");
        agree("mcr-message", "2024-12-20", "message");
        agree("mcr-email", "2024-12-01", "email", "sms");
        agree("mcr-young", "2025-12-03", "notification");
        agree("mcr-four", "2022-12-31", "notification");
        assertThat(sendJson("PUT", "/api/admin/policies/marketing/enabled", ADMIN, PASSWORD, "{\"enabled\":true}")
                .statusCode()).isEqualTo(200);
    }

    @Test
    void theDueMembersAreRemindedOnceByNotificationOrMessageAndTheUnreachableWithdrawn() throws Exception {
        assertThat(reminders.remindDue(DAY.minusDays(1))).isEmpty();
        // Only while the site asks for marketing consent (약관·방침): switched off, nobody is reminded.
        assertThat(sendJson("PUT", "/api/admin/policies/marketing/enabled", ADMIN, PASSWORD, "{\"enabled\":false}")
                .statusCode()).isEqualTo(200);
        assertThat(reminders.remindDue(DAY)).isEmpty();
        assertThat(sendJson("PUT", "/api/admin/policies/marketing/enabled", ADMIN, PASSWORD, "{\"enabled\":true}")
                .statusCode()).isEqualTo(200);

        var first = reminders.remindDue(DAY);

        assertThat(first).containsEntry(Outcome.NOTIFIED, 2).containsEntry(Outcome.MESSAGED, 1)
                .containsEntry(Outcome.WITHDRAWN, 1);
        var notice = jdbcTemplate.queryForMap("SELECT n.summary, n.link, n.actor_id FROM notifications n JOIN users u "
                + "ON u.id = n.user_id WHERE u.username = 'mcr-notify' AND n.notification_type = 'MARKETING_CONSENT'");
        assertThat(notice).containsEntry("LINK", "/my/marketing-notice").containsEntry("ACTOR_ID", null);
        assertThat(String.valueOf(notice.get("SUMMARY"))).endsWith("마케팅 정보 수신 동의 안내");
        var page = page(member("mcr-notify"), "/my/marketing-notice");
        assertThat(page).contains("2024-12-03", "받는 방법: 알림, 쪽지", "마이페이지 &gt; 내 정보에서",
                "/my/profile?edit=consents");
        assertThat(messagesTo("mcr-notify")).isZero();
        assertThat(page(member("mcr-notify"), "/notifications")).contains("에서 보낸 안내입니다.");

        var message = jdbcTemplate.queryForMap("SELECT m.sender_id, m.from_site, m.content FROM messages m JOIN users u "
                + "ON u.id = m.receiver_id WHERE u.username = 'mcr-message'");
        assertThat(message).containsEntry("SENDER_ID", null).containsEntry("FROM_SITE", true);
        assertThat(String.valueOf(message.get("CONTENT"))).contains("2024-12-20", "받는 방법: 쪽지");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = 'mcr-message' AND n.notification_type = 'SITE_MESSAGE'", Integer.class)).isEqualTo(1);

        assertThat(consent("mcr-email", "marketing")).isFalse();
        assertThat(consent("mcr-email", "marketing.email")).isFalse();
        assertThat(lastAudit("MEMBER_CONSENT_UPDATE")).satisfies(row -> assertThat(String.valueOf(row.get("DETAIL")))
                .contains("marketing=withdrawn", "marketing.email=withdrawn", "reason=consent_notice"));
        assertThat(page(member("mcr-email"), "/my/marketing-notice")).contains("동의하지 않은 상태");

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = 'mcr-young'", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = 'mcr-four' AND n.notification_type = 'MARKETING_CONSENT'", Integer.class)).isEqualTo(1);

        // Caught up later in the month, but nobody twice.
        assertThat(reminders.remindDue(DAY.plusDays(3))).isEmpty();
    }

    @Test
    void theAdministratorWritesTheWordsAndMustKeepTheDateAndWhereToStop() throws Exception {
        var refused = sendJson("PUT", "/api/admin/marketing/settings", ADMIN, PASSWORD,
                "{\"footer\":\"" + FOOTER + "\",\"subject\":\"안내\",\"body\":\"{그만받는곳}에서 바꾸세요\"}");
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("{동의날짜}");
        var saved = sendJson("PUT", "/api/admin/marketing/settings", ADMIN, PASSWORD,
                "{\"footer\":\"" + FOOTER + "\",\"subject\":\"[{사이트이름}] 동의 확인\",\"body\":\"{동의날짜} 동의. 끄려면 {그만받는곳}\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(204);
        assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("TARGET_ID", "marketing.consent_notice_body");
        assertThat(page(member("mcr-young"), "/my/marketing-notice")).contains("동의 확인", "2025-12-03 동의. 끄려면 마이페이지");
        var admin = send(request("/api/admin/marketing/settings", ADMIN, PASSWORD)).body();
        assertThat(admin).contains("{동의날짜} 동의. 끄려면 {그만받는곳}");
        sendJson("PUT", "/api/admin/marketing/settings", ADMIN, PASSWORD,
                "{\"footer\":\"" + FOOTER + "\",\"subject\":\"[{사이트이름}] 마케팅 정보 수신 동의 안내\",\"body\":\"회원님은 {동의날짜}에 동의했습니다(받는 방법: {받는방법}). {그만받는곳}에서 바꿀 수 있습니다.\"}");
    }

    @Test
    void thePreviewFillsInTheWordsAsTypedAndSavesNothing() throws Exception {
        var path = "/api/admin/marketing/consent-notice/preview";
        var shown = sendJson("POST", path, ADMIN, PASSWORD, "{\"subject\":\"미리 {사이트이름}\","
                + "\"body\":\"{동의날짜} ({받는방법}). 끄려면 {그만받는곳}\"}");
        assertThat(shown.statusCode()).as(shown.body()).isEqualTo(200);
        var twoYearsAgo = LocalDate.now(ZoneId.of("Asia/Seoul")).minusYears(2).toString();
        assertThat(shown.body()).contains(twoYearsAgo + " (알림, 쪽지). 끄려면 마이페이지").doesNotContain("{사이트이름}");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM site_settings WHERE setting_value LIKE '미리 %'",
                Integer.class)).isZero();

        var refused = sendJson("POST", path, ADMIN, PASSWORD, "{\"subject\":\"안내\",\"body\":\"날짜 없음\"}");
        assertThat(refused.statusCode()).as("the same rules as saving").isEqualTo(400);
        assertThat(refused.body()).contains("{동의날짜}");
        assertThat(sendJson("POST", path, ADMIN, PASSWORD, "{\"subject\":\"안내\",\"body\":\"{동의날짜} {그만받는곳} {링크}\"}").body())
                .as("a word it has no value for").contains("쓸 수 없는 말이 있습니다: {링크}.");
    }

    private void agree(String username, String day, String... channels) {
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findByUsername(username).orElseThrow();
            entityManager.persist(new UserConsent(user, "marketing", true));
            for (var channel : channels) {
                entityManager.persist(new UserConsent(user, "marketing." + channel, true));
            }
        });
        var at = LocalDate.parse(day).atTime(12, 0).atZone(ZoneId.of("Asia/Seoul")).toInstant();
        jdbcTemplate.update("UPDATE user_consents SET agreed_at = ? WHERE consent_type = 'marketing' AND user_id = "
                + "(SELECT id FROM users WHERE username = ?)", Timestamp.from(at), username);
    }

    private int messagesTo(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages m JOIN users u ON u.id = m.receiver_id "
                + "WHERE u.username = ?", Integer.class, username);
    }

    private boolean consent(String username, String type) {
        return jdbcTemplate.queryForObject("SELECT c.agreed FROM user_consents c JOIN users u ON u.id = c.user_id "
                + "WHERE u.username = ? AND c.consent_type = ?", Boolean.class, username, type);
    }
}
