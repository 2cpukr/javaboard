package com.javaboard.controller.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.service.policy.PolicyDocuments;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    @AfterEach
    void switchOptionalOff() {
        for (var document : documents.optional()) {
            restoreSetting(document.enabledKey(), "false");
        }
    }

    private HttpResponse<String> setEnabled(String id, boolean enabled) throws IOException, InterruptedException {
        var request = request("/api/admin/policies/" + id + "/enabled", "test-admin")
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("{\"enabled\":" + enabled + "}"));
        addCsrf(request, "test-admin");
        return send(request);
    }

    private HttpResponse<String> register(String username, List<String> optional) throws Exception {
        var fields = new LinkedHashMap<String, Object>(signUpFields(username, PASSWORD, username + "-nick",
                username + "@example.com"));
        fields.put("optionalConsents", optional);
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
                        "href=\"/policies/privacy\"", "개인정보처리방침에 따라 처리됩니다")
                .doesNotContain("id=\"agreePrivacy\"", "id=\"consent-marketing\"", "id=\"consent-third_party\"");

        assertThat(setEnabled("marketing", true).statusCode()).isEqualTo(200);
        assertThat(auditLogsFor("policy.marketing.enabled")).singleElement()
                .satisfies(log -> assertThat(log.getAction()).isEqualTo(AuditAction.SITE_SETTING_UPDATE.name()));
        page = get(browser(), "/register").body();
        assertThat(page).contains("id=\"consent-marketing\"", "name=\"optionalConsents\"", "value=\"marketing\"",
                "(선택)").doesNotContain("id=\"consent-third_party\"");

        // A switched-off agreement sent anyway is not stored.
        assertThat(location(register("consent-signup", List.of("marketing", "third_party")))).isEqualTo("/login?registered");
        assertThat(consents("consent-signup")).containsOnly(Map.entry("collection", true), Map.entry("marketing", true));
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
        assertThat(footer).contains("href=\"/policies/terms\"", "href=\"/policies/privacy\"")
                .doesNotContain("/policies/collection", "/policies/marketing", "/policies/third_party");
        assertThat(get(browser(), "/policies/collection").statusCode()).as("still readable").isEqualTo(200);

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
        confirmIdentity(member, PASSWORD);

        var page = get(member, "/my/profile/edit").body();
        assertThat(page).contains("id=\"consents\"", "선택 동의", "action=\"/my/consents\"", "id=\"consent-marketing\"",
                "id=\"consent-third_party\"", " 동의</p>");
        assertThat(page.substring(page.indexOf("id=\"consent-marketing\"") - 200, page.indexOf("id=\"consent-marketing\"") + 200))
                .contains("checked");

        var saved = submitForm(member, "/my/profile/edit", "/my/consents", Map.of("agreed", List.of("third_party")));
        assertThat(location(saved)).isEqualTo("/my/profile/edit?consentsSaved#consents");
        assertThat(consents("consent-member")).containsEntry("marketing", false).containsEntry("third_party", true)
                .containsEntry("collection", true);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_consents c JOIN users u ON u.id = c.user_id "
                + "WHERE u.username = ? AND c.consent_type = 'marketing' AND c.agreed_at IS NULL", Integer.class,
                "consent-member")).as("a withdrawn agreement has no time").isEqualTo(1);
        var audit = lastAudit("MEMBER_CONSENT_UPDATE");
        assertThat(String.valueOf(audit.get("DETAIL"))).isEqualTo("username=consent-member, marketing=withdrawn, third_party=agreed");
        assertThat(get(member, "/my/profile/edit?consentsSaved").body()).contains("선택 동의를 저장했습니다.");

        // Saving the same answers again changes and audits nothing; switched-off agreements are left as they are.
        long audits = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_audit_logs WHERE action = ?", Long.class,
                "MEMBER_CONSENT_UPDATE");
        setEnabled("third_party", false);
        submitForm(member, "/my/profile/edit", "/my/consents", Map.of("agreed", List.of()));
        assertThat(consents("consent-member")).containsEntry("third_party", true);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_audit_logs WHERE action = ?", Long.class,
                "MEMBER_CONSENT_UPDATE")).isEqualTo(audits);

        setEnabled("marketing", false);
        assertThat(get(member, "/my/profile/edit").body()).doesNotContain("id=\"consents\"", "/site-ui/consent");
    }
}
