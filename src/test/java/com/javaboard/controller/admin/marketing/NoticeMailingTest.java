package com.javaboard.controller.admin.marketing;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.marketing.MarketingFooter;
import com.javaboard.service.marketing.MarketingRecaller;
import com.javaboard.service.marketing.MarketingWorker;
import com.javaboard.service.member.MemberAudience;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 공지 발송: a notice goes by notification or message to every ACTIVE member of its audience, whatever they chose about
 * marketing, from the site, without the common footer or a 수신거부; once its last day has passed the queue takes it
 * away from the members ({@link MarketingRecaller}). Sent to a group of their own so other classes' members get
 * nothing. Usernames start with "ntc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NoticeMailingTest extends BoardWebTest {

    private static final String ADMIN = "ntc-super";

    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private MarketingWorker worker;
    @Autowired
    private MarketingRecaller recaller;
    @Autowired
    private MemberAudience audiences;

    private Long group;

    @BeforeAll
    void seed() {
        members(Map.of("ntc-one", "공지하나", "ntc-two", "공지둘", "ntc-out", "공지밖"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN)));
        // ntc-two refused marketing altogether; ntc-one never answered. A notice reaches both.
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.findByUsername("ntc-two").orElseThrow();
            entityManager.persist(new UserConsent(user, "marketing", false));
            entityManager.persist(new UserGroup("ntc-group", "ntc-group", null));
        });
        jdbcTemplate.update("INSERT INTO user_group_members (group_id, user_id, assigned_at) SELECT g.id, u.id, ? "
                + "FROM user_groups g, users u WHERE g.name = 'ntc-group' AND u.username IN ('ntc-one', 'ntc-two')",
                Timestamp.from(Instant.now()));
        group = jdbcTemplate.queryForObject("SELECT id FROM user_groups WHERE name = 'ntc-group'", Long.class);
    }

    @Test
    void aMessageNoticeReachesEveryoneWithoutUnsubscribeAndGoesAwayAfterItsLastDay() throws Exception {
        var created = create("MESSAGE", "[공지] 서버 점검", "점검 본문입니다", "\"expiresOn\":\"2099-01-30\"");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(lastAudit("MARKETING_CREATE")).containsEntry("DETAIL",
                "username=ntc-super, kind=NOTICE, channel=MESSAGE, audience=GROUP");
        var id = campaignId("[공지] 서버 점검");

        worker.work();

        assertThat(noticeMessages(id)).isEqualTo(2);
        var row = jdbcTemplate.queryForMap("SELECT m.id, m.content, m.mailing_url, m.from_site FROM messages m "
                + "JOIN users u ON u.id = m.receiver_id WHERE u.username = 'ntc-two' AND m.mailing_url LIKE ?",
                "/notice/" + id + "/%");
        assertThat(row).containsEntry("CONTENT", "점검 본문입니다").containsEntry("FROM_SITE", true);
        assertThat((String) row.get("CONTENT")).doesNotContain(MarketingFooter.DEFAULT.strip());
        var pageUrl = (String) row.get("MAILING_URL");
        assertThat(page(member("ntc-two"), "/messages/" + row.get("ID"))).contains("웹에서 보기", pageUrl)
                .doesNotContain("웹에서 보기, 수신거부");
        var opened = get(browser(), pageUrl);
        assertThat(opened.statusCode()).isEqualTo(200);
        assertThat(opened.body()).contains("[공지] 서버 점검", "점검 본문입니다").doesNotContain("수신거부", "mailing-footer");
        // A notice's token does not open it as marketing, so it has no 수신거부 at all.
        var token = pageUrl.substring(pageUrl.lastIndexOf('/') + 1);
        assertThat(get(browser(), "/marketing/" + id + "/" + token).statusCode()).isEqualTo(404);
        assertThat(html("/admin/marketing-stats").body()).contains("campaign-kind", "공지", "~ 2099-01-30까지");

        // Its last day passes: the queue takes the messages and their notifications away.
        jdbcTemplate.update("UPDATE marketing_campaigns SET expires_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), id);
        recaller.work();

        assertThat(noticeMessages(id)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'SITE_MESSAGE' "
                + "AND target_id = ?", Integer.class, row.get("ID"))).isZero();
        assertThat(get(browser(), pageUrl).statusCode()).isEqualTo(404);
        assertThat(html("/admin/marketing-stats").body()).contains("기간 끝나 지움 · 2건");
    }

    @Test
    void aNotificationNoticeIsAKindOfItsOwn() throws Exception {
        var created = create("NOTIFICATION", "[공지] 알림 공지", "알림 공지 본문", "\"expiresOn\":null");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var id = campaignId("[공지] 알림 공지");
        worker.work();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE notification_type = 'NOTICE' "
                + "AND target_id = ?", Integer.class, id)).isEqualTo(2);
        assertThat(page(member("ntc-one"), "/notifications")).contains("에서 공지를 보냈습니다.", "[공지] 알림 공지",
                "bg-amber-500");
        // Without a last day it stays.
        recaller.work();
        assertThat(jdbcTemplate.queryForObject("SELECT recall_requested_at FROM marketing_campaigns WHERE id = ?",
                Timestamp.class, id)).isNull();
    }

    @Test
    void aNoticeGoesOnlyByNotificationOrMessageAndEndsAfterItIsSent() throws Exception {
        var email = create("EMAIL", "[공지] 메일", "본문", "\"expiresOn\":null");
        assertThat(email.statusCode()).isEqualTo(400);
        var early = create("MESSAGE", "[공지] 거꾸로", "본문",
                "\"sendAt\":\"2099-01-05T09:00\",\"expiresOn\":\"2099-01-04\"");
        assertProblemAt(early, 400, "/api/admin/marketing");
        assertThat(early.body()).contains("유효기간은 보낼 날 이후로 고르세요.");
        assertThat(html("/admin/marketing").body()).contains("name=\"kind\"", "name=\"expiresOn\"", "광고는 \"마케팅(광고)\"으로 보내세요.");
    }

    @Test
    void aNoticeWhoseLastDayPassedBeforeItWasSentIsCanceled() throws Exception {
        var created = create("MESSAGE", "[공지] 못 보낸 공지", "본문",
                "\"sendAt\":\"2099-01-05T09:00\",\"expiresOn\":\"2099-01-06\"");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var id = campaignId("[공지] 못 보낸 공지");
        jdbcTemplate.update("UPDATE marketing_campaigns SET send_at = ?, expires_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(120)), Timestamp.from(Instant.now().minusSeconds(60)), id);
        recaller.work();
        worker.work();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM marketing_campaigns WHERE id = ?", String.class, id))
                .isEqualTo("CANCELED");
        assertThat(noticeMessages(id)).isZero();
    }

    /** A day typed without its time used to go out at once; a time gone by is refused instead of sent right away. */
    @Test
    void aTimeGoneByIsRefusedAndNothingIsQueued() throws Exception {
        var past = create("MESSAGE", "[공지] 지난 때", "본문", "\"sendAt\":\"2020-01-05T09:00\"");
        assertProblemAt(past, 400, "/api/admin/marketing");
        assertThat(past.body()).contains("이미 지난 때입니다.");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM marketing_campaigns WHERE title = '[공지] 지난 때'",
                Integer.class)).isZero();
    }

    @Test
    void theFormIsToldHowManyMembersANoticeReaches() throws Exception {
        assertThat(reach("kind=NOTICE&channel=MESSAGE&audience=GROUP&groupId=" + group)).isEqualTo("{\"members\":2}");
        assertThat(reach("kind=NOTICE&channel=MESSAGE&audience=GROUP")).isEqualTo("{\"members\":0}");
        assertThat(reach("kind=NOTICE&channel=MESSAGE&audience=LEVEL")).isEqualTo("{\"members\":0}");
        // Neither answered yes to marketing.
        assertThat(reach("kind=MARKETING&channel=MESSAGE&audience=GROUP&groupId=" + group)).isEqualTo("{\"members\":0}");
        assertThat(audiences.count(null, null)).isEqualTo(audiences.activeMemberIds(0, 1000).size());
        assertThat(audiences.count(2, null)).isEqualTo(
                audiences.atLevel(audiences.activeMemberIds(0, 1000), 2).size());
    }

    private String reach(String query) throws Exception {
        var answer = send(request("/api/admin/marketing/recipients?" + query, ADMIN, PASSWORD));
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return answer.body();
    }

    @Test
    void everyActiveMemberButSuperAdministratorsIsInTheNoticeAudience() {
        var ids = audiences.activeMemberIds(0, 1000);
        assertThat(ids).contains(Long.valueOf(userId("ntc-one")), Long.valueOf(userId("ntc-two")),
                Long.valueOf(userId("ntc-out"))).doesNotContain(Long.valueOf(userId(ADMIN)));
        assertThat(ids).isSorted();
    }

    private HttpResponse<String> create(String channel, String title, String text, String extra) throws Exception {
        return sendJson("POST", "/api/admin/marketing", ADMIN, PASSWORD, """
                {"kind":"NOTICE","channel":"%s","audience":"GROUP","groupId":%d,"title":"%s","contentDoc":%s,%s}"""
                .formatted(channel, group, title, doc(text), extra));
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

    private int noticeMessages(Long id) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE mailing_url LIKE ?", Integer.class,
                "/notice/" + id + "/%");
    }

}
