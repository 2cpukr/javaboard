package com.javaboard.controller.admin.policy;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.service.member.MarketingRecipients;
import com.javaboard.service.member.MemberConsentService;
import com.javaboard.service.policy.PolicyDocuments;
import com.javaboard.service.member.MarketingChannelSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TestHtml.hidden;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The agreements asked at sign-up: the terms and the consent to collecting personal data are required, the privacy
 * policy is only linked, and the optional agreements (marketing, third parties) appear once administrators switch
 * them on in /admin/policies. Members keep or withdraw the optional ones on their page without the password.
 * Usernames start with "consent-" (contexts are shared).
 */
class PolicyConsentWebTest extends AdminWebTestSupport {

    private static final String PASSWORD = "Consent!pass1";

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private MarketingRecipients recipients;

    @Autowired
    private MemberConsentService memberConsents;

    /** Most tests here offer every way to receive marketing information (at first only 알림·쪽지). */
    @BeforeEach
    void offerEveryWay() {
        restoreSetting(MarketingChannelSettings.KEY, "email,sms,notification,message");
    }

    @AfterEach
    void switchOptionalOff() {
        for (var document : documents.optional()) {
            restoreSetting(document.enabledKey(), "false");
        }
        restoreSetting(MarketingChannelSettings.KEY, "notification,message");
    }

    private HttpResponse<String> offer(String json) throws IOException, InterruptedException {
        var request = request("/api/admin/policies/marketing/channels", "test-admin")
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json));
        addCsrf(request, "test-admin");
        return send(request);
    }

    private HttpResponse<String> setEnabled(String id, boolean enabled) throws IOException, InterruptedException {
        var request = request("/api/admin/policies/" + id + "/enabled", "test-admin")
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"enabled\":" + enabled + "}"));
        addCsrf(request, "test-admin");
        return send(request);
    }

    private HttpResponse<String> register(String username, List<String> optional) throws Exception {
        return register(username, optional, optional.contains("marketing") ? List.of("email", "notification") : List.of());
    }

    private HttpResponse<String> register(String username, List<String> optional, List<String> channels) throws Exception {
        var fields = new LinkedHashMap<String, Object>(signUpFields(username, PASSWORD, username + "-nick",
                username + "@example.com"));
        fields.put("optionalConsents", optional);
        fields.put("channels", channels);
        return submitForm(browser(), "/register", "/register", fields);
    }

    private Map<String, Boolean> consents(String username) {
        var rows = jdbcTemplate.queryForList("SELECT c.consent_type, c.agreed FROM user_consents c "
                + "JOIN users u ON u.id = c.user_id WHERE u.username = ?", username);
        var result = new LinkedHashMap<String, Boolean>();
        rows.forEach(row -> result.put((String) row.get("CONSENT_TYPE"), (Boolean) row.get("AGREED")));
        return result;
    }

    @Test
    void signUpAsksForTheCollectionConsentAndOnlyTheOptionalAgreementsSwitchedOn() throws Exception {
        var page = get(browser(), "/register").body();
        assertThat(page).contains("id=\"agreeTerms\"", "id=\"agreeCollection\"", "개인정보 수집·이용 동의",
                        "href=\"/legal/privacy\"", "개인정보처리방침에 따라 처리됩니다")
                .doesNotContain("id=\"agreePrivacy\"", "id=\"consent-marketing\"", "id=\"consent-third_party\"");

        assertThat(setEnabled("marketing", true).statusCode()).isEqualTo(200);
        assertThat(auditLogsFor("policy.marketing.enabled")).singleElement()
                .satisfies(log -> assertThat(log.getAction()).isEqualTo(AuditAction.SITE_SETTING_UPDATE.name()));
        page = get(browser(), "/register").body();
        assertThat(page).contains("id=\"consent-marketing\"", "name=\"optionalConsents\"", "value=\"marketing\"",
                ">선택</span>", "id=\"marketing-channels\"", "id=\"channel-email\"", "id=\"channel-sms\"")
                .doesNotContain("id=\"consent-third_party\"");
        var ways = page.substring(page.indexOf("id=\"marketing-channels\""), page.indexOf("</fieldset>", page.indexOf("id=\"marketing-channels\"")));
        assertThat(ways).as("no way is ticked for the member").doesNotContain("checked");

        // Agreeing to marketing without choosing how is refused.
        var refused = register("consent-noway", List.of("marketing"), List.of());
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("마케팅 정보를 받을 방법을 하나 이상 고르세요.", "id=\"channels-error\"");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE username = 'consent-noway'", Integer.class)).isZero();

        // A switched-off agreement sent anyway is not stored.
        assertThat(location(register("consent-signup", List.of("marketing", "third_party")))).isEqualTo("/login?registered");
        // Agreeing at sign-up keeps the ways chosen there (changed later on the member page).
        assertThat(consents("consent-signup")).containsOnly(Map.entry("collection", true), Map.entry("marketing", true),
                Map.entry("marketing.email", true), Map.entry("marketing.notification", true));
        assertThat(location(register("consent-none", List.of()))).isEqualTo("/login?registered");
        assertThat(consents("consent-none")).containsOnly(Map.entry("collection", true));
    }

    @Test
    void onlyOptionalDocumentsCanBeSwitchedAndTheFooterKeepsTheTwoPublicOnes() throws Exception {
        assertThat(setEnabled("terms", false).statusCode()).isEqualTo(400);
        assertThat(setEnabled("collection", false).statusCode()).isEqualTo(400);
        assertThat(setEnabled("unknown", true).statusCode()).isEqualTo(404);
        assertThat(setEnabled("third_party", false).statusCode()).as("unchanged").isEqualTo(200);
        assertThat(auditLogsFor("policy.third_party.enabled")).as("nothing changed, nothing audited").isEmpty();

        var html = get(browser(), "/").body();
        var footer = html.substring(html.indexOf("id=\"site-footer\""));
        assertThat(footer).contains("href=\"/legal/terms\"", "href=\"/legal/privacy\"")
                .doesNotContain("/legal/collection", "/legal/marketing", "/legal/third_party");
        assertThat(get(browser(), "/legal/collection").statusCode()).as("still readable").isEqualTo(200);

        var cookies = new java.net.CookieManager(null, java.net.CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var admin = client.send(htmlRequest("/admin/policies").build(), HttpResponse.BodyHandlers.ofString()).body();
            assertThat(admin).contains("data-policy-id=\"collection\"", "필수 동의", "선택 동의", "공개 문서",
                    "class=\"policy-enabled", "data-policy-id=\"marketing\"");
        }
    }

    @Test
    void membersChangeTheirOptionalAgreementsWithoutThePassword() throws Exception {
        setEnabled("marketing", true);
        setEnabled("third_party", true);
        assertThat(location(register("consent-member", List.of("marketing")))).isEqualTo("/login?registered");
        var member = browser();
        loginMember(member, "consent-member", PASSWORD);

        // The row's form has no box for the password, and saving needs none.
        var page = get(member, "/my/profile?edit=consents").body();
        assertThat(page).contains("id=\"row-consents\"", ">선택 동의<", "action=\"/my/consents\"", "id=\"consent-marketing\"",
                "id=\"consent-third_party\"", " 동의</span>").doesNotContain("id=\"consents-password\"");
        assertThat(page.substring(page.indexOf("id=\"consent-marketing\"") - 200, page.indexOf("id=\"consent-marketing\"") + 200))
                .contains("checked");

        var saved = submitForm(member, "/my/profile", "/my/consents", Map.of("agreed", List.of("third_party")));
        assertThat(location(saved)).isEqualTo("/my/profile?saved");
        assertThat(consents("consent-member")).containsEntry("marketing", false).containsEntry("third_party", true)
                .containsEntry("collection", true);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_consents c JOIN users u ON u.id = c.user_id "
                + "WHERE u.username = ? AND c.consent_type = 'marketing' AND c.agreed_at IS NULL", Integer.class,
                "consent-member")).as("a withdrawn agreement has no time").isEqualTo(1);
        var audit = lastAudit("MEMBER_CONSENT_UPDATE");
        // The ways chosen at sign-up (이메일·알림) go with the consent.
        assertThat(String.valueOf(audit.get("DETAIL"))).isEqualTo("username=consent-member, marketing=withdrawn, "
                + "marketing.email=withdrawn, marketing.notification=withdrawn, third_party=agreed");
        assertThat(rowNow(get(member, "/my/profile?saved").body())).as("what is agreed to now").contains("제3자").doesNotContain("마케팅");

        // Saving the same answers again changes and audits nothing; switched-off agreements are left as they are.
        long audits = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_audit_logs WHERE action = ?", Long.class,
                "MEMBER_CONSENT_UPDATE");
        setEnabled("third_party", false);
        submitForm(member, "/my/profile", "/my/consents", Map.of("agreed", List.of()));
        assertThat(consents("consent-member")).containsEntry("third_party", true);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_audit_logs WHERE action = ?", Long.class,
                "MEMBER_CONSENT_UPDATE")).isEqualTo(audits);

        setEnabled("marketing", false);
        assertThat(get(member, "/my/profile").body()).doesNotContain("id=\"row-consents\"", "/site-ui/consent");
    }

    /** A tab opened before the member withdrew something elsewhere sends it as it was then: only what was changed there counts. */
    @Test
    void anOlderTabAgreesToNothingAgain() throws Exception {
        setEnabled("marketing", true);
        setEnabled("third_party", true);
        register("consent-older", List.of("marketing", "third_party"));
        var member = browser();
        loginMember(member, "consent-older", PASSWORD);
        var older = get(member, "/my/profile").body();
        var agreedBefore = hidden(older, "agreedBefore");
        var channelsBefore = hidden(older, "channelsBefore");
        assertThat(agreedBefore).isEqualTo("marketing,third_party");
        assertThat(channelsBefore).isEqualTo("email,notification");
        submitForm(member, "/my/profile", "/my/consents", Map.of("agreed", List.of("marketing", "third_party"), "agreedBefore", agreedBefore,
                "channels", List.of("notification"), "_channels", "on", "channelsBefore", channelsBefore));

        // There 쪽지 is added, with 이메일 still ticked.
        submitForm(member, "/my/profile", "/my/consents", Map.of("agreed", List.of("marketing", "third_party"), "agreedBefore", agreedBefore,
                "channels", List.of("email", "notification", "message"), "_channels", "on", "channelsBefore", channelsBefore));
        assertThat(consents("consent-older")).containsEntry("marketing.email", false).containsEntry("marketing.notification", true)
                .containsEntry("marketing.message", true);

        submitForm(member, "/my/profile", "/my/consents", Map.of("agreed", List.of("third_party"), "agreedBefore", agreedBefore,
                "channels", List.of("notification", "message"), "_channels", "on", "channelsBefore", "notification,message"));
        // And 제3자 taken away, with 마케팅 still ticked.
        submitForm(member, "/my/profile", "/my/consents", Map.of("agreed", List.of("marketing"), "agreedBefore", agreedBefore,
                "channels", List.of("email", "notification"), "_channels", "on", "channelsBefore", channelsBefore));
        assertThat(consents("consent-older")).containsEntry("marketing", false).containsEntry("third_party", false)
                .containsEntry("marketing.email", false).containsEntry("marketing.notification", false);
    }

    /** What the row of the agreements says before it is opened. */
    private static String rowNow(String page) {
        var row = page.substring(page.indexOf("id=\"row-consents\""));
        return row.substring(0, row.indexOf("</summary>"));
    }

    @Test
    void membersChooseHowTheyReceiveMarketingInformation() throws Exception {
        setEnabled("marketing", true);
        assertThat(location(register("consent-channels", List.of()))).isEqualTo("/login?registered");
        var member = browser();
        loginMember(member, "consent-channels", PASSWORD);

        // With marketing information alone the row is about news and says how it comes.
        var page = get(member, "/my/profile").body();
        assertThat(rowNow(page)).contains("소식 받기", "받지 않음");
        assertThat(page).contains("id=\"marketing-channels\"", "받을 방법", "name=\"_channels\"",
                "id=\"channel-email\"", "id=\"channel-sms\"", "id=\"channel-notification\"", "id=\"channel-message\"",
                ">이메일</span>", ">SMS</span>", ">알림</span>", ">쪽지</span>").doesNotContain("name=\"phone\"");

        // Agreeing with no way checked is refused with a note; nothing is stored.
        var none = submitForm(member, "/my/profile", "/my/consents",
                Map.of("edit", "consents", "agreed", List.of("marketing"), "_channels", "on"));
        assertThat(none.statusCode()).isEqualTo(200);
        assertThat(none.body()).contains("id=\"consent-error\"", "마케팅 정보를 받을 방법을 하나 이상 고르세요.")
                .containsPattern("<details [^>]*id=\"row-consents\"[^>]*open");
        assertThat(consents("consent-channels")).doesNotContainKey("marketing");

        var saved = submitForm(member, "/my/profile", "/my/consents",
                Map.of("agreed", List.of("marketing"), "channels", List.of("email", "message"), "_channels", "on"));
        assertThat(location(saved)).isEqualTo("/my/profile?saved");
        assertThat(consents("consent-channels")).containsEntry("marketing", true).containsEntry("marketing.email", true)
                .containsEntry("marketing.message", true).doesNotContainKeys("marketing.sms", "marketing.notification");
        assertThat(String.valueOf(lastAudit("MEMBER_CONSENT_UPDATE").get("DETAIL")))
                .isEqualTo("username=consent-channels, marketing=agreed, marketing.email=agreed, marketing.message=agreed");
        page = get(member, "/my/profile").body();
        assertThat(rowNow(page)).contains("이메일, 쪽지");
        assertThat(page.substring(page.indexOf("id=\"channel-message\""), page.indexOf("id=\"channel-message\"") + 200))
                .contains("checked");
        assertThat(page.substring(page.indexOf("id=\"channel-sms\""), page.indexOf("id=\"channel-sms\"") + 200))
                .doesNotContain("checked");

        // Changing only the ways keeps the consent; withdrawing it withdraws every way.
        submitForm(member, "/my/profile", "/my/consents",
                Map.of("agreed", List.of("marketing"), "channels", List.of("sms"), "_channels", "on"));
        assertThat(consents("consent-channels")).containsEntry("marketing", true).containsEntry("marketing.sms", true)
                .containsEntry("marketing.email", false).containsEntry("marketing.message", false);
        long userId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'consent-channels'", Long.class);
        assertThat(recipients.receives(userId, MarketingChannel.SMS)).isTrue();
        assertThat(recipients.receives(userId, MarketingChannel.EMAIL)).isFalse();
        assertThat(recipients.activeMemberIds(MarketingChannel.SMS, userId - 1, 10)).startsWith(userId);
        assertThat(recipients.activeMemberIds(MarketingChannel.SMS, userId, 10)).doesNotContain(userId);

        // The 수신거부 link stops one way only, without signing in; the consent stays.
        assertThat(memberConsents.refuseMarketing(userId, MarketingChannel.SMS)).isTrue();
        assertThat(memberConsents.refuseMarketing(userId, MarketingChannel.SMS)).isFalse();
        assertThat(consents("consent-channels")).containsEntry("marketing", true).containsEntry("marketing.sms", false);
        assertThat(String.valueOf(lastAudit("MEMBER_CONSENT_UPDATE").get("DETAIL")))
                .isEqualTo("username=consent-channels, marketing.sms=withdrawn");
        assertThat(recipients.receives(userId, MarketingChannel.SMS)).isFalse();
        submitForm(member, "/my/profile", "/my/consents",
                Map.of("agreed", List.of("marketing"), "channels", List.of("sms"), "_channels", "on"));
        submitForm(member, "/my/profile", "/my/consents", Map.of("_channels", "on"));
        assertThat(consents("consent-channels")).containsEntry("marketing", false).containsEntry("marketing.sms", false);
        assertThat(recipients.receives(userId, MarketingChannel.SMS)).isFalse();
    }

    @Test
    void administratorsChooseTheWaysMembersMayPick() throws Exception {
        restoreSetting(MarketingChannelSettings.KEY, "notification,message");
        setEnabled("marketing", true);
        var admin = send(request("/admin/policies", "test-admin").setHeader("Accept", "text/html")).body();
        assertThat(admin).contains("id=\"marketing-channels\"", "회원이 고를 수 있는 받을 방법");
        var boxes = admin.substring(admin.indexOf("id=\"marketing-channels\""), admin.indexOf("</fieldset>", admin.indexOf("id=\"marketing-channels\"")));
        assertThat(boxes).containsPattern("value=\"notification\"\\s+checked").doesNotContainPattern("value=\"email\"\\s+checked");

        // At first only 알림·쪽지 are offered at sign-up; a way not offered is ignored.
        var page = get(browser(), "/register").body();
        assertThat(page).contains("id=\"channel-notification\"", "id=\"channel-message\"")
                .doesNotContain("id=\"channel-email\"", "id=\"channel-sms\"");
        assertThat(location(register("consent-offered", List.of("marketing"), List.of("email", "message"))))
                .isEqualTo("/login?registered");
        assertThat(consents("consent-offered")).containsEntry("marketing.message", true).doesNotContainKey("marketing.email");

        // None, or a way that does not exist, is refused; e-mail can be offered (sent from a list another way).
        assertThat(offer("{\"channels\":[]}").statusCode()).isEqualTo(400);
        assertThat(offer("{\"channels\":[\"fax\"]}").statusCode()).isEqualTo(400);
        var saved = offer("{\"channels\":[\"message\",\"email\"]}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(saved.body()).contains("{\"id\":\"email\",\"label\":\"이메일\",\"chosen\":true}",
                "{\"id\":\"notification\",\"label\":\"알림\",\"chosen\":false}");
        assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                MarketingChannelSettings.KEY)).isEqualTo("email,message");
        assertThat(auditLogsFor(MarketingChannelSettings.KEY)).singleElement()
                .satisfies(log -> assertThat(log.getAction()).isEqualTo(AuditAction.SITE_SETTING_UPDATE.name()));
        page = get(browser(), "/register").body();
        assertThat(page).contains("id=\"channel-email\"", "id=\"channel-message\"").doesNotContain("id=\"channel-notification\"");
    }
}
